package ma.translogix.dao.jdbc;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;
import ma.translogix.dao.DonneesException;
import ma.translogix.dao.IncidentDao;
import ma.translogix.dao.IncidentDaoContrat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** Integration test against a real MySQL (CI). Same contract as the in-memory DAO, plus the database rules. */
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class JdbcIncidentDaoTest extends IncidentDaoContrat {

    @Override
    protected IncidentDao daoVide() {
        return new JdbcIncidentDao(BaseDispatcherTest.prete());
    }

    @Test
    void refuseUneReferenceEnDoubleParLaContrainteDeLaBase() {
        dao.save(incident("INC-5001", MISSION_A, LocalDateTime.of(2026, 11, 20, 10, 0)));

        assertThrows(DonneesException.class,
                () -> dao.save(incident("INC-5001", MISSION_B, LocalDateTime.of(2026, 11, 21, 10, 0))));
    }

    @Test
    void refuseUneMissionInconnueParLaCleEtrangere() {
        assertThrows(DonneesException.class,
                () -> dao.save(incident("INC-5002", 99L, LocalDateTime.of(2026, 11, 20, 10, 0))));
    }
}
