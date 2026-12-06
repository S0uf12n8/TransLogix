package ma.translogix.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class NavigatorTest {

    /** Records what the Navigator asked the shell to do; pendantChargement plays the page's initialize(). */
    private static final class FauxHote implements Navigator.Hote {
        final List<String> affichees = new ArrayList<>();
        final List<String> nonLivrees = new ArrayList<>();
        Consumer<String> pendantChargement = fxml -> { };

        @Override public void afficher(String fxml) {
            affichees.add(fxml);
            pendantChargement.accept(fxml);
        }
        @Override public void signalerNonLivre(String fxml) { nonLivrees.add(fxml); }
    }

    private FauxHote hote;

    @BeforeEach
    void setUp() {
        hote = new FauxHote();
        Navigator.enregistrer(hote);
    }

    @AfterEach
    void tearDown() {
        Navigator.liberer(hote);
    }

    @Test
    void pageExistanteEstAffichee() {
        assertTrue(Navigator.ouvrir("admin/dashboard.fxml"));

        assertEquals(List.of("admin/dashboard.fxml"), hote.affichees);
        assertTrue(hote.nonLivrees.isEmpty());
    }

    @Test
    void pageAbsenteEstSignaleeNonLivree() {
        assertFalse(Navigator.ouvrir("module-inexistant/page.fxml"));

        assertEquals(List.of("module-inexistant/page.fxml"), hote.nonLivrees);
        assertTrue(hote.affichees.isEmpty());
    }

    @Test
    void cheminInvalideEstRefuse() {
        assertThrows(IllegalArgumentException.class, () -> Navigator.ouvrir(null));
        assertThrows(IllegalArgumentException.class, () -> Navigator.ouvrir(" "));
        assertThrows(IllegalArgumentException.class, () -> Navigator.ouvrir("../css/app.css"));
        assertThrows(IllegalArgumentException.class, () -> Navigator.ouvrir("/admin/dashboard.fxml"));
    }

    @Test
    void sansHoteEnregistreOuvrirEchoue() {
        Navigator.liberer(hote);

        assertThrows(IllegalStateException.class, () -> Navigator.ouvrir("admin/dashboard.fxml"));
    }

    @Test
    void libererUnAncienHoteNeRetirePasLeNouveau() {
        FauxHote nouveau = new FauxHote();
        Navigator.enregistrer(nouveau);
        try {
            Navigator.liberer(hote); // old shell, e.g. after a re-login

            Navigator.ouvrir("admin/dashboard.fxml");
            assertEquals(1, nouveau.affichees.size());
            assertTrue(hote.affichees.isEmpty());
        } finally {
            Navigator.liberer(nouveau);
        }
    }

    // ------------------------------------------------------------- filter handed to the opened page

    /** What the pages read through Navigator.filtre(…, String.class) while they load. */
    private List<Optional<String>> lirePendantChargement() {
        List<Optional<String>> lus = new ArrayList<>();
        hote.pendantChargement = fxml -> lus.add(Navigator.filtre(fxml, String.class));
        return lus;
    }

    @Test
    void laPageOuverteRecoitLeFiltreDemande() {
        List<Optional<String>> lus = lirePendantChargement();

        assertTrue(Navigator.ouvrir("dispatcher/missions.fxml", "En cours"));

        assertEquals(List.of(Optional.of("En cours")), lus);
    }

    @Test
    void laMemePageOuverteEnsuiteDepuisLeMenuNEstPasFiltree() {
        Navigator.ouvrir("dispatcher/missions.fxml", "En cours");
        List<Optional<String>> lus = lirePendantChargement();

        Navigator.ouvrir("dispatcher/missions.fxml");

        assertEquals(List.of(Optional.empty()), lus);
    }

    @Test
    void uneAutrePageNeRecoitPasLeFiltre() {
        List<Optional<String>> lus = new ArrayList<>();
        hote.pendantChargement = fxml -> lus.add(Navigator.filtre("comptable/factures.fxml", String.class));

        Navigator.ouvrir("dispatcher/missions.fxml", "En cours");

        assertEquals(List.of(Optional.empty()), lus);
    }

    @Test
    void unFiltreDUnAutreTypeEstIgnore() {
        List<Optional<YearMonth>> lus = new ArrayList<>();
        hote.pendantChargement = fxml -> lus.add(Navigator.filtre(fxml, YearMonth.class));

        Navigator.ouvrir("comptable/factures.fxml", "En retard");

        assertEquals(List.of(Optional.empty()), lus);
    }

    @Test
    void unePageQuiEchoueAuChargementNeGardePasSonFiltre() {
        hote.pendantChargement = fxml -> {
            throw new IllegalStateException("FXML invalide");
        };

        assertThrows(IllegalStateException.class, () -> Navigator.ouvrir("dispatcher/missions.fxml", "En cours"));

        assertEquals(Optional.empty(), Navigator.filtre("dispatcher/missions.fxml", String.class));
    }

    @Test
    void unePageNonLivreeNeGardePasSonFiltre() {
        assertFalse(Navigator.ouvrir("module-inexistant/page.fxml", "En cours"));

        assertEquals(Optional.empty(), Navigator.filtre("module-inexistant/page.fxml", String.class));
    }
}
