package ma.translogix.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import ma.translogix.model.Employe;
import ma.translogix.model.ModePaiementSalaire;
import ma.translogix.model.Paie;
import ma.translogix.model.Poste;
import ma.translogix.model.StatutPaie;
import ma.translogix.model.TypeContrat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * What every PaieDao must do, whatever the storage. The memory and MySQL implementations pass the same
 * tests; only the way empty DAOs are built changes.
 */
public abstract class PaieDaoContrat {

    protected PaieDao dao;
    protected EmployeDao employes;

    protected abstract PaieDao daoVide();

    /** Used to create the employee required by the MySQL foreign key. */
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

    protected static Paie fiche(String numero, Long employeId, YearMonth periode) {
        return new Paie(null, numero, employeId, periode, new BigDecimal("6000.00"), new BigDecimal("500.00"),
                new BigDecimal("250.00"), new BigDecimal("6250.00"), null, null, null, StatutPaie.EN_ATTENTE);
    }

    @Test
    void saveDonneUnIdEtRelitTousLesChamps() {
        Long employeId = employe("MAT-PAIE-001", "ZZ-PAIE-001");
        Paie cree = dao.save(fiche("PAI-202611-001", employeId, YearMonth.of(2026, 11)));

        assertNotNull(cree.getId());
        Paie relue = dao.findById(cree.getId()).orElseThrow();
        assertEquals("PAI-202611-001", relue.getNumero());
        assertEquals(employeId, relue.getEmployeId());
        assertEquals(YearMonth.of(2026, 11), relue.getPeriode());
        assertEquals(new BigDecimal("6000.00"), relue.getSalaireBase());
        assertEquals(new BigDecimal("500.00"), relue.getPrimes());
        assertEquals(new BigDecimal("250.00"), relue.getDeductions());
        assertEquals(new BigDecimal("6250.00"), relue.getNet());
        assertEquals(StatutPaie.EN_ATTENTE, relue.getStatut());
        assertNull(relue.getDatePaiement());
        assertNull(relue.getModePaiement());
        assertNull(relue.getReference());
    }

    @Test
    void updateEnregistreLePaiementDuSalaire() {
        Long employeId = employe("MAT-PAIE-002", "ZZ-PAIE-002");
        Paie fiche = dao.save(fiche("PAI-202611-001", employeId, YearMonth.of(2026, 11)));
        fiche.setStatut(StatutPaie.PAYEE);
        fiche.setModePaiement(ModePaiementSalaire.VIREMENT);
        fiche.setReference("VIR-TEST-001");
        fiche.setDatePaiement(LocalDate.of(2026, 12, 2));

        dao.update(fiche);

        Paie relue = dao.findById(fiche.getId()).orElseThrow();
        assertEquals(StatutPaie.PAYEE, relue.getStatut());
        assertEquals(ModePaiementSalaire.VIREMENT, relue.getModePaiement());
        assertEquals("VIR-TEST-001", relue.getReference());
        assertEquals(LocalDate.of(2026, 12, 2), relue.getDatePaiement());
        assertEquals(new BigDecimal("6250.00"), relue.getNet());
    }

    @Test
    void updateSurUnIdInconnuEstRefuse() {
        Long employeId = employe("MAT-PAIE-003", "ZZ-PAIE-003");
        Paie inconnue = fiche("PAI-202611-009", employeId, YearMonth.of(2026, 11));
        inconnue.setId(999_999L);

        assertThrows(IllegalArgumentException.class, () -> dao.update(inconnue));
    }

    @Test
    void retrouveUneFicheParEmployeEtMois() {
        Long premier = employe("MAT-PAIE-004", "ZZ-PAIE-004");
        Long second = employe("MAT-PAIE-005", "ZZ-PAIE-005");
        dao.save(fiche("PAI-202610-001", premier, YearMonth.of(2026, 10)));
        Paie novembre = dao.save(fiche("PAI-202611-001", premier, YearMonth.of(2026, 11)));
        dao.save(fiche("PAI-202611-002", second, YearMonth.of(2026, 11)));

        assertEquals(novembre.getId(),
                dao.findByEmployeEtPeriode(premier, YearMonth.of(2026, 11)).orElseThrow().getId());
        assertTrue(dao.findByEmployeEtPeriode(premier, YearMonth.of(2026, 9)).isEmpty());
    }

    @Test
    void retrouveUneFicheParNumero() {
        Long employeId = employe("MAT-PAIE-006", "ZZ-PAIE-006");
        Paie cree = dao.save(fiche("PAI-202611-001", employeId, YearMonth.of(2026, 11)));

        assertEquals(cree.getId(), dao.findByNumero("PAI-202611-001").orElseThrow().getId());
        assertTrue(dao.findByNumero("PAI-209901-001").isEmpty());
    }

    @Test
    void listeToutesLesFichesDansLOrdreDeCreation() {
        assertTrue(dao.findAll().isEmpty());
        Long employeId = employe("MAT-PAIE-007", "ZZ-PAIE-007");
        dao.save(fiche("PAI-202610-001", employeId, YearMonth.of(2026, 10)));
        dao.save(fiche("PAI-202611-001", employeId, YearMonth.of(2026, 11)));

        List<Paie> toutes = dao.findAll();
        assertEquals(List.of("PAI-202610-001", "PAI-202611-001"), toutes.stream().map(Paie::getNumero).toList());
    }
}
