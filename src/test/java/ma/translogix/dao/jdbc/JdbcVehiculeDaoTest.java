package ma.translogix.dao.jdbc;

import static org.junit.jupiter.api.Assertions.assertThrows;

import ma.translogix.dao.DonneesException;
import ma.translogix.dao.VehiculeDao;
import ma.translogix.dao.VehiculeDaoContrat;
import ma.translogix.model.StatutVehicule;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** Integration test against a real MySQL (CI). Same contract as the in-memory DAO, plus the database rules. */
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class JdbcVehiculeDaoTest extends VehiculeDaoContrat {

    @Override
    protected VehiculeDao daoVide() {
        return new JdbcVehiculeDao(BaseDeTest.prete());
    }

    @Test
    void refuseUnMatriculeEnDoubleParLaContrainteDeLaBase() {
        dao.save(vehicule("11111-A-1", StatutVehicule.EN_SERVICE));

        assertThrows(DonneesException.class,
                () -> dao.save(vehicule("11111-A-1", StatutVehicule.EN_SERVICE)));
    }
}
