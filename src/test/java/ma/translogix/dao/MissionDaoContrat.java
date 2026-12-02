package ma.translogix.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;
import ma.translogix.model.Mission;
import ma.translogix.model.StatutMission;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What every MissionDao must do, whatever the storage (in-memory lists or MySQL). */
public abstract class MissionDaoContrat {

    protected MissionDao dao;

    protected abstract MissionDao daoVide();

    @BeforeEach
    void initialiser() {
        dao = daoVide();
    }

    protected static Mission mission(String reference, Long chauffeurId, Long vehiculeId, StatutMission statut) {
        return new Mission(null, reference, 10L, vehiculeId, chauffeurId, "Casablanca", "Rabat",
                "Cargaison ZZ", new BigDecimal("20.00"),
                LocalDateTime.of(2026, 11, 17, 8, 0), LocalDateTime.of(2026, 11, 17, 14, 0), statut);
    }

    @Test
    void enregistreEtRelitUneMission() {
        Mission cree = dao.save(mission("TRJ-9001", 21L, 31L, StatutMission.PLANIFIEE));

        assertNotNull(cree.getId());
        Mission relue = dao.findById(cree.getId()).orElseThrow();
        assertEquals("TRJ-9001", relue.getReference());
        assertEquals(10L, relue.getClientId());
        assertEquals(31L, relue.getVehiculeId());
        assertEquals(21L, relue.getChauffeurId());
        assertEquals("Casablanca", relue.getVilleDepart());
        assertEquals("Rabat", relue.getVilleArrivee());
        assertEquals("Cargaison ZZ", relue.getCargaison());
        assertEquals(new BigDecimal("20.00"), relue.getPoidsTonnes());
        assertEquals(LocalDateTime.of(2026, 11, 17, 8, 0), relue.getDateDebut());
        assertEquals(LocalDateTime.of(2026, 11, 17, 14, 0), relue.getDateFin());
        assertEquals(StatutMission.PLANIFIEE, relue.getStatut());
    }

    @Test
    void metAJourLeStatutSansPerdreLesChamps() {
        Mission cree = dao.save(mission("TRJ-9002", 21L, 31L, StatutMission.PLANIFIEE));
        cree.setStatut(StatutMission.EN_COURS);
        dao.update(cree);

        Mission relue = dao.findById(cree.getId()).orElseThrow();
        assertEquals(StatutMission.EN_COURS, relue.getStatut());
        assertEquals("TRJ-9002", relue.getReference());
        assertEquals(new BigDecimal("20.00"), relue.getPoidsTonnes());
    }

    @Test
    void refuseUneMiseAJourSurUnIdInconnu() {
        Mission inconnue = mission("TRJ-9999", 21L, 31L, StatutMission.PLANIFIEE);
        inconnue.setId(999999L);
        assertThrows(IllegalArgumentException.class, () -> dao.update(inconnue));
    }

    @Test
    void trouveParVehiculeEtParChauffeur() {
        dao.save(mission("TRJ-9001", 21L, 31L, StatutMission.PLANIFIEE));
        dao.save(mission("TRJ-9002", 22L, 31L, StatutMission.EN_COURS));
        dao.save(mission("TRJ-9003", 21L, 32L, StatutMission.LIVREE));

        assertEquals(2, dao.findByVehicule(31L).size());
        assertEquals(2, dao.findByChauffeur(21L).size());
        assertTrue(dao.findByVehicule(99L).isEmpty());
    }

    @Test
    void compteParStatutInclutLesZeros() {
        dao.save(mission("TRJ-9001", 21L, 31L, StatutMission.PLANIFIEE));
        dao.save(mission("TRJ-9002", 22L, 32L, StatutMission.PLANIFIEE));
        dao.save(mission("TRJ-9003", 23L, 33L, StatutMission.LIVREE));

        Map<StatutMission, Long> comptes = dao.compterParStatut();
        assertEquals(2L, comptes.get(StatutMission.PLANIFIEE));
        assertEquals(0L, comptes.get(StatutMission.EN_COURS));
        assertEquals(1L, comptes.get(StatutMission.LIVREE));
        assertEquals(0L, comptes.get(StatutMission.ANNULEE));
        assertEquals(0L, comptes.get(StatutMission.FACTUREE));
    }

    @Test
    void trouveLesVehiculesEnMissionSansDoublon() {
        dao.save(mission("TRJ-9001", 21L, 31L, StatutMission.EN_COURS));
        dao.save(mission("TRJ-9002", 22L, 31L, StatutMission.EN_COURS));
        dao.save(mission("TRJ-9003", 23L, 32L, StatutMission.PLANIFIEE));

        Set<Long> enMission = dao.findVehiculesEnMission();
        assertEquals(Set.of(31L), enMission);
        assertFalse(enMission.contains(32L));
    }
}
