package ma.translogix.dao.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import ma.translogix.dao.CongeDao;
import ma.translogix.dao.CongeDaoContrat;
import ma.translogix.dao.DonneesException;
import ma.translogix.dao.EmployeDao;
import ma.translogix.model.StatutConge;
import ma.translogix.model.TypeConge;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** Integration test against a real MySQL (CI). Same contract as the in-memory DAO, plus the foreign key. */
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class JdbcCongeDaoTest extends CongeDaoContrat {

    @Override
    protected CongeDao daoVide() {
        return new JdbcCongeDao(BaseRhTest.prete());
    }

    @Override
    protected EmployeDao employeDaoVide() {
        return new JdbcEmployeDao(BaseRhTest.prete());
    }

    @Test
    void demandeSansEmployeRefuseParLaBase() {
        DonneesException ex = assertThrows(DonneesException.class,
                () -> dao.save(demande(999_999L, TypeConge.PAYE, LocalDate.of(2026, 11, 16),
                        LocalDate.of(2026, 11, 20), StatutConge.EN_ATTENTE)));

        assertEquals(DonneesException.Type.REFERENCE_INCONNUE, ex.getType());
    }
}
