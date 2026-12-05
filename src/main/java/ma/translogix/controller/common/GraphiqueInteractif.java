package ma.translogix.controller.common;

import java.util.function.Consumer;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.beans.value.WeakChangeListener;
import javafx.css.PseudoClass;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.util.Duration;

/**
 * One behaviour for every chart of the app. Hover: the bar or slice stands out and its exact figure shows at
 * once. Click: the list behind the chart is filtered on it, on the same page (selectionnable) or on the page
 * the chart opens (cliquable); a second click on the chosen bar or slice shows everything again.
 * The pages give the figures (from their services); this class only wires the mouse and the styles
 * (app.css, "GRAPHIQUES INTERACTIFS").
 */
public final class GraphiqueInteractif {

    /** Tooltip line of the bars and slices that filter the list on the same page. */
    public static final String INDICATION_FILTRE = "Clic : filtrer le tableau · nouveau clic : tout afficher";

    /*
     * Pseudo-classes, never style classes: PieChart rewrites the style classes of all its slices each time
     * a slice is added, and BarChart those of a bar right after creating it (getStyleClass().setAll), so an
     * added class is lost. Neither chart touches pseudo-class states.
     */
    private static final PseudoClass INTERACTIF = PseudoClass.getPseudoClass("interactif");
    private static final PseudoClass SELECTIONNEE = PseudoClass.getPseudoClass("selectionnee");
    private static final PseudoClass ATTENUEE = PseudoClass.getPseudoClass("attenuee");
    /** The node keeps its selection listener alive; the selection only holds it weakly (charts are rebuilt). */
    private static final String ECOUTEUR = GraphiqueInteractif.class.getName() + ".ecouteur";
    private static final Duration DELAI_INFOBULLE = Duration.millis(100);

    private GraphiqueInteractif() {
    }

    /** Hover only, for a bar or slice that has no list behind it. */
    public static void survol(ReadOnlyObjectProperty<Node> noeud, String detail) {
        quandAffiche(noeud, n -> preparer(n, detail));
    }

    /** Hover, and a click runs the action, e.g. opens the page behind a dashboard chart, already filtered. */
    public static void cliquable(ReadOnlyObjectProperty<Node> noeud, String detail, String indication,
                                 Runnable action) {
        quandAffiche(noeud, n -> {
            preparer(n, detail + "\n" + indication);
            auClic(n, action);
        });
    }

    /** Hover, and a click filters the list of the page on this bar or slice (see SelectionGraphique). */
    public static <K> void selectionnable(ReadOnlyObjectProperty<Node> noeud, String detail, K cle,
                                          SelectionGraphique<K> selection) {
        quandAffiche(noeud, n -> {
            preparer(n, detail + "\n" + INDICATION_FILTRE);
            auClic(n, () -> selection.basculer(cle));
            ChangeListener<K> ecouteur = (obs, avant, apres) -> dessiner(n, selection.etat(cle));
            n.getProperties().put(ECOUTEUR, ecouteur);
            selection.valeurProperty().addListener(new WeakChangeListener<>(ecouteur));
            dessiner(n, selection.etat(cle));
        });
    }

    /** Chart nodes are created lazily by JavaFX: run the action as soon as the node exists. */
    public static void quandAffiche(ReadOnlyObjectProperty<Node> propriete, Consumer<Node> action) {
        if (propriete.get() != null) {
            action.accept(propriete.get());
            return;
        }
        propriete.addListener(new ChangeListener<>() {
            @Override
            public void changed(ObservableValue<? extends Node> obs, Node ancien, Node noeud) {
                if (noeud != null) {
                    propriete.removeListener(this);
                    action.accept(noeud);
                }
            }
        });
    }

    private static void preparer(Node noeud, String texte) {
        noeud.pseudoClassStateChanged(INTERACTIF, true);
        Tooltip infobulle = new Tooltip(texte);
        infobulle.setShowDelay(DELAI_INFOBULLE);
        Tooltip.install(noeud, infobulle);
    }

    private static void auClic(Node noeud, Runnable action) {
        noeud.setCursor(Cursor.HAND);
        noeud.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                action.run();
            }
        });
    }

    private static void dessiner(Node noeud, SelectionGraphique.Etat etat) {
        noeud.pseudoClassStateChanged(SELECTIONNEE, etat == SelectionGraphique.Etat.SELECTIONNEE);
        noeud.pseudoClassStateChanged(ATTENUEE, etat == SelectionGraphique.Etat.ATTENUEE);
    }
}
