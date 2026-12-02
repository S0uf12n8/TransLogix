package ma.translogix.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import ma.translogix.model.BonCarburant;
import ma.translogix.model.StatutBonCarburant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What every BonCarburantDao must do, whatever the storage (in-memory lists or MySQL). */
public abstract class BonCarburantDaoContrat {

    protected static final long MISSION_A = 41L;
    protected static final long MISSION_B = 42L;
    protected static final long VEHICULE = 31L;
    protected static final long CHAUFFEUR = 21L;

    protected BonCarburantDao dao;

    protected abstract BonCarburantDao daoVide();

    @BeforeEach
    void initialiser() {
        dao = daoVide();
    }

    protected static BonCarburant bon(String reference, long missionId, LocalDate date) {
        return new BonCarburant(null, reference, missionId, VEHICULE, CHAUFFEUR, "Station ZZ Casablanca",
                new BigDecimal("420.50"), new BigDecimal("6100.00"), date, StatutBonCarburant.VALIDE);
    }

    @Test
    void enregistreEtRelitUnBon() {
        BonCarburant cree = dao.save(bon("BON-8841", MISSION_A, LocalDate.of(2026, 11, 20)));

        assertNotNull(cree.getId());
        BonCarburant relu = dao.findById(cree.getId()).orElseThrow();
        assertEquals("BON-8841", relu.getReference());
        assertEquals(MISSION_A, relu.getMissionId());
        assertEquals(VEHICULE, relu.getVehiculeId());
        assertEquals(CHAUFFEUR, relu.getChauffeurId());
        assertEquals("Station ZZ Casablanca", relu.getStation());
        assertEquals(new BigDecimal("420.50"), relu.getLitres());
        assertEquals(new BigDecimal("6100.00"), relu.getMontant());
        assertEquals(LocalDate.of(2026, 11, 20), relu.getDate());
        assertEquals(StatutBonCarburant.VALIDE, relu.getStatut());
    }

    @Test
    void metAJourLeStatutSansPerdreLesMontants() {
        BonCarburant cree = dao.save(bon("BON-8842", MISSION_A, LocalDate.of(2026, 11, 20)));
        cree.setStatut(StatutBonCarburant.EN_ATTENTE_RECU);
        dao.update(cree);

        BonCarburant relu = dao.findById(cree.getId()).orElseThrow();
        assertEquals(StatutBonCarburant.EN_ATTENTE_RECU, relu.getStatut());
        assertEquals(new BigDecimal("420.50"), relu.getLitres());
        assertEquals(new BigDecimal("6100.00"), relu.getMontant());
        assertEquals("Station ZZ Casablanca", relu.getStation());
    }

    @Test
    void refuseUneMiseAJourSurUnIdInconnu() {
        BonCarburant inconnu = bon("BON-9999", MISSION_A, LocalDate.of(2026, 11, 20));
        inconnu.setId(999999L);
        assertThrows(IllegalArgumentException.class, () -> dao.update(inconnu));
    }

    @Test
    void trouveLesBonsDUneMission() {
        dao.save(bon("BON-8841", MISSION_A, LocalDate.of(2026, 11, 18)));
        dao.save(bon("BON-8842", MISSION_A, LocalDate.of(2026, 11, 19)));
        dao.save(bon("BON-8843", MISSION_B, LocalDate.of(2026, 11, 20)));

        List<BonCarburant> mission = dao.findByMission(MISSION_A);
        assertEquals(List.of("BON-8842", "BON-8841"),
                mission.stream().map(BonCarburant::getReference).toList());
        assertTrue(dao.findByMission(99L).isEmpty());
    }

    @Test
    void listeTousLesBons() {
        assertTrue(dao.findAll().isEmpty());
        dao.save(bon("BON-8841", MISSION_A, LocalDate.of(2026, 11, 18)));
        dao.save(bon("BON-8842", MISSION_B, LocalDate.of(2026, 11, 19)));

        assertEquals(2, dao.findAll().size());
    }

    @Test
    void supprimeUnBon() {
        BonCarburant cree = dao.save(bon("BON-8841", MISSION_A, LocalDate.of(2026, 11, 20)));
        dao.delete(cree.getId());

        assertTrue(dao.findById(cree.getId()).isEmpty());
    }
}
