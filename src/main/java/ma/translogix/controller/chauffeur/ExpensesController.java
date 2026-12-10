package ma.translogix.controller.chauffeur;

import java.util.List;
import java.util.Locale;

import javafx.collections.ListChangeListener;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import ma.translogix.controller.chauffeur.Rows.ExpenseRow;
import ma.translogix.service.DeclarationsChauffeurService.SyntheseRecus;
import ma.translogix.util.Formats;

/** Section 3 : Reçus &amp; Carburant. Les reçus viennent de DepenseService, avec la décision du comptable. */
public class ExpensesController {
    @FXML private TableView<ExpenseRow> table;
    @FXML private TableColumn<ExpenseRow, ?> colRef, colMission, colType, colStation, colAmount, colStatus;
    @FXML private TextField searchField;
    @FXML private Label driverPendingAmount, validatedAmount, fuelConsumption, emptyState;

    private final EspaceChauffeurUi ctx = EspaceChauffeurUi.get();
    private final FilteredList<ExpenseRow> filtered = new FilteredList<>(ctx.expenseRows, r -> true);

    @FXML
    private void initialize() {
        ctx.register(this);
        TableUtil.text(colRef, r -> r.ref, "cell-bold800");
        TableUtil.text(colMission, r -> r.mission);
        TableUtil.text(colType, r -> r.type);
        TableUtil.text(colStation, r -> r.station);
        TableUtil.text(colAmount, r -> r.amount, "cell-bold900");
        TableUtil.node(colStatus, r -> Ui.pill(r.statusLabel, r.statusCls));
        table.setItems(filtered);
        TableUtil.fit(table, filtered, 64); // room for the "no receipt" line
        searchField.textProperty().addListener((o, a, q) -> {
            String query = q.trim().toLowerCase(Locale.FRENCH);
            filtered.setPredicate(r -> r.searchText().toLowerCase(Locale.FRENCH).contains(query));
        });
        // Les montants suivent la liste relue après chaque reçu transmis.
        ctx.expenseRows.addListener((ListChangeListener<ExpenseRow>) c -> refresh());
        Ui.echap(searchField);
        TableMenu.installer(table, r -> List.<MenuItem>of(
                TableMenu.copier("Copier le numéro de reçu", r.ref),
                TableMenu.copier("Copier le montant", r.amount)), null);
        refresh();
    }

    /** Montants calculés par le service sur les reçus enregistrés (aucun chiffre saisi dans la page). */
    public void refresh() {
        SyntheseRecus synthese = ctx.syntheseRecus();
        driverPendingAmount.setText(Formats.mad(synthese.enAttente()));
        validatedAmount.setText(Formats.mad(synthese.valideCeMois()));
        fuelConsumption.setText("—"); // aucune mesure de consommation dans le service
        emptyState.setText(ctx.expenseRows.isEmpty() ? "Aucun reçu transmis pour l'instant."
                : "Aucun reçu ne correspond à votre recherche.");
        table.refresh();
    }

    @FXML private void newReceipt() { ctx.openExpenseModal(); }
}
