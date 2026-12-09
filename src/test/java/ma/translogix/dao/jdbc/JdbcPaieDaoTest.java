package ma.translogix.dao.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.YearMonth;
import ma.translogix.dao.DonneesException;
import ma.translogix.dao.EmployeDao;
import ma.translogix.dao.PaieDao;
import ma.translogix.dao.PaieDaoContrat;
import ma.translogix.model.Paie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** Integration test against a real MySQL (CI). Same contract as the in-memory DAO, plus the database rules. */
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class JdbcPaieDaoTest extends PaieDaoContrat {

    @Override
    protected PaieDao daoVide() {
        return new JdbcPaieDao(BaseRhTest.prete());
    }

    @Override
    protected EmployeDao employeDaoVide() {
        return new JdbcEmployeDao(BaseRhTest.prete());
    }

    @Test
    void ficheSansEmployeRefuseeParLaBase() {
        DonneesException ex = assertThrows(DonneesException.class,
                () -> dao.save(fiche("PAI-202611-001", 999_999L, YearMonth.of(2026, 11))));

        assertEquals(DonneesException.Type.REFERENCE_INCONNUE, ex.getType());
    }

    @Test
    void deuxFichesPourLeMemeEmployeEtLeMemeMoisRefuseesParLaBase() {
        Long employeId = employe("MAT-PAIE-101", "ZZ-PAIE-101");
        dao.save(fiche("PAI-202611-001", employeId, YearMonth.of(2026, 11)));

        assertThrows(DonneesException.class,
                () -> dao.save(fiche("PAI-202611-002", employeId, YearMonth.of(2026, 11))));
    }

    @Test
    void unNetNulEstRefuseParLaContrainteDeLaBase() {
        Long employeId = employe("MAT-PAIE-102", "ZZ-PAIE-102");
        Paie invalide = fiche("PAI-202611-001", employeId, YearMonth.of(2026, 11));
        invalide.setNet(BigDecimal.ZERO);

        assertThrows(DonneesException.class, () -> dao.save(invalide));
    }
}
