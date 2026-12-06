package ma.translogix.controller.chauffeur;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import ma.translogix.controller.chauffeur.Rows.HistoryRow;
import ma.translogix.controller.common.ExportRapport;
import ma.translogix.controller.common.ImpressionRapport;
import ma.translogix.model.Mission;
import ma.translogix.model.StatutMission;
import ma.translogix.service.EspaceChauffeurService;
import ma.translogix.service.Rapport;
import ma.translogix.util.Navigator;

/** Section 12 : Historique des missions (recherche + filtre de statut / dates + export CSV). */
public class HistoryController {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.FRENCH);
    private static final String TOUS_LES_STATUTS = "Tous les statuts";

    @FXML private TableView<HistoryRow> table;
    @FXML private TableColumn<HistoryRow, ?> colRef, colRoute, colClient, colDate, colProof, colStatus, colAction;
    @FXML private ComboBox<String> histStatus;
    @FXML private DatePicker histDu;
    @FXML private DatePicker histAu;
    @FXML private TextField histSearch;
    @FXML private Label historyDone, historyLate, historyCancelled;

    private final ObservableList<HistoryRow> lignes = FXCollections.observableArrayList();

    @FXML
    private void initialize() {
        List<String> statuts = new ArrayList<>();
        statuts.add(TOUS_LES_STATUTS);
        for (StatutMission statut : EspaceChauffeurService.STATUTS_HISTORIQUE) { // Livrée, Facturée, Annulée
            statuts.add(statut.getLibelle());
        }
        histStatus.setItems(FXCollections.observableArrayList(statuts));
        histStatus.getSelectionModel().selectFirst();
        // Le graphique du tableau de bord ouvre l'historique filtré sur le statut cliqué (« Livrée », « Facturée », « Annulée »).
        Navigator.filtre("chauffeur/history.fxml", String.class).filter(histStatus.getItems()::contains)
                .ifPresent(histStatus::setValue);

        TableUtil.text(colRef, r -> r.ref, "cell-bold800");
        TableUtil.node(colRoute, r -> MissionsController.route(r.from, r.to));
        TableUtil.text(colClient, r -> r.client);
        TableUtil.text(colDate, r -> r.date);
        TableUtil.node(colProof, r -> Ui.pill(r.proofLabel, r.proofCls));
        TableUtil.node(colStatus, r -> Ui.pill(r.statusLabel, r.statusCls));
        TableUtil.node(colAction, r -> {
            Button b = MissionsController.link("Détails", "link-orange");
            b.setOnAction(e -> EspaceChauffeurUi.get().openMissionDetail(r.ref));
            return b;
        });
        table.setItems(lignes);
        TableUtil.fit(table, lignes, 0);

        histSearch.textProperty().addListener((o, a, b) -> refresh());
        histDu.valueProperty().addListener((o, a, b) -> refresh());
        histAu.valueProperty().addListener((o, a, b) -> refresh());
        Ui.echap(histSearch);
        installerMenu();
        refresh();
    }

    /** Clic droit / double-clic sur une mission. */
    private void installerMenu() {
        TableMenu.installer(table, r -> {
            MenuItem details = new MenuItem("Voir les détails");
            details.setOnAction(e -> EspaceChauffeurUi.get().openMissionDetail(r.ref));
            return List.of(details, TableMenu.copier("Copier la référence", r.ref));
        }, r -> EspaceChauffeurUi.get().openMissionDetail(r.ref));
    }

    /**
     * Filtre les missions déjà chargées par l'espace chauffeur (aucune requête à la base, même à chaque
     * frappe) ; les noms de clients viennent du même cache.
     */
    public void refresh() {
        EspaceChauffeurUi ctx = EspaceChauffeurUi.get();
        List<Mission> toutes = ctx.missions();
        List<Mission> filtrees = EspaceChauffeurService.rechercherHistorique(toutes,
                histSearch == null ? null : histSearch.getText(),
                statutSelectionne(),
                histDu == null ? null : histDu.getValue(),
                histAu == null ? null : histAu.getValue(),
                ctx::clientName);

        List<HistoryRow> resultat = new ArrayList<>();
        filtrees.stream()
                .sorted(Comparator.comparing(Mission::getDateDebut,
                        Comparator.nullsLast(Comparator.<LocalDateTime>reverseOrder())))
                .forEach(m -> {
                    StatutMission statut = m.getStatut();
                    String ref = m.getReference();
                    MissionData data = ctx.missionData.get(ref);
                    String statusLabel = data == null ? (statut == null ? "—" : statut.getLibelle()) : data.status;
                    String statusCls = data == null ? statutClass(statut) : data.statusCls;
                    boolean livree = statut == StatutMission.LIVREE || statut == StatutMission.FACTUREE;
                    String date = m.getDateDebut() == null ? "—" : DATE.format(m.getDateDebut());
                    resultat.add(new HistoryRow(ref, m.getVilleDepart(), m.getVilleArrivee(), ctx.clientName(m),
                            date, livree ? "Signée" : "Non applicable", livree ? "green" : "gray",
                            statusLabel, statusCls, true));
                });
        lignes.setAll(resultat);

        long done = toutes.stream()
                .filter(m -> m.getStatut() == StatutMission.LIVREE || m.getStatut() == StatutMission.FACTUREE).count();
        long cancelled = toutes.stream()
                .filter(m -> m.getStatut() == StatutMission.ANNULEE).count();
        historyDone.setText(String.valueOf(done));
        historyLate.setText("—"); // retard non calculé par MissionService
        historyCancelled.setText(String.valueOf(cancelled));
    }

    private StatutMission statutSelectionne() {
        String valeur = histStatus == null ? null : histStatus.getValue();
        if (valeur == null || valeur.equals(TOUS_LES_STATUTS)) {
            return null;
        }
        for (StatutMission statut : StatutMission.values()) {
            if (statut.getLibelle().equals(valeur)) {
                return statut;
            }
        }
        return null;
    }

    private static String statutClass(StatutMission statut) {
        return statut == StatutMission.LIVREE || statut == StatutMission.FACTUREE ? "green" : "gray";
    }

    @FXML
    private void applyHistoryFilters() {
        refresh();
    }

    /** Exporte exactement les lignes affichées dans la table. */
    @FXML
    private void exporter() {
        List<List<String>> lignesCsv = new ArrayList<>();
        for (HistoryRow row : table.getItems()) {
            lignesCsv.add(List.of(row.ref, row.from + " → " + row.to, row.client, row.date,
                    row.proofLabel, row.statusLabel));
        }
        Rapport rapport = new Rapport("Historique des missions",
                "historique-missions-" + LocalDate.now() + ".csv",
                List.of("Réf. ordre", "Itinéraire", "Client", "Date", "Preuve de livraison", "Statut"),
                lignesCsv,
                lignesCsv.size() + (lignesCsv.size() > 1 ? " missions" : " mission"));
        ExportRapport.proposer(new ImpressionRapport.Document(rapport,
                List.of("Missions affichées à l'écran (filtres appliqués)."), false), table.getScene().getWindow());
    }
}
