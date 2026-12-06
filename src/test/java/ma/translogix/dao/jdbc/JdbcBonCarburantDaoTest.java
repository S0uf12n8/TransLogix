package ma.translogix.dao.jdbc;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;
import ma.translogix.dao.BonCarburantDao;
import ma.translogix.dao.BonCarburantDaoContrat;
import ma.translogix.dao.DonneesException;
import ma.translogix.model.BonCarburant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** Integration test against a real MySQL (CI). Same contract as the in-memory DAO, plus the database rules. */
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class JdbcBonCarburantDaoTest extends BonCarburantDaoContrat {

    @Override
    protected BonCarburantDao daoVide() {
        return new JdbcBonCarburantDao(BaseDispatcherTest.prete());
    }

    @Test
    void refuseUneReferenceEnDoubleParLaContrainteDeLaBase() {
        dao.save(bon("BON-8841", MISSION_A, LocalDate.of(2026, 11, 20)));

        assertThrows(DonneesException.class,
                () -> dao.save(bon("BON-8841", MISSION_B, LocalDate.of(2026, 11, 21))));
    }

    @Test
    void refuseUnLitrageNegatifParLaContrainteDeLaBase() {
        BonCarburant invalide = bon("BON-8842", MISSION_A, LocalDate.of(2026, 11, 20));
        invalide.setLitres(new BigDecimal("-1.00"));

        assertThrows(DonneesException.class, () -> dao.save(invalide));
    }
}
