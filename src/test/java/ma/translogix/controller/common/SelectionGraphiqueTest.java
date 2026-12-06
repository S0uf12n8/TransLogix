package ma.translogix.controller.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import ma.translogix.controller.common.SelectionGraphique.Etat;
import org.junit.jupiter.api.Test;

/** A click on a bar or slice filters the list; a second click on the same one shows everything again. */
class SelectionGraphiqueTest {

    private final SelectionGraphique<String> selection = new SelectionGraphique<>();

    @Test
    void unClicFiltreSurLaCategorie() {
        selection.basculer("En cours");

        assertEquals("En cours", selection.getValeur());
    }

    @Test
    void unSecondClicSurLaMemeCategorieRetireLeFiltre() {
        selection.basculer("En cours");
        selection.basculer("En cours");

        assertNull(selection.getValeur());
    }

    @Test
    void unClicSurUneAutreCategorieRemplaceLeFiltre() {
        selection.basculer("En cours");
        selection.basculer("Livrée");

        assertEquals("Livrée", selection.getValeur());
    }

    @Test
    void sansFiltreToutesLesCategoriesSontNormales() {
        assertEquals(Etat.NORMALE, selection.etat("En cours"));
        assertEquals(Etat.NORMALE, selection.etat("Livrée"));
    }

    @Test
    void laCategorieFiltreeRessortEtLesAutresSontAttenuees() {
        selection.basculer("En cours");

        assertEquals(Etat.SELECTIONNEE, selection.etat("En cours"));
        assertEquals(Etat.ATTENUEE, selection.etat("Livrée"));
    }
}
