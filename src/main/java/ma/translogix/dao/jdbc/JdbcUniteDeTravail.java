package ma.translogix.dao.jdbc;

import java.util.function.Supplier;
import ma.translogix.dao.UniteDeTravail;

/** {@link UniteDeTravail} on MySQL: one transaction shared by every JDBC DAO called inside (see {@link Transactions}). */
public class JdbcUniteDeTravail implements UniteDeTravail {

    private final ConnexionBase base;

    public JdbcUniteDeTravail(ConnexionBase base) {
        this.base = base;
    }

    @Override
    public <T> T executer(Supplier<T> travail) {
        return Transactions.dansTransaction(base, connexion -> travail.get());
    }
}
