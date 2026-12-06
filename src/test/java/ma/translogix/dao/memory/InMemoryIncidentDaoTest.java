package ma.translogix.dao.memory;

import ma.translogix.dao.IncidentDao;
import ma.translogix.dao.IncidentDaoContrat;

class InMemoryIncidentDaoTest extends IncidentDaoContrat {

    @Override
    protected IncidentDao daoVide() {
        return new InMemoryIncidentDao();
    }
}
