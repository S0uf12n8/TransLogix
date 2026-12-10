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
import java.util.List;
import ma.translogix.dao.memory.InMemoryAuditDao;
import ma.translogix.dao.memory.InMemoryClientDao;
import ma.translogix.dao.memory.InMemoryDepenseDao;
import ma.translogix.dao.memory.InMemoryFactureDao;
import ma.translogix.dao.memory.InMemoryIncidentDao;
import ma.translogix.model.Client;
import ma.translogix.model.Depense;
import ma.translogix.model.Employe;
import ma.translogix.model.GraviteIncident;
import ma.translogix.model.Incident;
import ma.translogix.model.Mission;
import ma.translogix.model.StatutDepense;
import ma.translogix.model.StatutIncident;
import ma.translogix.model.TypeDepense;
import ma.translogix.model.TypeIncident;
import ma.translogix.util.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * What the driver sends from his space: the incident reaches the dispatcher's list, the receipt the
 * accountant's list, and only for his own missions.
 */
class DeclarationsChauffeurServiceTest {

    private static final Clock HORLOGE = Clock.fixed(Instant.parse("2026-01-20T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 1, 20);
    private static final Long COMPTE_ALPHA = 501L;

    private MissionsDeTest flotte;
    private Long client;
    private Employe beta;
    private IncidentService incidents;
    private DepenseService depenses;
    private DeclarationsChauffeurService declarations;

    @BeforeEach
    void setUp() {
        InMemoryClientDao clientDao = new InMemoryClientDao();
        flotte = new MissionsDeTest(clientDao, new InMemoryFactureDao(), HORLOGE);
        client = clientDao.save(new Client(null, "Client Test", null, null, null, null, 30)).getId();
        flotte.employes.lierCompte(flotte.chauffeur.getId(), COMPTE_ALPHA);
        beta = flotte.nouveauChauffeur("Beta");
        EspaceChauffeurService espace =
                new EspaceChauffeurService(flotte.missions, flotte.employeDao, () -> COMPTE_ALPHA);
        incidents = new IncidentService(new InMemoryIncidentDao(), flotte.missions, HORLOGE);
        AuditService audit = new AuditService(new InMemoryAuditDao(), HORLOGE, () -> "comptable@translogix.ma");
        depenses = new DepenseService(new InMemoryDepenseDao(), audit, flotte.missions, flotte.employes, HORLOGE,
                () -> "chauffeur@translogix.ma");
        declarations = new DeclarationsChauffeurService(espace, incidents, depenses, HORLOGE);
    }

    private Mission enCours(Employe pour) {
        Mission m = flotte.planifiee(client, pour);
        flotte.missions.demarrer(m.getId());
        return flotte.missions.trouver(m.getId());
    }

    @Test
    void lIncidentDuChauffeurArriveChezLeDispatcher() {
        Mission mission = enCours(flotte.chauffeur);

        Incident incident = declarations.signalerIncident(mission.getId(), TypeIncident.PANNE,
                GraviteIncident.URGENTE, "Fuite d'huile", "A1 sortie Bouznika");

        assertEquals(List.of(incident.getId()), incidents.lister().stream().map(Incident::getId).toList());
        assertEquals(StatutIncident.OUVERT, incident.getStatut());
        assertEquals(LocalDateTime.now(HORLOGE), incident.getDateSignalement());
        assertEquals(List.of(incident.getId()), declarations.mesIncidents().stream().map(Incident::getId).toList());
    }

    @Test
    void unIncidentSurLaMissionDUnAutreChauffeurEstRefuse() {
        Mission autre = flotte.planifiee(client, beta);

        ValidationException refus = assertThrows(ValidationException.class, () -> declarations.signalerIncident(
                autre.getId(), TypeIncident.PANNE, GraviteIncident.FAIBLE, "Pneu", "Rabat"));

        assertEquals("Cette mission n'est pas affectée à votre compte.", refus.getMessage());
        assertTrue(incidents.lister().isEmpty());
    }

    @Test
    void leChauffeurNeVoitQueSesIncidentsEtSesMissionsDeclarables() {
        Mission mienne = flotte.planifiee(client);
        Mission autre = flotte.planifiee(client, beta);
        flotte.livree(client); // delivered: no incident any more
        incidents.declarer(autre.getId(), TypeIncident.PANNE, GraviteIncident.FAIBLE, "Pneu", "Rabat",
                LocalDateTime.now(HORLOGE));

        assertEquals(List.of(mienne.getId()), declarations.missionsPourIncident().stream().map(Mission::getId).toList());
        assertTrue(declarations.mesIncidents().isEmpty());
    }

    @Test
    void leRecuDuChauffeurArriveEnAttenteChezLeComptable() {
        Mission mission = enCours(flotte.chauffeur);

        Depense recu = declarations.soumettreRecu(mission.getId(), TypeDepense.CARBURANT, "Station Afriquia",
                new BigDecimal("850.50"), new BigDecimal("62.40"));

        assertEquals(StatutDepense.EN_ATTENTE, recu.getStatut());
        assertEquals(AUJOURDHUI, recu.getDate());
        assertEquals(flotte.chauffeur.getId(), recu.getChauffeurId());
        assertEquals(List.of(recu.getId()), depenses.lister().stream().map(Depense::getId).toList());
        assertEquals(List.of(recu.getId()), declarations.mesRecus().stream().map(Depense::getId).toList());
    }

    @Test
    void unRecuSurLaMissionDUnAutreChauffeurEstRefuse() {
        Mission autre = enCours(beta);

        assertThrows(ValidationException.class, () -> declarations.soumettreRecu(autre.getId(),
                TypeDepense.PEAGE, "Péage Bouznika", new BigDecimal("25.00"), null));

        assertTrue(depenses.lister().isEmpty());
    }

    @Test
    void sansMissionChoisieLeRecuEtLIncidentSontRefuses() {
        assertThrows(ValidationException.class, () -> declarations.soumettreRecu(null, TypeDepense.PEAGE,
                "Péage", new BigDecimal("25.00"), null));
        assertThrows(ValidationException.class, () -> declarations.signalerIncident(null,
                TypeIncident.PANNE, GraviteIncident.FAIBLE, "Pneu", "Rabat"));
    }

    @Test
    void lesRecusNeSAttachentQuAUneMissionCommencee() {
        flotte.planifiee(client);
        Mission enCours = enCours(flotte.chauffeur);
        Mission livree = flotte.livree(client);
        enCours(beta);

        assertEquals(List.of(enCours.getId(), livree.getId()).stream().sorted().toList(),
                declarations.missionsPourRecu().stream().map(Mission::getId).sorted().toList());
    }

    @Test
    void laSyntheseCompteLAttenteEtLeValideDuMoisSeulement() {
        List<Depense> recus = List.of(
                recu(StatutDepense.EN_ATTENTE, "100.00", AUJOURDHUI),
                recu(StatutDepense.EN_ATTENTE, "50.50", AUJOURDHUI.minusMonths(1)),
                recu(StatutDepense.VALIDEE, "200.00", AUJOURDHUI.withDayOfMonth(1)),
                recu(StatutDepense.VALIDEE, "999.00", AUJOURDHUI.minusMonths(1)),
                recu(StatutDepense.REFUSEE, "70.00", AUJOURDHUI));

        DeclarationsChauffeurService.SyntheseRecus synthese = declarations.synthese(recus);

        assertEquals(0, new BigDecimal("150.50").compareTo(synthese.enAttente()));
        assertEquals(0, new BigDecimal("200.00").compareTo(synthese.valideCeMois()));
    }

    @Test
    void sansRecuLaSyntheseEstAZero() {
        assertEquals(DeclarationsChauffeurService.SyntheseRecus.VIDE, declarations.synthese(List.of()));
    }

    private static Depense recu(StatutDepense statut, String montant, LocalDate date) {
        Depense d = new Depense();
        d.setStatut(statut);
        d.setMontant(new BigDecimal(montant));
        d.setDate(date);
        return d;
    }
}
