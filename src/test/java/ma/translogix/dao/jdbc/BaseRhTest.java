package ma.translogix.dao.jdbc;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Cleans the RH tables (and payroll, which points to employees) before a JDBC RH or payroll test. BaseDeTest already applies db/schema.sql and empties
 * the admin tables; documents must go before their parent employees because of the foreign key.
 */
final class BaseRhTest {

    private BaseRhTest() {
    }

    static ConnexionBase prete() {
        ConnexionBase base = BaseDeTest.prete();
        try (Connection c = base.ouvrir(); Statement st = c.createStatement()) {
            st.execute("DELETE FROM paies");
            st.execute("DELETE FROM conges");
            st.execute("DELETE FROM documents_conformite");
            st.execute("DELETE FROM employes");
        } catch (SQLException e) {
            throw new IllegalStateException("Préparation des tables RH impossible", e);
        }
        return base;
    }
}
