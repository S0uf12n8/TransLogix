package ma.translogix.dao.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import ma.translogix.dao.DonneesException;
import org.junit.jupiter.api.Test;

/** Runs everywhere, no database needed. */
class ConnexionBaseTest {

    @Test
    void sansDbUrlPasDeBase() {
        assertTrue(ConnexionBase.depuis(Map.of()).isEmpty());
        assertTrue(ConnexionBase.depuis(Map.of("DB_URL", "  ")).isEmpty());
        assertTrue(ConnexionBase.depuis(Map.of("DB_URL", "jdbc:mysql://h/b", "DB_USER", "u")).isPresent());
    }

    @Test
    void serveurInjoignableDonneUneErreurDeConnexionLisible() {
        // Nothing listens on port 1: the driver fails at once, as when MySQL is stopped.
        ConnexionBase base = new ConnexionBase("jdbc:mysql://127.0.0.1:1/translogix_db?connectTimeout=2000",
                "translogix_user", "secret");

        DonneesException ex = assertThrows(DonneesException.class, base::ouvrir);

        assertEquals(DonneesException.Type.CONNEXION, ex.getType());
        assertFalse(ex.getMessage().contains("jdbc"), ex.getMessage());
        assertFalse(ex.getMessage().contains("secret"), ex.getMessage());
    }

    @Test
    void toStringMasqueLeMotDePasseDeLUrl() {
        String texte = new ConnexionBase("jdbc:mysql://h/b?user=u&password=secret&useSSL=false", "u", "p").toString();

        assertFalse(texte.contains("secret"), texte);
        assertTrue(texte.contains("password=***"), texte);
    }

    /** Every table of the app, parents before children (the order the foreign keys need). */
    @Test
    void schemaDecoupeEnQuatorzeTablesSansCommentaire() {
        List<String> tables = List.of("utilisateurs", "audit_evenements", "employes", "documents_conformite",
                "conges", "clients", "vehicules", "missions", "factures", "paiements", "depenses",
                "bons_carburant", "incidents", "paies");
        List<String> instructions = BaseDeTest.instructions();

        for (int i = 0; i < tables.size(); i++) {
            assertTrue(instructions.get(i).startsWith("CREATE TABLE IF NOT EXISTS " + tables.get(i) + " ("),
                    instructions.get(i).lines().findFirst().orElse(""));
        }
        // After the tables, only upgrades of older databases (ALTER TABLE), never a new table.
        for (String suite : instructions.subList(tables.size(), instructions.size())) {
            assertTrue(suite.startsWith("ALTER TABLE "), suite.lines().findFirst().orElse(""));
        }
        assertTrue(instructions.stream().noneMatch(s -> s.contains("--")));
    }

    @Test
    void lesTestsJdbcRefusentUneBaseQuiNEstPasUneBaseDeTest() {
        assertEquals("translogix_test", BaseDeTest.nomDeBase(
                "jdbc:mysql://localhost:3307/translogix_test?useSSL=false&serverTimezone=UTC"));
        assertEquals("translogix_db", BaseDeTest.nomDeBase("jdbc:mysql://localhost:3307/translogix_db"));

        BaseDeTest.verifierBaseDeTest("jdbc:mysql://localhost:3307/translogix_test");
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> BaseDeTest.verifierBaseDeTest("jdbc:mysql://localhost:3307/translogix_db?useSSL=false"));
        assertTrue(e.getMessage().contains("translogix_db"), e.getMessage());
        assertThrows(IllegalStateException.class, () -> BaseDeTest.verifierBaseDeTest("jdbc:mysql://localhost:3307"));
    }
}
