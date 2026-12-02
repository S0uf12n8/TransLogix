package ma.translogix.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;
import ma.translogix.model.GraviteIncident;
import ma.translogix.model.Incident;
import ma.translogix.model.StatutIncident;
import ma.translogix.model.TypeIncident;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What every IncidentDao must do, whatever the storage (in-memory lists or MySQL). */
public abstract class IncidentDaoContrat {

    protected static final long MISSION_A = 41L;
    protected static final long MISSION_B = 42L;

    protected IncidentDao dao;

    protected abstract IncidentDao daoVide();

    @BeforeEach
    void initialiser() {
        dao = daoVide();
    }

    protected static Incident incident(String reference, long missionId, LocalDateTime date) {
        return new Incident(null, reference, missionId, TypeIncident.PANNE, GraviteIncident.MOYENNE,
                "Pneu crevé sur la N1", "Km 42, N1", date, StatutIncident.OUVERT);
    }

    @Test
    void enregistreEtRelitUnIncident() {
        Incident cree = dao.save(incident("INC-5001", MISSION_A, LocalDateTime.of(2026, 11, 20, 10, 30)));

        assertNotNull(cree.getId());
        Incident relu = dao.findById(cree.getId()).orElseThrow();
        assertEquals("INC-5001", relu.getReference());
        assertEquals(MISSION_A, relu.getMissionId());
        assertEquals(TypeIncident.PANNE, relu.getType());
        assertEquals(GraviteIncident.MOYENNE, relu.getGravite());
        assertEquals("Pneu crevé sur la N1", relu.getDescription());
        assertEquals("Km 42, N1", relu.getLocalisation());
        assertEquals(LocalDateTime.of(2026, 11, 20, 10, 30), relu.getDateSignalement());
        assertEquals(StatutIncident.OUVERT, relu.getStatut());
    }

    @Test
    void metAJourLeStatutSansPerdreLesChamps() {
        Incident cree = dao.save(incident("INC-5002", MISSION_A, LocalDateTime.of(2026, 11, 20, 11, 0)));
        cree.setStatut(StatutIncident.RESOLU);
        dao.update(cree);

        Incident relu = dao.findById(cree.getId()).orElseThrow();
        assertEquals(StatutIncident.RESOLU, relu.getStatut());
        assertEquals("INC-5002", relu.getReference());
        assertEquals("Pneu crevé sur la N1", relu.getDescription());
    }

    @Test
    void refuseUneMiseAJourSurUnIdInconnu() {
        Incident inconnu = incident("INC-9999", MISSION_A, LocalDateTime.of(2026, 11, 20, 10, 0));
        inconnu.setId(999999L);
        assertThrows(IllegalArgumentException.class, () -> dao.update(inconnu));
    }

    @Test
    void trouveLesIncidentsDUneMission() {
        dao.save(incident("INC-5001", MISSION_A, LocalDateTime.of(2026, 11, 18, 9, 0)));
        dao.save(incident("INC-5002", MISSION_A, LocalDateTime.of(2026, 11, 19, 9, 0)));
        dao.save(incident("INC-5003", MISSION_B, LocalDateTime.of(2026, 11, 20, 9, 0)));

        List<Incident> mission = dao.findByMission(MISSION_A);
        assertEquals(List.of("INC-5002", "INC-5001"),
                mission.stream().map(Incident::getReference).toList());
        assertTrue(dao.findByMission(99L).isEmpty());
    }

    @Test
    void listeTousLesIncidents() {
        assertTrue(dao.findAll().isEmpty());
        dao.save(incident("INC-5001", MISSION_A, LocalDateTime.of(2026, 11, 18, 9, 0)));
        dao.save(incident("INC-5002", MISSION_B, LocalDateTime.of(2026, 11, 19, 9, 0)));

        assertEquals(2, dao.findAll().size());
    }

    @Test
    void supprimeUnIncident() {
        Incident cree = dao.save(incident("INC-5001", MISSION_A, LocalDateTime.of(2026, 11, 20, 9, 0)));
        dao.delete(cree.getId());

        assertTrue(dao.findById(cree.getId()).isEmpty());
    }
}
