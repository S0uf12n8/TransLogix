package ma.translogix.controller.common;

import javafx.beans.binding.Bindings;
import javafx.collections.ObservableList;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;

/**
 * Text of an empty table. "Nothing recorded yet" and "no row matches the filters" are different situations:
 * telling a user with no data at all that their search found nothing sends them looking for a filter.
 */
public final class TableVide {

    private TableVide() {
    }

    /** For a table showing a filtered view of {@code toutes}: the text follows the size of the full list. */
    public static void installer(TableView<?> table, ObservableList<?> toutes, String aucuneDonnee,
                                 String aucunResultat) {
        Label message = message();
        message.textProperty().bind(Bindings.when(Bindings.isEmpty(toutes))
                .then(aucuneDonnee).otherwise(aucunResultat));
        table.setPlaceholder(message);
    }

    /** For a table whose rows the service filters: the caller says whether there is any row at all. */
    public static void afficher(TableView<?> table, boolean aucuneDonnee, String siAucuneDonnee,
                                String siAucunResultat) {
        Label message = message();
        message.setText(aucuneDonnee ? siAucuneDonnee : siAucunResultat);
        table.setPlaceholder(message);
    }

    private static Label message() {
        Label message = new Label();
        message.getStyleClass().add("empty-placeholder");
        message.setWrapText(true);
        return message;
    }
}
