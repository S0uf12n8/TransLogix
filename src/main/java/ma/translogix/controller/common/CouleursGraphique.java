package ma.translogix.controller.common;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.chart.PieChart;
import javafx.scene.control.Label;
import ma.translogix.model.StatutMission;

/**
 * Colours a chart by meaning, never by position: a status has the colour of its badge in the tables
 * (green = done or valid, amber = in progress or to renew, red = late or expired, blue = planned or waiting,
 * purple = invoiced, grey = cancelled). JavaFX colours slices and bars by position (default-color0, 1…), and a
 * pie that is cleared and refilled even moves on to the next free colours, so the same status changed colour
 * from one chart, or one refresh, to the next.
 *
 * <p>Pseudo-classes only, as in GraphiqueInteractif: the charts rewrite the style classes of their bars and
 * slices. The colours themselves live in app.css ("COULEURS PAR SENS").</p>
 */
public final class CouleursGraphique {

    /** One colour of the status palette, with the badge class that shows the same colour in tables. */
    public enum Ton {
        VERT("badge-green"), AMBRE("badge-amber"), ROUGE("badge-red"), BLEU("badge-blue"),
        VIOLET("badge-purple"), GRIS("badge-gray");

        private final String badge;
        private final PseudoClass pseudoClasse;

        Ton(String badge) {
            this.badge = badge;
            this.pseudoClasse = PseudoClass.getPseudoClass("ton-" + name().toLowerCase(Locale.ROOT));
        }

        /** Style class of the table badge of this colour. */
        public String badge() {
            return badge;
        }

        /** The colour whose table badge is {@code classeBadge} (GRIS for an unknown class). */
        public static Ton deBadge(String classeBadge) {
            for (Ton ton : values()) {
                if (ton.badge.equals(classeBadge)) {
                    return ton;
                }
            }
            return GRIS;
        }
    }

    private CouleursGraphique() {
    }

    /** The one colour of a mission status, for badges and charts of every role. */
    public static Ton mission(StatutMission statut) {
        return switch (statut) {
            case PLANIFIEE -> Ton.BLEU;
            case EN_COURS -> Ton.AMBRE;
            case LIVREE -> Ton.VERT;
            case FACTUREE -> Ton.VIOLET;
            case ANNULEE -> Ton.GRIS;
        };
    }

    /** The colour of the mission status with this label ("En cours"); GRIS for an unknown label. */
    public static Ton mission(String libelle) {
        for (StatutMission statut : StatutMission.values()) {
            if (statut.getLibelle().equals(libelle)) {
                return mission(statut);
            }
        }
        return Ton.GRIS;
    }

    /** Colours one bar or slice as soon as JavaFX creates it. */
    public static void colorer(ReadOnlyObjectProperty<Node> noeud, Ton ton) {
        GraphiqueInteractif.quandAffiche(noeud, n -> marquer(n, ton));
    }

    /**
     * Gives each legend square of a pie the colour of its slice. Call it once all the slices are added and
     * coloured: the pie draws new legend squares, with the position colours, whenever its data change.
     */
    public static void legende(PieChart graphique) {
        Map<String, Ton> tons = new HashMap<>();
        for (PieChart.Data tranche : graphique.getData()) {
            Ton ton = tranche.getNode() == null ? null : tonDe(tranche.getNode());
            if (ton != null) {
                tons.put(tranche.getName(), ton);
            }
        }
        for (Node noeud : graphique.lookupAll(".chart-legend-item")) {
            if (noeud instanceof Label item && item.getGraphic() != null && tons.containsKey(item.getText())) {
                marquer(item.getGraphic(), tons.get(item.getText()));
            }
        }
    }

    private static Ton tonDe(Node noeud) {
        for (Ton ton : Ton.values()) {
            if (noeud.getPseudoClassStates().contains(ton.pseudoClasse)) {
                return ton;
            }
        }
        return null;
    }

    private static void marquer(Node noeud, Ton ton) {
        for (Ton t : Ton.values()) {
            noeud.pseudoClassStateChanged(t.pseudoClasse, t == ton);
        }
    }
}
