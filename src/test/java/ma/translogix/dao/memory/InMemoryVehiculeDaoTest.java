package ma.translogix.dao.memory;

import ma.translogix.dao.VehiculeDao;
import ma.translogix.dao.VehiculeDaoContrat;

class InMemoryVehiculeDaoTest extends VehiculeDaoContrat {

    @Override
    protected VehiculeDao daoVide() {
        return new InMemoryVehiculeDao();
    }
}
