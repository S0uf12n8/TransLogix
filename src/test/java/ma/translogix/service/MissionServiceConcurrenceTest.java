package ma.translogix.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import ma.translogix.dao.UniteDeTravail;
import ma.translogix.dao.memory.InMemoryClientDao;
import ma.translogix.dao.memory.InMemoryCongeDao;
import ma.translogix.dao.memory.InMemoryEmployeDao;
import ma.translogix.dao.memory.InMemoryFactureDao;
import ma.translogix.dao.memory.InMemoryMissionDao;
import ma.translogix.dao.memory.InMemoryVehiculeDao;
import ma.translogix.model.Client;
import ma.translogix.model.Employe;
import ma.translogix.model.Mission;
import ma.translogix.model.Poste;
import ma.translogix.model.TypeContrat;
import ma.translogix.model.Vehicule;
import ma.translogix.util.ValidationException;
import org.junit.jupiter.api.Test;

/**
 * #80 (scenario case 17): two dispatchers book the same truck at the same moment. The check and the save
 * must form one unit, so exactly one mission is saved. Memory version; the MySQL version is a JDBC test.
 * Fictional identifiers only.
 */
class MissionServiceConcurrenceTest {

    private static final Clock HORLOGE = Clock.fixed(Instant.parse("2026-11-17T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDateTime H8 = LocalDateTime.of(2026, 11, 17, 8, 0);

    /**
     * Makes the race certain instead of lucky: the first thread to read the truck's missions waits (up to
     * 500 ms) for the second one to read them too. Without a unit both meet here, both see "free" and both
     * save; with the unit the second one cannot start its check before the first one has saved.
     */
    private static final class MissionDaoQuiAttend extends InMemoryMissionDao {
        private final CyclicBarrier rendezVous = new CyclicBarrier(2);
        final List<String> journal = Collections.synchronizedList(new ArrayList<>());
        volatile boolean course;

        @Override
        public List<Mission> findByVehicule(Long vehiculeId) {
            if (course) {
                try {
                    rendezVous.await(500, TimeUnit.MILLISECONDS);
                } catch (TimeoutException | BrokenBarrierException e) {
                    // the other thread is not there (it is waiting for the lock): carry on alone
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            journal.add("lecture véhicule " + vehiculeId);
            return super.findByVehicule(vehiculeId);
        }

        @Override
        public void verrouillerRessources(Long vehiculeId, Long chauffeurId) {
            journal.add("verrou " + vehiculeId + "/" + chauffeurId);
        }
    }

    /** Records where each unit starts and ends. */
    private static final class UniteQuiNote implements UniteDeTravail {
        private final UniteDeTravail verrou = UniteDeTravail.verrouLocal();
        private final List<String> journal;

        UniteQuiNote(List<String> journal) {
            this.journal = journal;
        }

        @Override
        public <T> T executer(Supplier<T> travail) {
            return verrou.executer(() -> {
                journal.add("début");
                try {
                    return travail.get();
                } finally {
                    journal.add("fin");
                }
            });
        }
    }

    private final MissionDaoQuiAttend dao = new MissionDaoQuiAttend();
    private final InMemoryVehiculeDao vehiculeDao = new InMemoryVehiculeDao();
    private final EmployeService employes = new EmployeService(new InMemoryEmployeDao(), HORLOGE);
    private final ClientService clients = new ClientService(new InMemoryClientDao(), new InMemoryFactureDao());
    private final MissionService service = new MissionService(dao, vehiculeDao, employes, clients,
            new CongeService(new InMemoryCongeDao(), employes, HORLOGE), HORLOGE, new UniteQuiNote(dao.journal));

    private final Long client = clients.creer("Client Test", null, null, null, null, Client.DELAI_PAR_DEFAUT).getId();
    private final Vehicule camion = new VehiculeService(vehiculeDao)
            .creer("11111-A-1", "Volvo", "FH", new BigDecimal("26"));

    private Employe chauffeur(String nom, String cin) {
        return employes.creer(nom, "Test", cin, null, Poste.CHAUFFEUR, TypeContrat.CDI, LocalDate.of(2024, 1, 1));
    }

    private Callable<Mission> reservation(Employe chauffeur, int debut, int fin) {
        return () -> service.creer(client, camion.getId(), chauffeur.getId(), "Casablanca", "Rabat", "Palettes",
                new BigDecimal("12"), H8.withHour(debut), H8.withHour(fin));
    }

    @Test
    void deuxDispatchersReserventLeMemeCamionEnMemeTempsUneSeuleMissionEstEnregistree() throws Exception {
        Employe alpha = chauffeur("Alpha", "ZZ-900001");
        Employe beta = chauffeur("Beta", "ZZ-900002");
        dao.course = true;

        ExecutorService pcs = Executors.newFixedThreadPool(2);
        List<Future<Mission>> resultats;
        try {
            resultats = pcs.invokeAll(List.of(reservation(alpha, 8, 12), reservation(beta, 10, 14)),
                    10, TimeUnit.SECONDS);
        } finally {
            pcs.shutdownNow();
        }

        int enregistrees = 0;
        List<String> refus = new ArrayList<>();
        for (Future<Mission> resultat : resultats) {
            try {
                resultat.get();
                enregistrees++;
            } catch (ExecutionException e) {
                assertTrue(e.getCause() instanceof ValidationException, () -> "refus inattendu : " + e.getCause());
                refus.add(e.getCause().getMessage());
            }
        }
        assertEquals(1, enregistrees, "un seul des deux dispatchers obtient le camion");
        assertEquals(1, dao.findAll().size());
        assertEquals(1, refus.size());
        assertTrue(refus.get(0).startsWith("Chevauchement : le véhicule 11111-A-1"), refus.get(0));
    }

    @Test
    void uneReservationVerrouilleLeCamionEtLeChauffeurAvantDeLire() {
        Employe alpha = chauffeur("Alpha", "ZZ-900001");
        Mission m = service.creer(client, camion.getId(), alpha.getId(), "Casablanca", "Rabat", null,
                new BigDecimal("12"), H8, H8.plusHours(2));
        dao.journal.clear();

        service.assigner(m.getId(), camion.getId(), alpha.getId());

        assertEquals(List.of("début", "verrou " + camion.getId() + "/" + alpha.getId(),
                "lecture véhicule " + camion.getId(), "fin"), dao.journal);
    }

    @Test
    void unRefusAnnuleLUniteSansRienEnregistrer() {
        Employe alpha = chauffeur("Alpha", "ZZ-900001");
        service.creer(client, camion.getId(), alpha.getId(), "Casablanca", "Rabat", null, new BigDecimal("12"),
                H8, H8.plusHours(4));
        dao.journal.clear();

        ValidationException refus = assertThrows(ValidationException.class,
                () -> service.creer(client, camion.getId(), alpha.getId(), "Rabat", "Fès", null,
                        new BigDecimal("12"), H8.plusHours(2), H8.plusHours(6)));

        assertTrue(refus.getMessage().startsWith("Chevauchement"));
        assertEquals("fin", dao.journal.get(dao.journal.size() - 1), "l'unité se termine aussi en cas de refus");
        assertEquals(1, dao.findAll().size());
    }
}
