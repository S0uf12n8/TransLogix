package ma.translogix.dao.memory;

import ma.translogix.dao.CongeDao;
import ma.translogix.dao.CongeDaoContrat;
import ma.translogix.dao.EmployeDao;

/** Runs the shared CongeDao contract against the in-memory implementation. */
class InMemoryCongeDaoTest extends CongeDaoContrat {

    @Override
    protected CongeDao daoVide() {
        return new InMemoryCongeDao();
    }

    @Override
    protected EmployeDao employeDaoVide() {
        return new InMemoryEmployeDao();
    }
}
