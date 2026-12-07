package ma.translogix.dao;

import java.util.function.Supplier;

/**
 * Runs several DAO calls as one unit: everything is saved, or nothing is (#80, scenario case 17).
 * A service uses it when a check and a write must not be separated by another user's write, for example
 * "is this truck free?" then "save the mission". The service never sees a connection or any SQL.
 *
 * <ul>
 *   <li>MySQL ({@code dao.jdbc.JdbcUniteDeTravail}): one database transaction; every JDBC DAO called inside
 *       uses its connection; commit at the end, rollback if anything throws.</li>
 *   <li>Memory ({@link #verrouLocal()}): one lock for the whole application, so two threads never run
 *       a unit at the same time. Memory data has no rollback: services check before they write.</li>
 * </ul>
 */
public interface UniteDeTravail {

    /** Runs {@code travail} as one unit and returns its result; any exception cancels the unit and is rethrown. */
    <T> T executer(Supplier<T> travail);

    /** The in-memory version: a single application-wide lock (re-entrant, so units can be nested). */
    static UniteDeTravail verrouLocal() {
        return new VerrouLocal();
    }
}
