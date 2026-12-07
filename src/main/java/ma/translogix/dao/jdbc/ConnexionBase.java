package ma.translogix.dao.jdbc;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Map;
import java.util.Optional;

/**
 * Where the MySQL database is. Values come from the environment, never from the code or a committed file:
 * DB_URL, DB_USER, DB_PASSWORD (the same names the CI workflow sets). Local Docker (compose.yaml):
 * DB_URL=jdbc:mysql://localhost:3307/translogix_db?useSSL=false&amp;allowPublicKeyRetrieval=true&amp;serverTimezone=UTC
 *
 * One connection per DAO operation, closed right after (try-with-resources). Enough for a desktop app
 * with one user at a time; a pool would be a new dependency.
 *
 * <p>Inside {@link Transactions#dansTransaction} the transaction's connection is attached to the current
 * thread: every {@link #ouvrir()} on that thread then returns it (its {@code close()} does nothing), so all
 * JDBC DAOs called by a service during the transaction take part in it (#80).</p>
 */
public final class ConnexionBase {

    private final String url;
    private final String utilisateur;
    private final String motDePasse;
    /** The open transaction of each thread, if any (set by {@link Transactions#dansTransaction}). */
    private final ThreadLocal<Connection> transactionEnCours = new ThreadLocal<>();

    public ConnexionBase(String url, String utilisateur, String motDePasse) {
        this.url = url;
        this.utilisateur = utilisateur;
        this.motDePasse = motDePasse;
    }

    /** From DB_URL / DB_USER / DB_PASSWORD; empty when DB_URL is not set (the app then stays in memory). */
    public static Optional<ConnexionBase> depuisEnvironnement() {
        return depuis(System.getenv());
    }

    static Optional<ConnexionBase> depuis(Map<String, String> environnement) {
        String url = environnement.get("DB_URL");
        if (url == null || url.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(new ConnexionBase(url.trim(), environnement.getOrDefault("DB_USER", ""),
                environnement.getOrDefault("DB_PASSWORD", "")));
    }

    /**
     * A connection, to close by the caller: a new one, or the current thread's transaction (closing it then
     * does nothing; {@link Transactions} closes it at the end of the transaction).
     * @throws ma.translogix.dao.DonneesException of type CONNEXION when MySQL cannot be reached
     */
    public Connection ouvrir() {
        Connection transaction = transactionEnCours.get();
        if (transaction != null) {
            return sansFermeture(transaction);
        }
        return SqlErreurs.executer(() -> DriverManager.getConnection(url, utilisateur, motDePasse));
    }

    /** The current thread's transaction connection, or null outside a transaction. */
    Connection transactionEnCours() {
        return transactionEnCours.get();
    }

    void attacherTransaction(Connection connexion) {
        transactionEnCours.set(connexion);
    }

    void detacherTransaction() {
        transactionEnCours.remove();
    }

    /** The same connection, except that close() is ignored: a DAO's try-with-resources must not end the transaction. */
    private static Connection sansFermeture(Connection connexion) {
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[] {Connection.class}, (proxy, methode, arguments) -> {
                    if (methode.getName().equals("close") && methode.getParameterCount() == 0) {
                        return null;
                    }
                    try {
                        return methode.invoke(connexion, arguments);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    /** The URL without credentials, for logs. */
    @Override
    public String toString() {
        return "ConnexionBase[" + url.replaceAll("(?i)(password=)[^&]*", "$1***") + "]";
    }
}
