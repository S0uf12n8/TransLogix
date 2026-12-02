package ma.translogix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Architecture rules of CONTRIBUTING.md, checked on the source files so that CI fails when one is broken:
 * controller → service → dao, services and DAOs built only in AppContext, one connection owner, one JavaFX
 * application. Comments are ignored, so a rule can be explained in a Javadoc without breaking the build.
 */
class ArchitectureTest {

    private static final Path SOURCES = Path.of("src", "main", "java", "ma", "translogix");

    /**
     * Known violations, by path relative to {@link #SOURCES}. Each entry names the issue that removes it;
     * {@link #chaqueExceptionExisteEncore()} fails once the file is gone, so the entry must be deleted too.
     */
    private static final Set<String> EXCEPTIONS_CONTROLEURS = Set.of(
            "controller/dispatcher/DispatcherServices.java"); // supprimé par #79

    private static final Pattern CONSTRUIT_DAO_OU_SERVICE = Pattern.compile("\\bnew\\s+\\w+(Dao|Service)\\s*\\(");
    private static final Pattern IMPORTE_DAO_CONCRET = Pattern.compile("\\bimport\\s+ma\\.translogix\\.dao\\.(jdbc|memory)\\.");
    private static final Pattern UTILISE_JAVA_SQL = Pattern.compile("\\bjava\\.sql\\.");
    private static final Pattern IMPORTE_JAVAFX = Pattern.compile("\\bimport\\s+javafx\\.");
    private static final Pattern OUVRE_CONNEXION = Pattern.compile("\\bDriverManager\\s*\\.\\s*getConnection\\s*\\(");
    private static final Pattern APPLICATION_JAVAFX =
            Pattern.compile("\\bextends\\s+(javafx\\.application\\.)?Application\\b");

    @Test
    void lesControleursNeConstruisentNiDaoNiService() {
        Map<String, String> violations = violations(f -> f.startsWith("controller/")
                && !EXCEPTIONS_CONTROLEURS.contains(f), CONSTRUIT_DAO_OU_SERVICE, IMPORTE_DAO_CONCRET);
        assertTrue(violations.isEmpty(), () -> "Un contrôleur construit un DAO ou un service (à faire dans "
                + "AppContext) : " + violations);
    }

    @Test
    void lesServicesNeDependentNiDeJavaFxNiDeSql() {
        Map<String, String> violations = violations(f -> f.startsWith("service/"), IMPORTE_JAVAFX, UTILISE_JAVA_SQL);
        assertTrue(violations.isEmpty(), () -> "Un service importe JavaFX ou java.sql : " + violations);
    }

    @Test
    void seulsLesDaoJdbcUtilisentJavaSql() {
        Map<String, String> violations = violations(f -> !f.startsWith("dao/jdbc/"), UTILISE_JAVA_SQL);
        assertTrue(violations.isEmpty(), () -> "java.sql utilisé hors de dao/jdbc : " + violations);
    }

    @Test
    void seuleConnexionBaseOuvreUneConnexion() {
        Map<String, String> violations = violations(f -> !f.equals("dao/jdbc/ConnexionBase.java"), OUVRE_CONNEXION);
        assertTrue(violations.isEmpty(), () -> "Connexion MySQL ouverte hors de ConnexionBase : " + violations);
    }

    @Test
    void seulsMainEtPreviewSontDesApplicationsJavaFx() {
        Map<String, String> violations = violations(f -> !f.equals("Main.java") && !f.equals("Preview.java"),
                APPLICATION_JAVAFX);
        assertTrue(violations.isEmpty(), () -> "Une seconde application JavaFX existe : " + violations);
    }

    @Test
    void chaqueExceptionExisteEncore() {
        for (String exception : EXCEPTIONS_CONTROLEURS) {
            assertTrue(Files.exists(SOURCES.resolve(exception)),
                    () -> exception + " n'existe plus : retirez-le de EXCEPTIONS_CONTROLEURS.");
        }
    }

    @Test
    void uneViolationEstDetecteeEtUnCommentaireEstIgnore() {
        String source = """
                package ma.translogix.controller.comptable;
                // new JdbcClientDao(connexion) dans un commentaire : ignoré
                /** Pas de java.sql ici non plus. */
                class FauxController {
                    private final ClientDao dao = new JdbcClientDao(null);
                }
                """;
        assertEquals(List.of("new JdbcClientDao("), trouver(sansCommentaires(source), CONSTRUIT_DAO_OU_SERVICE));
        assertEquals(List.of(), trouver(sansCommentaires(source), UTILISE_JAVA_SQL));
    }

    /** Matches of the patterns in every file accepted by the filter, keyed by path relative to SOURCES. */
    private static Map<String, String> violations(Predicate<String> concerne, Pattern... interdits) {
        Map<String, String> resultat = new TreeMap<>();
        try (Stream<Path> fichiers = Files.walk(SOURCES)) {
            fichiers.filter(p -> p.toString().endsWith(".java")).forEach(p -> {
                String relatif = SOURCES.relativize(p).toString().replace('\\', '/');
                if (!concerne.test(relatif)) {
                    return;
                }
                String code = sansCommentaires(lire(p));
                List<String> trouves = Stream.of(interdits).flatMap(i -> trouver(code, i).stream()).toList();
                if (!trouves.isEmpty()) {
                    resultat.put(relatif, String.join(", ", trouves));
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        assertTrue(Files.isDirectory(SOURCES), "Sources introuvables : " + SOURCES.toAbsolutePath());
        return resultat;
    }

    private static List<String> trouver(String code, Pattern interdit) {
        return interdit.matcher(code).results().map(r -> r.group().trim()).toList();
    }

    /** Removes block and line comments (good enough for these rules: a "//" inside a string only hides code). */
    private static String sansCommentaires(String source) {
        return source.replaceAll("(?s)/\\*.*?\\*/", " ").replaceAll("//[^\\n]*", " ");
    }

    private static String lire(Path fichier) {
        try {
            return Files.readString(fichier, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
