package ma.translogix.dao.jdbc;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/**
 * The real MySQL database of the integration tests, from DB_URL / DB_USER / DB_PASSWORD.
 * CI sets them (MySQL service of .github/workflows/ci.yml); locally the JDBC tests are skipped unless they are set.
 * The tests delete every row, so DB_URL must name a test database (translogix_test, created next to translogix_db
 * by compose.yaml): any other name fails the tests instead of emptying the app's data.
 */
public final class BaseDeTest {

    private static final String SUFFIXE_BASE_DE_TEST = "_test";

    private static boolean schemaApplique;

    private BaseDeTest() {
    }

    /** The test database; refuses one whose name does not end with "_test". */
    public static ConnexionBase connexion() {
        verifierBaseDeTest(System.getenv("DB_URL"));
        return ConnexionBase.depuisEnvironnement()
                .orElseThrow(() -> new IllegalStateException("DB_URL n'est pas défini"));
    }

    static void verifierBaseDeTest(String url) {
        String nom = url == null ? "" : nomDeBase(url);
        if (!nom.endsWith(SUFFIXE_BASE_DE_TEST)) {
            throw new IllegalStateException("Les tests JDBC vident les tables : DB_URL doit pointer vers une base de "
                    + "test dont le nom finit par " + SUFFIXE_BASE_DE_TEST + " (translogix_test), pas vers « " + nom
                    + " ». Voir CONTRIBUTING.md, section Tests.");
        }
    }

    /** "translogix_test" in jdbc:mysql://localhost:3307/translogix_test?useSSL=false; "" when there is none. */
    static String nomDeBase(String url) {
        String reste = url.replaceFirst("^jdbc:mysql://", "");
        int barre = reste.indexOf('/');
        if (barre < 0) {
            return "";
        }
        String chemin = reste.substring(barre + 1);
        int question = chemin.indexOf('?');
        return question < 0 ? chemin : chemin.substring(0, question);
    }

    /** Applies db/schema.sql once per test run (it is idempotent), then empties the tables, children first. */
    static ConnexionBase prete() {
        ConnexionBase base = connexion();
        try (Connection c = base.ouvrir(); Statement st = c.createStatement()) {
            if (!schemaApplique) {
                for (String instruction : instructions()) {
                    st.execute(instruction);
                }
                schemaApplique = true;
            }
            st.execute("DELETE FROM incidents");
            st.execute("DELETE FROM bons_carburant");
            st.execute("DELETE FROM depenses");
            st.execute("DELETE FROM paiements");
            st.execute("DELETE FROM factures");
            st.execute("DELETE FROM missions");
            st.execute("DELETE FROM vehicules");
            st.execute("DELETE FROM clients");
            st.execute("DELETE FROM audit_evenements");
            st.execute("DELETE FROM utilisateurs");
        } catch (SQLException e) {
            throw new IllegalStateException("Préparation de la base de test impossible", e);
        }
        return base;
    }

    /** Runs one raw statement on the test database, errors translated like in the DAOs. */
    static void executer(String sql) {
        SqlErreurs.executer(() -> {
            try (Connection c = connexion().ouvrir(); Statement st = c.createStatement()) {
                return st.execute(sql);
            }
        });
    }

    /** The statements of db/schema.sql, cut exactly as the app does at startup. */
    static List<String> instructions() {
        return SchemaBase.instructions();
    }
}
