package ma.translogix.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import ma.translogix.model.DemandeConge;
import ma.translogix.model.Employe;
import ma.translogix.model.Poste;
import ma.translogix.model.StatutConge;
import ma.translogix.model.TypeConge;
import ma.translogix.model.TypeContrat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * What every CongeDao must do, whatever the storage. The memory and MySQL implementations pass the
 * same tests; only the way empty DAOs are built changes.
 */
public abstract class CongeDaoContrat {

    private static final LocalDate LUNDI = LocalDate.of(2026, 11, 16);
    private static final LocalDate VENDREDI = LocalDate.of(2026, 11, 20);
    private static final LocalDate LUNDI_SUIVANT = LocalDate.of(2026, 11, 23);
    private static final LocalDate VENDREDI_SUIVANT = LocalDate.of(2026, 11, 27);
    private static final LocalDate DATE_DEMANDE = LocalDate.of(2026, 11, 2);

    protected CongeDao dao;
    protected EmployeDao employes;

    protected abstract CongeDao daoVide();

    /** Used to create the parent employee required by the MySQL foreign key. */
    protected abstract EmployeDao employeDaoVide();

    @BeforeEach
    void preparer() {
        dao = daoVide();
        employes = employeDaoVide();
    }

    protected Long employe(String matricule, String cin) {
        return employes.save(new Employe(null, matricule, "EmployeFictif", "PrenomFictif", cin, null,
                Poste.CHAUFFEUR, TypeContrat.CDI, LocalDate.of(2023, 1, 10), true, null)).getId();
    }

    protected static DemandeConge demande(Long employeId, TypeConge type, LocalDate debut, LocalDate fin,
                                          StatutConge statut) {
        return new DemandeConge(null, employeId, type, debut, fin, 1, statut, null, DATE_DEMANDE);
    }

    @Test
    void saveDonneUnIdEtRelitTousLesChamps() {
        Long employeId = employe("MAT-CONGE-001", "ZZ-CONGE-001");
        DemandeConge cree = dao.save(new DemandeConge(null, employeId, TypeConge.PAYE, LUNDI, VENDREDI, 5,
                StatutConge.EN_ATTENTE, "Motif fictif", DATE_DEMANDE));
        assertNotNull(cree.getId());
        assertTrue(dao.findById(null).isEmpty());
        DemandeConge relu = dao.findById(cree.getId()).orElseThrow();
        assertEquals(employeId, relu.getEmployeId());
        assertEquals(TypeConge.PAYE, relu.getType());
        assertEquals(LUNDI, relu.getDateDebut());
        assertEquals(VENDREDI, relu.getDateFin());
        assertEquals(5, relu.getNbJours());
        assertEquals(StatutConge.EN_ATTENTE, relu.getStatut());
        assertEquals("Motif fictif", relu.getMotif());
        assertEquals(DATE_DEMANDE, relu.getDateDemande());
    }

    @Test
    void idsDistinctsEtFindAllRenvoieTout() {
        Long employeId = employe("MAT-CONGE-002", "ZZ-CONGE-002");
        dao.save(demande(employeId, TypeConge.PAYE, LUNDI, VENDREDI, StatutConge.EN_ATTENTE));
        dao.save(demande(employeId, TypeConge.MALADIE, LUNDI_SUIVANT, VENDREDI_SUIVANT, StatutConge.APPROUVE));
        List<DemandeConge> demandes = dao.findAll();
        assertEquals(2, demandes.size());
        assertNotEquals(demandes.get(0).getId(), demandes.get(1).getId());
    }

    @Test
    void findByEmployeNeRenvoieQueSesDemandes() {
        Long premier = employe("MAT-CONGE-004", "ZZ-CONGE-004");
        Long second = employe("MAT-CONGE-005", "ZZ-CONGE-005");
        dao.save(demande(premier, TypeConge.PAYE, LUNDI, VENDREDI, StatutConge.EN_ATTENTE));
        dao.save(demande(second, TypeConge.MALADIE, LUNDI_SUIVANT, VENDREDI_SUIVANT, StatutConge.APPROUVE));
        List<DemandeConge> demandes = dao.findByEmploye(premier);
        assertEquals(1, demandes.size());
        assertEquals(TypeConge.PAYE, demandes.get(0).getType());
        assertTrue(dao.findByEmploye(999_999L).isEmpty());
        assertTrue(dao.findByEmploye(null).isEmpty());
    }

    @Test
    void findByStatutNeRenvoieQueCeStatut() {
        Long employeId = employe("MAT-CONGE-006", "ZZ-CONGE-006");
        dao.save(demande(employeId, TypeConge.PAYE, LUNDI, VENDREDI, StatutConge.EN_ATTENTE));
        dao.save(demande(employeId, TypeConge.MALADIE, LUNDI_SUIVANT, VENDREDI_SUIVANT, StatutConge.APPROUVE));
        dao.save(demande(employeId, TypeConge.EXCEPTIONNEL, VENDREDI_SUIVANT, VENDREDI_SUIVANT.plusDays(1),
                StatutConge.APPROUVE));
        assertEquals(1, dao.findByStatut(StatutConge.EN_ATTENTE).size());
        assertEquals(2, dao.findByStatut(StatutConge.APPROUVE).size());
        assertTrue(dao.findByStatut(StatutConge.REFUSE).isEmpty());
        assertTrue(dao.findByStatut(null).isEmpty());
    }

    @Test
    void updateRemplaceTousLesChampsYComprisNull() {
        Long premier = employe("MAT-CONGE-007", "ZZ-CONGE-007");
        Long second = employe("MAT-CONGE-008", "ZZ-CONGE-008");
        DemandeConge cree = new DemandeConge(null, premier, TypeConge.PAYE, LUNDI, VENDREDI, 1,
                StatutConge.EN_ATTENTE, "Motif avant", DATE_DEMANDE);
        dao.save(cree);
        cree.setEmployeId(second);
        cree.setType(TypeConge.EXCEPTIONNEL);
        cree.setDateDebut(LUNDI_SUIVANT);
        cree.setDateFin(VENDREDI_SUIVANT);
        cree.setNbJours(3);
        cree.setStatut(StatutConge.REFUSE);
        cree.setMotif(null);
        cree.setDateDemande(VENDREDI);
        dao.update(cree);
        DemandeConge relu = dao.findById(cree.getId()).orElseThrow();
        assertEquals(second, relu.getEmployeId());
        assertEquals(TypeConge.EXCEPTIONNEL, relu.getType());
        assertEquals(LUNDI_SUIVANT, relu.getDateDebut());
        assertEquals(VENDREDI_SUIVANT, relu.getDateFin());
        assertEquals(3, relu.getNbJours());
        assertEquals(StatutConge.REFUSE, relu.getStatut());
        assertNull(relu.getMotif());
        assertEquals(VENDREDI, relu.getDateDemande());
    }

    @Test
    void updateDUnIdInconnuEstRefuse() {
        Long employeId = employe("MAT-CONGE-009", "ZZ-CONGE-009");
        DemandeConge fantome = demande(employeId, TypeConge.PAYE, LUNDI, VENDREDI, StatutConge.EN_ATTENTE);
        fantome.setId(999_999L);
        assertThrows(IllegalArgumentException.class, () -> dao.update(fantome));
    }

    @Test
    void deleteSupprimeEtIdInconnuNeFaitRien() {
        Long employeId = employe("MAT-CONGE-010", "ZZ-CONGE-010");
        DemandeConge cree = dao.save(demande(employeId, TypeConge.PAYE, LUNDI, VENDREDI, StatutConge.EN_ATTENTE));

        dao.delete(cree.getId());
        dao.delete(999_999L);
        dao.delete(null);

        assertTrue(dao.findById(cree.getId()).isEmpty());
        assertTrue(dao.findAll().isEmpty());
    }
}
