package ma.translogix.controller.common;

import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.shape.SVGPath;
import javafx.util.Duration;

/**
 * Icon buttons of the "Actions" column (mockup: eye, pencil, cycle, trash). One colour per kind of action;
 * the tooltip says what the button does, since there is no text.
 */
public final class IconesAction {

    /** Material Design icons, 24 x 24 view box. */
    public enum Icone {
        VOIR("M12 4.5C7 4.5 2.73 7.61 1 12c1.73 4.39 6 7.5 11 7.5s9.27-3.11 11-7.5c-1.73-4.39-6-7.5-11-7.5z"
                + "M12 17c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5zm0-8c-1.66 0-3 1.34-3 3s1.34 3 3 3 "
                + "3-1.34 3-3-1.34-3-3-3z", "action-voir"),
        MODIFIER("M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34"
                + "c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z", "action-modifier"),
        MOT_DE_PASSE("M12.65 10C11.83 7.67 9.61 6 7 6c-3.31 0-6 2.69-6 6s2.69 6 6 6c2.61 0 4.83-1.67 5.65-4H17"
                + "v4h4v-4h2v-4H12.65zM7 14c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2z", "action-cle"),
        STATUT("M12 6v3l4-4-4-4v3c-4.42 0-8 3.58-8 8 0 1.57.46 3.03 1.24 4.26L6.7 14.8c-.45-.83-.7-1.79-.7-2.8 "
                + "0-3.31 2.69-6 6-6zm6.76 1.74L17.3 9.2c.44.84.7 1.79.7 2.8 0 3.31-2.69 6-6 6v-3l-4 4 4 4v-3"
                + "c4.42 0 8-3.58 8-8 0-1.57-.46-3.03-1.24-4.26z", "action-statut"),
        IMPRIMER("M19 8H5c-1.66 0-3 1.34-3 3v6h4v4h12v-4h4v-6c0-1.66-1.34-3-3-3zm-3 11H8v-5h8v5zm3-7"
                + "c-.55 0-1-.45-1-1s.45-1 1-1 1 .45 1 1-.45 1-1 1zm-1-9H6v4h12V3z", "action-imprimer"),
        REGLER("M19 14V6c0-1.1-.9-2-2-2H3c-1.1 0-2 .9-2 2v8c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2zm-9-1c-1.66 0-3-1.34-3-3"
                + "s1.34-3 3-3 3 1.34 3 3-1.34 3-3 3zm13-6v11c0 1.1-.9 2-2 2H4v-2h17V7h2z", "action-regler"),
        ANNULER("M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zM4 12c0-4.42 3.58-8 8-8 1.85 0 "
                + "3.55.63 4.9 1.69L5.69 16.9C4.63 15.55 4 13.85 4 12zm8 8c-1.85 0-3.55-.63-4.9-1.69L18.31 7.1"
                + "C19.37 8.45 20 10.15 20 12c0 4.42-3.58 8-8 8z", "action-supprimer"),
        SUPPRIMER("M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z",
                "action-supprimer");

        private final String chemin;
        private final String classe;

        Icone(String chemin, String classe) {
            this.chemin = chemin;
            this.classe = classe;
        }
    }

    private IconesAction() {
    }

    /** A flat icon button; the tooltip is also the button's accessible text. */
    public static Button bouton(Icone icone, String infobulle, Runnable action) {
        SVGPath dessin = new SVGPath();
        dessin.setContent(icone.chemin);
        dessin.getStyleClass().add("action-svg");
        Button bouton = new Button();
        bouton.setGraphic(dessin);
        bouton.getStyleClass().addAll("action-icon", icone.classe);
        bouton.setAccessibleText(infobulle);
        Tooltip aide = new Tooltip(infobulle);
        aide.setShowDelay(Duration.millis(250));
        bouton.setTooltip(aide);
        bouton.setOnAction(e -> action.run());
        return bouton;
    }

    /** Changes the tooltip (and accessible text) of a button whose meaning depends on the row. */
    public static void infobulle(Button bouton, String texte) {
        bouton.getTooltip().setText(texte);
        bouton.setAccessibleText(texte);
    }
}
