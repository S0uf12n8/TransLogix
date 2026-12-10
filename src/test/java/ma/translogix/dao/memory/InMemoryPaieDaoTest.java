package ma.translogix.dao.memory;

import ma.translogix.dao.EmployeDao;
import ma.translogix.dao.PaieDao;
import ma.translogix.dao.PaieDaoContrat;

class InMemoryPaieDaoTest extends PaieDaoContrat {

    @Override
    protected PaieDao daoVide() {
        return new InMemoryPaieDao();
    }

    @Override
    protected EmployeDao employeDaoVide() {
        return new InMemoryEmployeDao();
    }
}
