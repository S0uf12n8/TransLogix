package ma.translogix.controller.comptable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DatePicker;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.util.StringConverter;
import ma.translogix.AppContext;
import ma.translogix.controller.common.Dialogues;
import ma.translogix.controller.common.ExportRapport;
import ma.translogix.controller.common.Imprimable;
import ma.translogix.controller.common.ImpressionRapport;
import ma.translogix.dao.CritereFacture;
import ma.translogix.model.Client;
import ma.translogix.model.Facture;
import ma.translogix.model.StatutFacture;
import ma.translogix.service.ClientService;
import ma.translogix.service.FactureService;
import ma.translogix.service.Rapport;
import ma.translogix.util.Formats;
import ma.translogix.util.MessagesErreur;
import ma.translogix.util.Navigator;
import ma.translogix.util.ValidationException;

/** "Facturation clients": searchable invoice register; new invoice and payment in dialogs. No rules here. */
public class FacturesController implements Imprimable {

    /** First option of the status filter: no restriction. */
    private static final String PAGE = "comptable/factures.fxml";
    private static final String TOUS_LES_STATUTS = "Tous les statuts";
    private static final String TOUS_LES_CLIENTS = "Tous les clients";

    /** One-shot preselection requested by the recouvrement page before navigating here. */
    private static Long clientFiltreDemande;

    static void preparerFiltreClient(Long clientId) {
        clientFiltreDemande = clientId;
    }

    @FXML private Button boutonNouvelle;
    @FXML private TextField recherche;
    @FXML private ComboBox<String> filtreStatut;
    @FXML private ComboBox<Client> filtreClient;
    @FXML private DatePicker filtreDu;
    @FXML private DatePicker filtreAu;
    @FXML private TextField filtreMontantMin;
    @FXML private TextField filtreMontantMax;
    @FXML private Button boutonReset;
    @FXML private TableView<Facture> table;
    @FXML private TableColumn<Facture, String> colNumero;
    @FXML private TableColumn<Facture, String> colClient;
    @FXML private TableColumn<Facture, String> colEmission;
    @FXML private TableColumn<Facture, String> colEcheance;
    @FXML private TableColumn<Facture, String> colHt;
    @FXML private TableColumn<Facture, String> colTva;
    @FXML private TableColumn<Facture, String> colTtc;
    @FXML private TableColumn<Facture, String> colStatut;
    @FXML private TableColumn<Facture, Facture> colActions;

    private final FactureService factures = AppContext.factureService();
    private final ClientService clients = AppContext.clientService();
    private final ObservableList<Facture> donnees = FXCollections.observableArrayList();
    private final Map<Long, String> nomsClients = new HashMap<>();
    private FilteredList<Facture> filtres;

    @FXML
    private void initialize() {
        colNumero.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNumero()));
        colNumero.setCellFactory(col -> ComptableUi.texte("cell-strong"));
        colClient.setCellValueFactory(c -> new SimpleStringProperty(client(c.getValue())));
        colClient.setCellFactory(col -> ComptableUi.texte("cell-normal"));
        colEmission.setCellValueFactory(c -> new SimpleStringProperty(Formats.date(c.getValue().getDateEmission())));
        colEmission.setCellFactory(col -> ComptableUi.texte("cell-normal"));
        colEcheance.setCellValueFactory(c -> new SimpleStringProperty(Formats.date(c.getValue().getDateEcheance())));
        colEcheance.setCellFactory(col -> ComptableUi.texte("cell-normal"));
        colHt.setCellValueFactory(c -> new SimpleStringProperty(Formats.mad(c.getValue().getMontantHT())));
        colHt.setCellFactory(col -> ComptableUi.texte("cell-normal"));
        colTva.setCellValueFactory(c -> new SimpleStringProperty(Formats.mad(c.getValue().getMontantTva())));
        colTva.setCellFactory(col -> ComptableUi.texte("cell-normal"));
        colTtc.setCellValueFactory(c -> new SimpleStringProperty(Formats.mad(c.getValue().getMontantTtc())));
        colTtc.setCellFactory(col -> ComptableUi.texte("cell-strong"));
        colStatut.setCellValueFactory(c -> new SimpleStringProperty(factures.libelleStatut(c.getValue())));
        colStatut.setCellFactory(col -> ComptableUi.badge(ComptableUi::classeStatut));
        colActions.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue()));
        colActions.setCellFactory(col -> new TableCell<>() {
            private final Button imprimer = new Button("Imprimer");
            private final Button regler = new Button("Régler");
            private final Button annuler = new Button("Annuler");
            private final HBox boutons = new HBox(6, imprimer, regler, annuler);

            {
                imprimer.getStyleClass().add("link-blue");
                regler.getStyleClass().add("link-orange");
                annuler.getStyleClass().add("link-red");
                for (Button b : new Button[] {imprimer, regler, annuler}) {
                    b.setMinWidth(Region.USE_PREF_SIZE);
                }
                imprimer.setOnAction(e -> imprimerFacture(getItem()));
                regler.setOnAction(e -> regler(getItem()));
                annuler.setOnAction(e -> annuler(getItem()));
            }

            @Override
            protected void updateItem(Facture f, boolean empty) {
                super.updateItem(f, empty);
                setText(null);
                boolean affiche = !empty && f != null;
                // Only an unpaid invoice can be paid or cancelled; the G?rant's view is read-only.
                boolean modifiable = affiche && f.getStatut() == StatutFacture.EN_ATTENTE
                        && !ComptableUi.lectureSeule();
                imprimer.setVisible(affiche);
                imprimer.setManaged(affiche);
                regler.setVisible(modifiable);
                regler.setManaged(modifiable);
                annuler.setVisible(modifiable);
                annuler.setManaged(modifiable);
                setGraphic(affiche ? boutons : null);
            }
        });

        table.setRowFactory(tv -> ligneAvecMenu());

        filtres = new FilteredList<>(donnees);
        SortedList<Facture> tries = new SortedList<>(filtres);
        tries.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(tries);

        preparerFiltres();
        Long clientDemande = clientFiltreDemande;
        clientFiltreDemande = null;
        if (clientDemande != null) {
            filtreClient.setValue(clients.lister().stream()
                    .filter(c -> clientDemande.equals(c.getId()))
                    .findFirst()
                    .orElse(null));
        }
        // A dashboard chart opens this page on the status or the month of issue that was clicked.
        Navigator.filtre(PAGE, String.class).filter(filtreStatut.getItems()::contains)
                .ifPresent(filtreStatut::setValue);
        Navigator.filtre(PAGE, YearMonth.class).ifPresent(mois -> {
            filtreDu.setValue(mois.atDay(1));
            filtreAu.setValue(mois.atEndOfMonth());
        });
        if (ComptableUi.lectureSeule()) {
            ComptableUi.masquer(boutonNouvelle);
        }
        rafraichir();
    }

    // ------------------------------------------------------------------ SEARCH

    /** Populates the filter controls; every change recomputes the displayed rows. */
    private void preparerFiltres() {
        filtreStatut.setItems(FXCollections.observableArrayList(TOUS_LES_STATUTS, "En attente", "En retard",
                StatutFacture.PAYEE.getLibelle(), StatutFacture.ANNULEE.getLibelle()));
        filtreStatut.setValue(TOUS_LES_STATUTS);

        filtreClient.setItems(FXCollections.observableArrayList(clients.lister()));
        filtreClient.setValue(null);
        filtreClient.setPromptText(TOUS_LES_CLIENTS); // Client.toString() is the company name

        for (DatePicker date : new DatePicker[] {filtreDu, filtreAu}) {
            date.setConverter(dateConverter());
        }

        recherche.textProperty().addListener((obs, ancien, requete) -> appliquerFiltres());
        filtreStatut.valueProperty().addListener((obs, ancien, valeur) -> appliquerFiltres());
        filtreClient.valueProperty().addListener((obs, ancien, valeur) -> appliquerFiltres());
        filtreDu.valueProperty().addListener((obs, ancien, valeur) -> appliquerFiltres());
        filtreAu.valueProperty().addListener((obs, ancien, valeur) -> appliquerFiltres());
        filtreMontantMin.textProperty().addListener((obs, ancien, valeur) -> appliquerFiltres());
        filtreMontantMax.textProperty().addListener((obs, ancien, valeur) -> appliquerFiltres());
    }

    /** Clears every criterion at once (the table comes back sorted, newest first). */
    @FXML
    private void reinitialiser() {
        recherche.clear();
        filtreStatut.setValue(TOUS_LES_STATUTS);
        filtreClient.setValue(null);
        filtreDu.setValue(null);
        filtreAu.setValue(null);
        filtreMontantMin.clear();
        filtreMontantMax.clear();
        appliquerFiltres();
    }

    /**
     * Asks the service/DAO for the matching ids, then keeps only those rows in the table. The table keeps its
     * live observable list (so a payment still refreshes it), while the real filtering logic stays in the service
     * and can move to a JDBC query without changing this screen.
     */
    private void appliquerFiltres() {
        Set<Long> correspondants = factures.rechercher(critere()).stream()
                .map(Facture::getId)
                .collect(Collectors.toSet());
        filtres.setPredicate(f -> correspondants.contains(f.getId()));
    }

    private CritereFacture critere() {
        return new CritereFacture(recherche.getText(), clientFiltre(), statutFiltre(), filtreDu.getValue(),
                filtreAu.getValue(), montant(filtreMontantMin.getText()), montant(filtreMontantMax.getText()));
    }

    private Long clientFiltre() {
        Client c = filtreClient.getValue();
        return c == null ? null : c.getId();
    }

    private String statutFiltre() {
        String valeur = filtreStatut.getValue();
        return valeur == null || valeur.equals(TOUS_LES_STATUTS) ? null : valeur;
    }

    /** Invalid amount text is ignored rather than hiding every row; the same parser as the invoice dialog. */
    private static BigDecimal montant(String texte) {
        BigDecimal valeur = FactureFormulaireController.lireMontant(texte);
        return valeur != null && valeur.signum() >= 0 ? valeur : null;
    }

    private static StringConverter<LocalDate> dateConverter() {
        return new StringConverter<>() {
            @Override
            public String toString(LocalDate date) {
                return Formats.date(date);
            }

            @Override
            public LocalDate fromString(String texte) {
                try {
                    return texte == null || texte.isBlank() ? null : Formats.lireDate(texte);
                } catch (ValidationException e) {
                    return null;
                }
            }
        };
    }

    // ------------------------------------------------------------------ CONTEXT MENU & DIALOGS

    /**
     * One context menu per row, built once. The actions are recomputed when the menu opens because the invoice
     * status may have changed since the row was created. Double-click shows the full invoice detail.
     */
    private TableRow<Facture> ligneAvecMenu() {
        TableRow<Facture> ligne = new TableRow<>();
        MenuItem details = new MenuItem("Voir détails");
        MenuItem regler = new MenuItem("Enregistrer un règlement…");
        MenuItem annuler = new MenuItem("Annuler la facture…");
        annuler.getStyleClass().add("menu-danger");
        details.setOnAction(e -> voirDetails(ligne.getItem()));
        regler.setOnAction(e -> regler(ligne.getItem()));
        annuler.setOnAction(e -> annuler(ligne.getItem()));
        ContextMenu menu = new ContextMenu(details, regler, new SeparatorMenuItem(), annuler);

        menu.setOnShowing(e -> {
            Facture f = ligne.getItem();
            boolean modifiable = f != null && f.getStatut() == StatutFacture.EN_ATTENTE
                    && !ComptableUi.lectureSeule();
            regler.setVisible(modifiable);
            annuler.setVisible(modifiable);
            menu.getItems().get(2).setVisible(modifiable); // separator before "Annuler"
        });
        ligne.emptyProperty().addListener((obs, avant, vide) -> ligne.setContextMenu(vide ? null : menu));
        ligne.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2 && !ligne.isEmpty()) {
                voirDetails(ligne.getItem());
            }
        });
        return ligne;
    }

    /** Full invoice information, including its recorded payments (read-only). */
    private void voirDetails(Facture f) {
        if (f == null) {
            return;
        }
        StringBuilder texte = new StringBuilder()
                .append("Facture ").append(f.getNumero()).append('\n')
                .append("Client : ").append(client(f)).append('\n')
                .append("Mission : ").append(f.getReferenceTrajet() == null ? "—" : f.getReferenceTrajet()).append('\n')
                .append("Émission : ").append(Formats.date(f.getDateEmission())).append('\n')
                .append("Échéance : ").append(Formats.date(f.getDateEcheance())).append('\n')
                .append("Montant HT : ").append(Formats.mad(f.getMontantHT())).append('\n')
                .append("TVA : ").append(Formats.mad(f.getMontantTva())).append('\n')
                .append("Montant TTC : ").append(Formats.mad(f.getMontantTtc())).append('\n')
                .append("Statut : ").append(factures.libelleStatut(f));
        var paiements = factures.paiementsDe(f.getId());
        texte.append("\n\nRèglements enregistrés : ");
        if (paiements.isEmpty()) {
            texte.append("aucun");
        } else {
            paiements.forEach(p -> texte.append("\n• ").append(Formats.date(p.getDate()))
                    .append(" · ").append(p.getMode().getLibelle())
                    .append(" · ").append(p.getReference()));
        }
        Dialogues.info("Détail de la facture " + f.getNumero(), texte.toString());
    }

    /** Asks for confirmation before the irreversible payment recording, then opens the payment dialog. */
    private void regler(Facture facture) {
        if (facture == null || ComptableUi.lectureSeule()) {
            return;
        }
        if (!Dialogues.confirmer("Enregistrer un règlement",
                "Vous allez enregistrer le règlement de la facture " + facture.getNumero() + " ("
                        + Formats.mad(facture.getMontantTtc()) + ").\nCette opération est définitive. Continuer ?")) {
            return;
        }
        if (ComptableUi.<PaiementFormulaireController>ouvrirFormulaire(table,
                PaiementFormulaireController.FXML, f -> f.preparer(facture, client(facture)))) {
            rafraichir();
        }
    }

    /** Cancels an unpaid invoice after explicit confirmation; the invoice stays in the history. */
    private void annuler(Facture facture) {
        if (facture == null || ComptableUi.lectureSeule()) {
            return;
        }
        if (!Dialogues.confirmer("Annuler la facture",
                "Annuler la facture " + facture.getNumero() + " ?\n"
                        + "Elle sera conservée dans l'historique mais ne pourra plus être réglée.")) {
            return;
        }
        try {
            factures.annuler(facture.getId());
            rafraichir();
        } catch (ValidationException e) {
            Dialogues.erreur(e.getMessage());
        }
    }

    @FXML
    private void nouvelle() {
        if (ComptableUi.<FactureFormulaireController>ouvrirFormulaire(table, FactureFormulaireController.FXML,
                FactureFormulaireController::preparer)) {
            rafraichir();
        }
    }

    private void rafraichir() {
        nomsClients.clear();
        clients.lister().forEach(c -> nomsClients.put(c.getId(), c.getNom()));
        donnees.setAll(factures.lister());
        appliquerFiltres();
    }

    private String client(Facture f) {
        return nomsClients.getOrDefault(f.getClientId(), "—");
    }

    /**
     * "Exporter": the invoices shown right now (search, filters and sort applied), as print/PDF or CSV, with the
     * columns and totals of the admin "Facturation" report. An empty table gives a file with the header only.
     */
    @FXML
    private void exporter() {
        try {
            ExportRapport.proposer(documentAImprimer(), table.getScene().getWindow());
        } catch (RuntimeException e) {
            Dialogues.erreur(MessagesErreur.pourUtilisateur(e));
        }
    }

    /** Impression/export de toutes les factures affichées (filtres appliqués). */
    @Override
    public ImpressionRapport.Document documentAImprimer() {
        Rapport rapport = AppContext.rapportService().factures(List.copyOf(table.getItems()));
        return new ImpressionRapport.Document(rapport,
                List.of("Factures affichées ? l'écran (recherche, filtres et tri appliqués)."), false);
    }

    /** Impression d'une seule facture (action par ligne). */
    private void imprimerFacture(Facture facture) {
        if (facture == null) {
            return;
        }
        try {
            Rapport rapport = AppContext.rapportService().factures(List.of(facture));
            ImpressionRapport.imprimer(new ImpressionRapport.Document(rapport,
                    List.of("Détail de la facture " + (facture.getNumero() == null ? "-" : facture.getNumero()) + "."),
                    false), table.getScene().getWindow());
        } catch (RuntimeException e) {
            Dialogues.erreur(MessagesErreur.pourUtilisateur(e));
        }
    }
}
