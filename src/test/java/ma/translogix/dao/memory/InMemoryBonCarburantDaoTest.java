package ma.translogix.dao.memory;

import ma.translogix.dao.BonCarburantDao;
import ma.translogix.dao.BonCarburantDaoContrat;

class InMemoryBonCarburantDaoTest extends BonCarburantDaoContrat {

    @Override
    protected BonCarburantDao daoVide() {
        return new InMemoryBonCarburantDao();
    }
}
