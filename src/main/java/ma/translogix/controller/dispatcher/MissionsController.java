package ma.translogix.controller.dispatcher;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import ma.translogix.AppContext;
import ma.translogix.controller.common.Dialogues;
import ma.translogix.controller.common.ExportRapport;
import ma.translogix.controller.common.GraphiqueInteractif;
import ma.translogix.controller.common.ImpressionRapport;
import ma.translogix.controller.common.Imprimable;
import ma.translogix.controller.common.SelectionGraphique;
import ma.translogix.dao.CritereMission;
import ma.translogix.model.Client;
import ma.translogix.model.Employe;
import ma.translogix.model.Mission;
import ma.translogix.model.StatutMission;
import ma.translogix.model.StatutVehicule;
import ma.translogix.model.Vehicule;
import ma.translogix.service.FiltreRapport;
import ma.translogix.service.MissionService;
import ma.translogix.service.Rapport;
import ma.translogix.service.RapportService;
import ma.translogix.service.TypeRapport;
import ma.translogix.util.Navigator;

/** "Ordres & Trajets" ([H5]): Hamid's orders table on real missions, with the status actions of MissionService. */
public class MissionsController implements Imprimable {

    /** One mission with the names it shows (looked up once per refresh). */
    record Ligne(Mission mission, String chauffeur, String vehicule, String client) {
    }

    @FXML private Button boutonNouvelle;
    @FXML private Label valeurEnCours;
    @FXML private Label piedEnCours;
    @FXML private Label valeurDispo;
    @FXML private Label totalVehicules;
    @FXML private ProgressBar progressionDispo;
    @FXML private TextField recherche;
    @FXML private TextField filtreChauffeur;
    @FXML private TextField filtreVille;
    @FXML private TableView<Ligne> table;
    @FXML private TableColumn<Ligne, String> colReference;
    @FXML private TableColumn<Ligne, Ligne> colChauffeur;
    @FXML private TableColumn<Ligne, Ligne> colItineraire;
    @FXML private TableColumn<Ligne, String> colCargaison;
    @FXML private TableColumn<Ligne, Ligne> colEta;
    @FXML private TableColumn<Ligne, Ligne> colStatut;
    @FXML private TableColumn<Ligne, Ligne> colActions;
    @FXML private BarChart<String, Number> graphiqueStatuts;
    @FXML private NumberAxis axeStatuts;
    @FXML private Label sousTitreStatuts;

    /** This page, as the Gérant's dashboard opens it with a status to filter on. */
    private static final String PAGE = "dispatcher/missions.fxml";

    private final MissionService service = AppContext.missionService();
    private final ObservableList<Ligne> donnees = FXCollections.observableArrayList();
    /** Status label chosen on the chart (or given by the dashboard): the table shows only those missions. */
    private final SelectionGraphique<String> selectionStatut = new SelectionGraphique<>();
    private Map<Long, Vehicule> vehicules = Map.of();
    private Map<Long, Employe> employes = Map.of();
    private Map<Long, Client> clients = Map.of();
    private List<Mission> missionsChargees = List.of();
    private long totalMissions;

    @FXML
    private void initialize() {
        colReference.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().mission().getReference()));
        colReference.setCellFactory(col -> DispatcherUi.texte("cell-strong"));
        colChauffeur.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue()));
        colChauffeur.setCellFactory(col -> DispatcherUi.doubleLigne(Ligne::chauffeur, Ligne::vehicule));
        colItineraire.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue()));
        colItineraire.setCellFactory(col -> DispatcherUi.doubleLigne(l -> l.mission().getItineraire(), Ligne::client));
        colCargaison.setCellValueFactory(c -> new SimpleStringProperty(cargaison(c.getValue().mission())));
        colCargaison.setCellFactory(col -> DispatcherUi.texte("cell-normal"));
        colEta.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue()));
        colEta.setCellFactory(col -> DispatcherUi.doubleLigne(
                l -> DispatcherUi.momentRelatif(l.mission().getDateFin(), LocalDate.now()),
                l -> "Départ " + DispatcherUi.momentRelatif(l.mission().getDateDebut(), LocalDate.now())));
        colStatut.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue()));
        colStatut.setCellFactory(col -> DispatcherUi.badge(l -> l.mission().getStatut().getLibelle(),
                l -> DispatcherUi.classeStatut(l.mission().getStatut())));
        colActions.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue()));
        colActions.setCellFactory(col -> DispatcherUi.liens(this::actions));

        table.setItems(donnees);
        installerMenuContextuel();
        recherche.textProperty().addListener((obs, avant, apres) -> appliquerRecherche());
        filtreChauffeur.textProperty().addListener((obs, avant, apres) -> appliquerRecherche());
        filtreVille.textProperty().addListener((obs, avant, apres) -> appliquerRecherche());
        Navigator.filtre(PAGE, String.class).ifPresent(selectionStatut.valeurProperty()::set);
        selectionStatut.valeurProperty().addListener((obs, avant, statut) -> {
            appliquerRecherche();
            afficherSousTitre();
        });

        if (DispatcherUi.lectureSeule()) {
            DispatcherUi.masquer(boutonNouvelle);
        }
        rafraichir();
    }

    @FXML
    private void nouvelle() {
        ouvrirFormulaire(null);
    }

    /** "Exporter la feuille de route": print / PDF or CSV of the missions to drive. */
    @FXML
    private void exporter() {
        var document = DispatcherUi.charger(this::documentAImprimer, null);
        if (document != null) {
            ExportRapport.proposer(document, table.getScene().getWindow());
        }
    }

    /**
     * Road sheet: missions on the road first, then planned ones, each by departure time, with client,
     * driver, truck, route and times (real data, through RapportService). Also used by the top-bar "Imprimer".
     */
    @Override
    public ImpressionRapport.Document documentAImprimer() {
        RapportService rapports = AppContext.rapportService();
        Rapport enCours = rapports.generer(TypeRapport.MISSIONS,
                new FiltreRapport(null, null, null, StatutMission.EN_COURS.getLibelle()));
        Rapport planifiees = rapports.generer(TypeRapport.MISSIONS,
                new FiltreRapport(null, null, null, StatutMission.PLANIFIEE.getLibelle()));
        List<List<String>> lignes = new ArrayList<>(enCours.lignes());
        lignes.addAll(planifiees.lignes());
        Rapport feuille = new Rapport("Feuille de route", "feuille-de-route-" + LocalDate.now() + ".csv",
                enCours.entetes(), lignes,
                enCours.lignes().size() + " en cours · " + planifiees.lignes().size() + " planifiée(s)");
        return new ImpressionRapport.Document(feuille,
                List.of("Missions en cours puis missions planifiées, par heure de départ."), false);
    }

    /** dispatcher.html actions, mapped to the lifecycle: planned -> edit / start / cancel, in progress -> delivered / cancel. */
    private List<DispatcherUi.Lien> actions(Ligne l) {
        Mission m = l.mission();
        List<DispatcherUi.Lien> liens = new ArrayList<>();
        if (m.getStatut() == StatutMission.PLANIFIEE) {
            liens.add(new DispatcherUi.Lien("Éditer", "link-blue", () -> ouvrirFormulaire(m)));
            liens.add(new DispatcherUi.Lien("Démarrer", "link-orange", () -> changer(() -> service.demarrer(m.getId()))));
        }
        if (m.getStatut() == StatutMission.EN_COURS) {
            liens.add(new DispatcherUi.Lien("Livrée", "link-green", () -> changer(() -> service.livrer(m.getId()))));
        }
        liens.add(new DispatcherUi.Lien("Modifier statut", "link-blue", () -> modifierStatut(m)));
        if (m.getStatut() == StatutMission.PLANIFIEE || m.getStatut() == StatutMission.EN_COURS) {
            liens.add(new DispatcherUi.Lien("Annuler", "link-red", () -> annuler(m)));
        }
        return liens;
    }

    /** Modal status change: the service alone decides which transitions are allowed. */
    private void modifierStatut(Mission m) {
        List<StatutMission> suivants = DispatcherUi.charger(() -> service.statutsSuivants(m.getId()), null);
        if (suivants == null) {
            return;
        }
        if (suivants.isEmpty()) {
            Dialogues.info("Modifier le statut", "Aucune transition n'est possible depuis « "
                    + m.getStatut().getLibelle() + " » pour " + m.getReference() + ".");
            return;
        }
        ChoiceDialog<StatutMission> dialogue = new ChoiceDialog<>(suivants.get(0), suivants);
        dialogue.setTitle("Modifier le statut");
        dialogue.setHeaderText(m.getReference() + " · " + m.getItineraire());
        dialogue.setContentText("Nouveau statut :");
        if (table.getScene() != null) {
            dialogue.initOwner(table.getScene().getWindow());
        }
        dialogue.showAndWait().ifPresent(nouveau -> {
            if (DispatcherUi.executer(() -> service.changerStatut(m.getId(), nouveau))) {
                rafraichir();
            }
        });
    }

    private void annuler(Mission m) {
        if (Dialogues.confirmer("Annuler la mission", "Annuler la mission " + m.getReference() + " ("
                + m.getItineraire() + ") ? Le camion et le chauffeur redeviennent libres sur cette période.")) {
            changer(() -> service.annuler(m.getId()));
        }
    }

    private void changer(Runnable action) {
        if (DispatcherUi.executer(action)) {
            rafraichir();
        }
    }

    private void ouvrirFormulaire(Mission mission) {
        if (DispatcherUi.<MissionFormulaireController>ouvrirFormulaire(table, MissionFormulaireController.FXML,
                f -> f.preparer(mission, null))) {
            rafraichir();
        }
    }

    /**
     * Right-click menu on a mission row. The controller only selects the row and opens the existing dialogs:
     * every rule (allowed transitions, assignment overlaps, eligible missions) stays in the services.
     */
    private void installerMenuContextuel() {
        table.setRowFactory(vue -> {
            TableRow<Ligne> ligne = new TableRow<>();
            MenuItem modifier = new MenuItem("Modifier statut");
            MenuItem assigner = new MenuItem("Assigner chauffeur");
            MenuItem declarer = new MenuItem("Déclarer incident");
            if (DispatcherUi.lectureSeule()) {
                modifier.setDisable(true);
                assigner.setDisable(true);
                declarer.setDisable(true);
            }
            modifier.setOnAction(e -> actionSurLigne(ligne, this::modifierStatut));
            assigner.setOnAction(e -> actionSurLigne(ligne, this::assignerChauffeur));
            declarer.setOnAction(e -> actionSurLigne(ligne, this::declarerIncident));
            ContextMenu menu = new ContextMenu(modifier, assigner, declarer);
            // A right-click on an unselected row must still act on the row under the cursor.
            ligne.setOnContextMenuRequested(e -> {
                if (!ligne.isEmpty() && !ligne.isSelected() && ligne.getIndex() >= 0) {
                    vue.getSelectionModel().select(ligne.getIndex());
                }
            });
            // No menu on the empty area below the last mission.
            ligne.contextMenuProperty().bind(
                    Bindings.when(ligne.emptyProperty()).then((ContextMenu) null).otherwise(menu));
            return ligne;
        });
    }

    private void actionSurLigne(TableRow<Ligne> ligne, Consumer<Mission> action) {
        Ligne selection = ligne.getItem();
        if (selection != null) {
            action.accept(selection.mission());
        }
    }

    /** Same assignment dialog as Planning Chauffeurs, limited to the mission of the row. */
    private void assignerChauffeur(Mission mission) {
        if (DispatcherUi.<MissionFormulaireController>ouvrirFormulaire(table, MissionFormulaireController.FXML,
                f -> f.preparerAffectation(mission, null))) {
            rafraichir();
        }
    }

    /** Same incident dialog as Incidents & Alertes, with the mission of the row pre-selected. */
    private void declarerIncident(Mission mission) {
        if (DispatcherUi.<IncidentFormulaireController>ouvrirFormulaire(table, IncidentFormulaireController.FXML,
                f -> f.preparer(mission))) {
            rafraichir();
        }
    }

    private void rafraichir() {
        if (!DispatcherUi.executer(this::actualiserDonnees)) {
            donnees.setAll(List.of());
            table.refresh();
            valeurEnCours.setText("—");
            piedEnCours.setText("Données indisponibles");
            valeurDispo.setText("—");
            totalVehicules.setText("");
            progressionDispo.setProgress(0);
            graphiqueStatuts.getData().clear();
            sousTitreStatuts.setText("Données indisponibles");
        }
    }

    private void actualiserDonnees() {
        vehicules = AppContext.vehiculeService().lister().stream()
                .collect(Collectors.toMap(Vehicule::getId, Function.identity()));
        employes = AppContext.employeService().lister().stream()
                .collect(Collectors.toMap(Employe::getId, Function.identity()));
        clients = AppContext.clientService().lister().stream()
                .collect(Collectors.toMap(Client::getId, Function.identity()));
        missionsChargees = service.lister();
        mettreAJourIndicateurs();
        remplirGraphiqueStatuts();
        appliquerRecherche();
    }

    /**
     * Builds the criteria only; the reference / driver / city filtering belongs to MissionService and the DAO.
     * The status chosen on the chart only narrows what is displayed, like the search box.
     */
    private void appliquerRecherche() {
        CritereMission critere = new CritereMission(recherche.getText(), filtreChauffeur.getText(),
                filtreVille.getText());
        List<Mission> missions = DispatcherUi.charger(() -> service.rechercher(critere), List.of());
        String statut = selectionStatut.getValeur();
        donnees.setAll(missions.stream()
                .filter(m -> statut == null || m.getStatut().getLibelle().equals(statut))
                .map(this::ligne).toList());
        table.refresh();
    }

    private Ligne ligne(Mission m) {
        return new Ligne(m, nom(employes.get(m.getChauffeurId())),
                vehicule(vehicules.get(m.getVehiculeId())),
                clients.containsKey(m.getClientId()) ? clients.get(m.getClientId()).getNom() : "—");
    }

    private void mettreAJourIndicateurs() {
        long enCours = missionsChargees.stream().filter(m -> m.getStatut() == StatutMission.EN_COURS).count();
        long planifiees = missionsChargees.stream().filter(m -> m.getStatut() == StatutMission.PLANIFIEE).count();
        valeurEnCours.setText(String.valueOf(enCours));
        piedEnCours.setText(planifiees == 0 ? "Aucune mission planifiée"
                : planifiees + (planifiees > 1 ? " missions planifiées" : " mission planifiée"));

        long enService = vehicules.values().stream().filter(v -> v.getStatut() == StatutVehicule.EN_SERVICE).count();
        long occupes = missionsChargees.stream().filter(m -> m.getStatut() == StatutMission.EN_COURS)
                .map(Mission::getVehiculeId).distinct().count();
        long dispo = Math.max(0, enService - occupes);
        valeurDispo.setText(String.valueOf(dispo));
        totalVehicules.setText("/ " + vehicules.size());
        progressionDispo.setProgress(vehicules.isEmpty() ? 0 : (double) dispo / vehicules.size());
    }

    /** "Missions par statut": the service asks the DAO for one count per status, the controller only draws them. */
    private void remplirGraphiqueStatuts() {
        List<MissionService.Part> parties = service.missionsParStatut();
        graphiqueStatuts.getData().clear();
        XYChart.Series<String, Number> serie = new XYChart.Series<>();
        graphiqueStatuts.getData().add(serie);
        long total = 0;
        for (MissionService.Part partie : parties) {
            total += partie.nombre();
            XYChart.Data<String, Number> point = new XYChart.Data<>(partie.libelle(), partie.nombre());
            serie.getData().add(point);
            long nombre = partie.nombre();
            String detail = partie.libelle() + " : " + nombre + " mission(s)";
            GraphiqueInteractif.selectionnable(point.nodeProperty(), detail, partie.libelle(), selectionStatut);
        }
        axeStatuts.setTickUnit(1);
        axeStatuts.setTickLabelFormatter(new NumberAxis.DefaultFormatter(axeStatuts) {
            @Override
            public String toString(Number valeur) {
                return String.valueOf(valeur.intValue());
            }
        });
        totalMissions = total;
        afficherSousTitre();
    }

    /** Says when the table is filtered: the dashboard may ask for a status this chart does not draw. */
    private void afficherSousTitre() {
        String statut = selectionStatut.getValeur();
        sousTitreStatuts.setText(totalMissions + (totalMissions > 1 ? " missions" : " mission") + " · cycle de vie"
                + (statut == null ? "" : " · tableau filtré : " + statut));
    }

    static String nom(Employe e) {
        return e == null ? "—" : e.getNomComplet();
    }

    /** "12345-A-6 · Volvo FH". */
    static String vehicule(Vehicule v) {
        if (v == null) {
            return "—";
        }
        return v.getDesignation().isEmpty() ? v.getMatricule() : v.getMatricule() + " · " + v.getDesignation();
    }

    /** "24 T · Produits frais", as in the mockup. */
    private static String cargaison(Mission m) {
        String poids = DispatcherUi.tonnes(m.getPoidsTonnes()).replace(" t", " T");
        return m.getCargaison() == null ? poids : poids + " · " + m.getCargaison();
    }
}
