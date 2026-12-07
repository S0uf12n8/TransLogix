package ma.translogix.controller.chauffeur;

import java.util.List;

import javafx.fxml.FXML;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import ma.translogix.controller.chauffeur.Rows.IncidentRow;

/** Section 5 : Incidents &amp; Support. Les signalements viennent d'IncidentService (ceux du chauffeur). */
public class IncidentsController {
    @FXML private TableView<IncidentRow> table;
    @FXML private TableColumn<IncidentRow, ?> colRef, colMission, colType, colSeverity, colLocation, colDetails, colStatus;

    private final EspaceChauffeurUi ctx = EspaceChauffeurUi.get();

    @FXML
    private void initialize() {
        ctx.register(this);
        TableUtil.text(colRef, r -> r.ref, "cell-bold800");
        TableUtil.text(colMission, r -> r.mission);
        TableUtil.text(colType, r -> r.type);
        TableUtil.node(colSeverity, r -> Ui.pill(r.severity, r.severityCls));
        TableUtil.text(colLocation, r -> r.location);
        TableUtil.text(colDetails, r -> r.details);
        TableUtil.node(colStatus, r -> Ui.pill(r.status, r.statusCls));
        table.setItems(ctx.incidentRows);
        TableUtil.fit(table, ctx.incidentRows, 82);   // ligne vide « Aucun signalement… » : py-8 = 82 px
        TableMenu.installer(table, r -> List.<MenuItem>of(
                TableMenu.copier("Copier le numéro de signalement", r.ref),
                TableMenu.copier("Copier la localisation", r.location)), null);
    }

    public void refresh() { table.refresh(); }

    @FXML private void reportProblem() { ctx.openIncidentModal(); }
}
