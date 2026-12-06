package ma.translogix.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import ma.translogix.model.StatutVehicule;
import ma.translogix.model.Vehicule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** What every VehiculeDao must do, whatever the storage (in-memory lists or MySQL). */
public abstract class VehiculeDaoContrat {

    protected VehiculeDao dao;

    protected abstract VehiculeDao daoVide();

    @BeforeEach
    void initialiser() {
        dao = daoVide();
    }

    protected static Vehicule vehicule(String matricule, StatutVehicule statut) {
        return new Vehicule(null, matricule, "Volvo", "FH", new BigDecimal("26.00"), statut);
    }

    @Test
    void enregistreEtRelitUnVehicule() {
        Vehicule cree = dao.save(vehicule("11111-A-1", StatutVehicule.EN_SERVICE));

        assertNotNull(cree.getId());
        Vehicule relu = dao.findById(cree.getId()).orElseThrow();
        assertEquals("11111-A-1", relu.getMatricule());
        assertEquals("Volvo", relu.getMarque());
        assertEquals("FH", relu.getModele());
        assertEquals(new BigDecimal("26.00"), relu.getCapaciteTonnes());
        assertEquals(StatutVehicule.EN_SERVICE, relu.getStatut());
    }

    @Test
    void gardeLesChampsOptionnelsVides() {
        Vehicule cree = dao.save(new Vehicule(null, "22222-B-2", null, null, new BigDecimal("32.00"),
                StatutVehicule.EN_SERVICE));

        Vehicule relu = dao.findById(cree.getId()).orElseThrow();
        assertNull(relu.getMarque());
        assertNull(relu.getModele());
    }

    @Test
    void metAJourLeStatutSansPerdreLaCapacite() {
        Vehicule cree = dao.save(vehicule("33333-C-3", StatutVehicule.EN_SERVICE));
        cree.setStatut(StatutVehicule.MAINTENANCE);
        dao.update(cree);

        Vehicule relu = dao.findById(cree.getId()).orElseThrow();
        assertEquals(StatutVehicule.MAINTENANCE, relu.getStatut());
        assertEquals(new BigDecimal("26.00"), relu.getCapaciteTonnes());
    }

    @Test
    void refuseUneMiseAJourSurUnIdInconnu() {
        Vehicule inconnu = vehicule("44444-D-4", StatutVehicule.EN_SERVICE);
        inconnu.setId(999999L);
        assertThrows(IllegalArgumentException.class, () -> dao.update(inconnu));
    }

    @Test
    void trouveParMatricule() {
        Vehicule cree = dao.save(vehicule("55555-E-5", StatutVehicule.EN_SERVICE));

        assertEquals(cree.getId(), dao.findByMatricule("55555-E-5").orElseThrow().getId());
        assertTrue(dao.findByMatricule("99999-Z-9").isEmpty());
        assertTrue(dao.findByMatricule(null).isEmpty());
    }

    @Test
    void listeTousLesVehicules() {
        assertTrue(dao.findAll().isEmpty());
        dao.save(vehicule("11111-A-1", StatutVehicule.EN_SERVICE));
        dao.save(vehicule("22222-B-2", StatutVehicule.HORS_SERVICE));

        List<Vehicule> tout = dao.findAll();
        assertEquals(2, tout.size());
        assertEquals(List.of("11111-A-1", "22222-B-2"), tout.stream().map(Vehicule::getMatricule).toList());
    }
}
