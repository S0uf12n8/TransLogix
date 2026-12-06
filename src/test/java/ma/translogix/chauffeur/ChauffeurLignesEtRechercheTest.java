package ma.translogix.chauffeur;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ma.translogix.controller.chauffeur.Rows.HistoryRow;
import ma.translogix.controller.chauffeur.Rows.MissionRow;
import ma.translogix.controller.chauffeur.Ui;
import ma.translogix.util.Recherche;
import org.junit.jupiter.api.Test;

/** Unit tests des helpers Chauffeur utilisés par les filtres et la preuve de livraison. */
class ChauffeurLignesEtRechercheTest {

    @Test
    void laRechercheDeMissionIgnoreAccentsEtCasse() {
        MissionRow ligne = new MissionRow("TRJ-2048", "Casablanca", "Fès", "LogiMaroc", "Palettes",
                "05/12/2026 · 08:00 → 10:00", "En attente", "gray", "Planifié", "amber",
                "Démarrer", true, "Mission démarrée : TRJ-2048");

        assertTrue(Recherche.correspond("fes", ligne.searchText()));
        assertTrue(Recherche.correspond("LOGIMAROC", ligne.searchText()));
        assertTrue(Recherche.correspond("planifie", ligne.searchText())); // « Planifié » trouvé sans accent
        assertFalse(Recherche.correspond("rabat", ligne.searchText()));
        assertTrue(Recherche.correspond("   ", ligne.searchText()));      // requête vide = aucun filtre
    }

    @Test
    void laLigneDHistoriquePorteTousLesCriteresDuFiltre() {
        HistoryRow ligne = new HistoryRow("TRJ-2047", "Agadir", "Casablanca", "Atlas Prime",
                "01/12/2026", "Signée", "green", "Terminé", "green", true);

        assertTrue(Recherche.correspond("termine", ligne.searchText()));
        assertTrue(Recherche.correspond("01/12/2026", ligne.searchText()));
        assertTrue(ligne.searchText().contains("Signée"));
        assertTrue(ligne.searchText().contains("Détails"));
        assertFalse(Recherche.correspond("en cours", ligne.searchText()));
    }

    @Test
    void leHelperIsoleLaReferenceAfficheeDansLeCombo() {
        assertEquals("TRJ-2048", Ui.firstToken("TRJ-2048 · Casablanca → Fès"));
        assertEquals("", Ui.firstToken(null));
        assertEquals("TRJ-2048", Ui.firstToken("TRJ-2048"));
    }
}
