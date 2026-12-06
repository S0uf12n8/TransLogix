package ma.translogix.dao.memory;

import ma.translogix.dao.MissionDao;
import ma.translogix.dao.MissionDaoContrat;

class InMemoryMissionDaoTest extends MissionDaoContrat {

    @Override
    protected MissionDao daoVide() {
        return new InMemoryMissionDao();
    }
}
