package ma.translogix.dao.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import ma.translogix.dao.FactureDao;
import ma.translogix.dao.MissionDao;
import ma.translogix.dao.UniteDeTravail;
import ma.translogix.dao.memory.InMemoryCongeDao;
import ma.translogix.model.Facture;
import ma.translogix.model.ModePaiement;
import ma.translogix.model.StatutFacture;
import ma.translogix.model.StatutMission;
import ma.translogix.service.ClientService;
import ma.translogix.service.CongeService;
import ma.translogix.service.EmployeService;
import ma.translogix.service.FactureService;
import ma.translogix.service.MissionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * #76 on real MySQL: creating an invoice (insert + mission FACTUREE) and recording a payment (insert + invoice
 * PAYEE) are each one transaction. A failure on the second write must leave nothing from the first one.
 */
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class FactureTransactionTest {

    private static final long MISSION_LIVREE = 41L;
    private static final Clock HORLOGE = Clock.fixed(
            LocalDate.of(2026, 12, 7).atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());

    private ConnexionBase base;
    private UniteDeTravail unite;
    private JdbcFactureDao factures;
    private JdbcPaiementDao paiements;
    private JdbcMissionDao missions;

    @BeforeEach
    void preparer() {
        base = BaseDispatcherTest.prete();
        BaseDeTest.executer("UPDATE missions SET statut = 'LIVREE' WHERE id = " + MISSION_LIVREE);
        unite = new JdbcUniteDeTravail(base);
        factures = new JdbcFactureDao(base);
        paiements = new JdbcPaiementDao(base);
        missions = new JdbcMissionDao(base);
    }

    @Test
    void creerUneFactureMarqueLaMissionFacturee() {
        Facture facture = service(missions, factures).creer(MISSION_LIVREE, new BigDecimal("1000"), null);

        assertTrue(factures.findById(facture.getId()).isPresent());
        assertEquals(StatutMission.FACTUREE, missions.findById(MISSION_LIVREE).orElseThrow().getStatut());
    }

    @Test
    void siLeMarquageDeLaMissionEchoueAucuneFactureNeReste() {
        MissionDao enPanne = enPanneSur("update", MissionDao.class, missions);

        assertThrows(IllegalStateException.class,
                () -> service(enPanne, factures).creer(MISSION_LIVREE, new BigDecimal("1000"), null));

        assertTrue(factures.findByMission(MISSION_LIVREE).isEmpty(), "l'insert de la facture doit être annulé");
        assertEquals(StatutMission.LIVREE, missions.findById(MISSION_LIVREE).orElseThrow().getStatut());
    }

    @Test
    void siLaFactureNePassePasAPayeeAucunPaiementNeReste() {
        Facture facture = service(missions, factures).creer(MISSION_LIVREE, new BigDecimal("1000"), null);
        FactureDao enPanne = enPanneSur("update", FactureDao.class, factures);

        assertThrows(IllegalStateException.class, () -> service(missions, enPanne)
                .enregistrerPaiement(facture.getId(), ModePaiement.VIREMENT, "VIR-1", LocalDate.now(HORLOGE)));

        assertTrue(paiements.findByFacture(facture.getId()).isEmpty(), "l'insert du paiement doit être annulé");
        assertEquals(StatutFacture.EN_ATTENTE, factures.findById(facture.getId()).orElseThrow().getStatut());
    }

    private FactureService service(MissionDao missionDao, FactureDao factureDao) {
        EmployeService employes = new EmployeService(new JdbcEmployeDao(base), HORLOGE);
        ClientService clients = new ClientService(new JdbcClientDao(base), factureDao);
        MissionService missionService = new MissionService(missionDao, new JdbcVehiculeDao(base), employes,
                clients, new CongeService(new InMemoryCongeDao(), employes, HORLOGE), HORLOGE, unite);
        return new FactureService(factureDao, new JdbcClientDao(base), paiements, missionService, HORLOGE, unite);
    }

    /** The real JDBC DAO, except that {@code methode} fails after the other writes of the unit. */
    @SuppressWarnings("unchecked")
    private static <T> T enPanneSur(String methode, Class<T> type, T reel) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, m, args) -> {
            if (m.getName().equals(methode)) {
                throw new IllegalStateException("panne simulée sur " + methode);
            }
            try {
                return m.invoke(reel, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        });
    }
}
