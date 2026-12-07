package ma.translogix.dao.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import ma.translogix.dao.MissionDao;
import ma.translogix.dao.memory.InMemoryCongeDao;
import ma.translogix.model.Mission;
import ma.translogix.service.ClientService;
import ma.translogix.service.CongeService;
import ma.translogix.service.EmployeService;
import ma.translogix.service.MissionService;
import ma.translogix.util.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * [H6] Two dispatchers at the same second. The overlap check and the insert must be one locked transaction
 * (JdbcUniteDeTravail, #80), otherwise both threads see a free truck and double-book it. Real MySQL only (DB_URL): the in-memory DAOs
 * cannot show this race.
 */
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class MissionConcurrenceTest {

    private static final long CLIENT = 10L;
    private static final long CHAUFFEUR = 21L;
    private static final long CAMION = 31L;
    private static final LocalDateTime DEBUT = LocalDateTime.of(2026, 12, 10, 8, 0);
    private static final LocalDateTime FIN = LocalDateTime.of(2026, 12, 10, 12, 0);

    @Test
    void deuxCreationsSimultaneesSurLeMemeCamionNEnEnregistrentQuUneSeule() throws Exception {
        ConnexionBase base = BaseDispatcherTest.prete();
        MissionDao missions = new JdbcMissionDao(base);
        EmployeService employes = new EmployeService(new JdbcEmployeDao(base), Clock.systemDefaultZone());
        CongeService conges = new CongeService(new InMemoryCongeDao(), employes, Clock.systemDefaultZone());
        MissionService service = new MissionService(missions, new JdbcVehiculeDao(base), employes,
                new ClientService(new JdbcClientDao(base), new JdbcFactureDao(base)), conges,
                Clock.systemDefaultZone(), new JdbcUniteDeTravail(base));

        ExecutorService executeur = Executors.newFixedThreadPool(2);
        CountDownLatch prets = new CountDownLatch(2);
        CountDownLatch depart = new CountDownLatch(1);
        try {
            Callable<Mission> creation = () -> {
                prets.countDown();
                depart.await(10, TimeUnit.SECONDS);
                return service.creer(CLIENT, CAMION, CHAUFFEUR, "Casablanca", "Rabat", "Palettes",
                        new BigDecimal("12"), DEBUT, FIN);
            };
            Future<Mission> premier = executeur.submit(creation);
            Future<Mission> second = executeur.submit(creation);
            assertTrue(prets.await(10, TimeUnit.SECONDS), "les deux threads doivent être prêts");
            depart.countDown();

            List<Mission> reussites = new ArrayList<>();
            List<Throwable> echecs = new ArrayList<>();
            for (Future<Mission> future : List.of(premier, second)) {
                try {
                    reussites.add(future.get(30, TimeUnit.SECONDS));
                } catch (ExecutionException e) {
                    echecs.add(e.getCause());
                }
            }

            assertEquals(1, reussites.size(), "une seule création doit réussir");
            assertEquals(1, echecs.size(), "une seule création doit échouer");
            Throwable echec = echecs.get(0);
            assertTrue(echec instanceof ValidationException,
                    "le refus doit venir de la règle métier, obtenu : " + echec);
            String message = echec.getMessage();
            assertTrue(message != null && message.startsWith("Chevauchement : le véhicule"),
                    "message attendu « Chevauchement : le véhicule … », obtenu : " + message);

            long surLeCreneau = missions.findByVehicule(CAMION).stream()
                    .filter(m -> m.getDateDebut().isBefore(FIN) && m.getDateFin().isAfter(DEBUT))
                    .count();
            assertEquals(1, surLeCreneau, "le camion ne doit être réservé qu'une fois");
        } finally {
            executeur.shutdownNow();
        }
    }
}
