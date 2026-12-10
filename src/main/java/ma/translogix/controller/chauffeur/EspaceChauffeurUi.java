package ma.translogix.controller.chauffeur;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import javafx.util.Duration;
import ma.translogix.controller.chauffeur.Rows.ExpenseRow;
import ma.translogix.controller.common.Dialogues;
import ma.translogix.model.Client;
import ma.translogix.model.Depense;
import ma.translogix.model.Employe;
import ma.translogix.model.Mission;
import ma.translogix.model.StatutDepense;
import ma.translogix.model.StatutMission;
import ma.translogix.model.TypeDepense;
import ma.translogix.model.Vehicule;
import ma.translogix.service.DeclarationsChauffeurService;
import ma.translogix.service.DeclarationsChauffeurService.SyntheseRecus;
import ma.translogix.service.DepenseService;
import ma.translogix.service.EspaceChauffeurService;
import ma.translogix.util.Formats;
import ma.translogix.util.MessagesErreur;
import ma.translogix.util.Navigator;
import ma.translogix.util.Session;

/**
 * Bridge between the six driver FXML sections and the main TransLogix application.
 * They run inside the main shell only (the standalone "zip" window was removed).
 *
 * The zip version kept every value here as hardcoded demo data. This version keeps the
 * same public API but reads and writes through the main service layer
 * (EspaceChauffeurService -> MissionService -> DAO). Switching the DAOs from InMemory to
 * JDBC will make these screens follow without touching a controller.
 */
public final class EspaceChauffeurUi {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.FRENCH);
    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("HH:mm", Locale.FRENCH);

    private static final Map<String, String> PAGES = Map.ofEntries(
            Map.entry("driver-home", "chauffeur/dashboard.fxml"),
            Map.entry("driver-missions", "chauffeur/missions.fxml"),
            Map.entry("driver-expenses", "chauffeur/expenses.fxml"),
            Map.entry("driver-profile", "chauffeur/profile.fxml"),
            Map.entry("driver-pod", "chauffeur/pod.fxml"),
            Map.entry("driver-inspection", "chauffeur/inspection.fxml"));

    public static final String[] STEP_LABELS = {"Ordre accepté", "Chargement terminé", "Départ du site de chargement",
            "Arrivée au site de déchargement", "Déchargement terminé", "Preuve de livraison transmise"};

    private static final EspaceChauffeurUi INSTANCE = new EspaceChauffeurUi();

    public static EspaceChauffeurUi get() {
        // The bridge is often created before login (FXML preview). Refresh on first access
        // after a session change so every screen sees the current driver's data.
        INSTANCE.ensureSynced();
        return INSTANCE;
    }

    private void ensureSynced() {
        assureCharge();
    }

    static {
        loadFont("/ma/translogix/fonts/fa-solid-900.ttf");
        loadFont("/ma/translogix/fonts/fa-regular-400.ttf");
    }

    // Shared observable state used by the sections.
    public final Map<String, MissionData> missionData = new LinkedHashMap<>();
    /** The driver's receipts as the accountant sees them, re-read by chargerDeclarations(). */
    public final ObservableList<ExpenseRow> expenseRows = FXCollections.observableArrayList();

    /** Mission ref currently shown by the detail / POD screens. */
    public String selectedMissionRef;

    private final Map<String, int[]> progression = new LinkedHashMap<>();
    private final Map<String, Mission> missionsByRef = new LinkedHashMap<>();
    private final Map<Long, Client> clientsParId = new HashMap<>();
    private final Map<Long, Vehicule> vehiculesParId = new HashMap<>();
    private Long loadedForUserId;
    private boolean charge;
    private Employe chauffeur;
    private String erreur;

    // Registered page controllers (the shell loads each page once per visit).
    private ExpensesController expenses;
    /** KPI row of the receipts page, computed with the receipts read by the last chargerDeclarations(). */
    private SyntheseRecus syntheseRecus = SyntheseRecus.VIDE;
    private Stage modalStage;

    private EspaceChauffeurUi() {
        reload();
    }

    // ------------------------------------------------------------------ service bridge

    private static EspaceChauffeurService espace() {
        return ma.translogix.AppContext.espaceChauffeurService();
    }

    private static DeclarationsChauffeurService declarations() {
        return ma.translogix.AppContext.declarationsChauffeurService();
    }

    /** The employee behind the logged-in account, read once per reload. */
    public Employe chauffeur() {
        assureCharge();
        return chauffeur;
    }

    /** French message explaining why the driver data could not be loaded, if any. */
    public String erreur() {
        assureCharge();
        return erreur;
    }

    /** Missions of the logged-in driver, straight from the main service. */
    public List<Mission> missions() {
        assureCharge();
        return List.copyOf(missionsByRef.values());
    }

    private void assureCharge() {
        Long userId = currentUserId();
        if (!charge || !Objects.equals(userId, loadedForUserId)) {
            reload();
        }
    }

    private static Long currentUserId() {
        try {
            ma.translogix.model.Utilisateur u = Session.utilisateur();
            return u == null ? null : u.getId();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private void setErreur(Throwable e) {
        if (erreur == null) {
            erreur = MessagesErreur.pourUtilisateur(e);
        }
    }

    private Employe fetchChauffeur() {
        try {
            return espace().chauffeur();
        } catch (RuntimeException e) {
            // Unlinked account or database problem: the message is shown in the missions empty state.
            setErreur(e);
            return null;
        }
    }

    private List<Mission> fetchMissions() {
        if (chauffeur == null) {
            return List.of();
        }
        try {
            return espace().mesMissions();
        } catch (RuntimeException e) {
            setErreur(e);
            return List.of();
        }
    }

    public Optional<Mission> mission(String ref) {
        return Optional.ofNullable(missionsByRef.get(ref));
    }

    /** From the clients read by the last reload() (one list per reload, not one per mission). */
    public Optional<Client> client(Long id) {
        return id == null ? Optional.empty() : Optional.ofNullable(clientsParId.get(id));
    }

    /** From the vehicles read by the last reload(). */
    public Optional<Vehicule> vehicule(Long id) {
        return id == null ? Optional.empty() : Optional.ofNullable(vehiculesParId.get(id));
    }

    public String clientName(Mission m) {
        return client(m.getClientId()).map(Client::getNom).orElse("—");
    }

    /** Re-read missions, clients, vehicles and receipts from the main services. */
    public void reload() {
        loadedForUserId = currentUserId();
        charge = true;
        erreur = null;
        chauffeur = fetchChauffeur();
        List<Mission> missions = fetchMissions();
        // Clients and vehicles are read once here, then looked up by id: no query per mission (no N+1).
        clientsParId.clear();
        try {
            ma.translogix.AppContext.clientService().lister().forEach(c -> clientsParId.put(c.getId(), c));
        } catch (RuntimeException e) {
            setErreur(e);
        }
        vehiculesParId.clear();
        try {
            ma.translogix.AppContext.vehiculeService().lister().forEach(v -> vehiculesParId.put(v.getId(), v));
        } catch (RuntimeException e) {
            setErreur(e);
        }
        Map<String, MissionData> nouveau = new LinkedHashMap<>();
        missionsByRef.clear();
        for (Mission m : missions) {
            String ref = m.getReference();
            missionsByRef.put(ref, m);
            Client client = client(m.getClientId()).orElse(null);
            Vehicule vehicule = vehicule(m.getVehiculeId()).orElse(null);

            int[] progress = progression.computeIfAbsent(ref, k -> new int[]{progressionInitial(m.getStatut())});
            MissionData d = new MissionData(
                    ref,
                    m.getVilleDepart(), m.getVilleArrivee(),
                    libelleStatut(m.getStatut()), classeStatut(m.getStatut()),
                    client == null ? "—" : client.getNom(),
                    client == null || client.getTelephone() == null ? "—" : client.getTelephone(),
                    m.getVilleDepart(), "Site de chargement " + nvl(m.getVilleDepart()),
                    m.getVilleArrivee(), "Site de livraison " + nvl(m.getVilleArrivee()),
                    m.getDateDebut() == null ? Ui.todayShort() : DATE.format(m.getDateDebut()),
                    m.getDateDebut() == null ? Ui.nowTime() : HEURE.format(m.getDateDebut()),
                    m.getDateFin() == null ? "—" : HEURE.format(m.getDateFin()),
                    m.getPoidsTonnes() == null ? "" : m.getPoidsTonnes().stripTrailingZeros().toPlainString() + " T",
                    nvl(m.getCargaison()),
                    progress[0],
                    instructions(m, client, vehicule));
            d.missionId = m.getId();
            d.vehicle = vehicule == null ? "—"
                    : nvl(vehicule.getMarque()) + " " + nvl(vehicule.getModele()) + " · " + vehicule.getMatricule();
            nouveau.put(ref, d);
        }
        missionData.clear();
        missionData.putAll(nouveau);
        if (selectedMissionRef == null || !missionData.containsKey(selectedMissionRef)) {
            selectedMissionRef = missionData.keySet().stream().findFirst().orElse(null);
        }
        chargerDeclarations();
    }

    public void demarrer(String ref) {
        Mission m = missionsByRef.get(ref);
        if (m != null) {
            espace().demarrer(m.getId());
            appliquerStatut(ref, StatutMission.EN_COURS);
        }
    }

    public void livrer(String ref) {
        Mission m = missionsByRef.get(ref);
        if (m != null) {
            espace().livrer(m.getId());
            appliquerStatut(ref, StatutMission.LIVREE);
        }
    }

    /** Mirrors a status change locally: no second pass over clients, vehicles and documents. */
    private void appliquerStatut(String ref, StatutMission statut) {
        Mission m = missionsByRef.get(ref);
        if (m == null) {
            return;
        }
        m.setStatut(statut);
        MissionData d = missionData.get(ref);
        if (d != null) {
            d.status = libelleStatut(statut);
            d.statusCls = classeStatut(statut);
            int[] p = progression.computeIfAbsent(ref, k -> new int[]{progressionInitial(statut)});
            p[0] = progressionInitial(statut);
            d.done = p[0];
        }
    }

    /** Step progress is a view concern; the real status lives in MissionService. */
    public void avancerEtape(String ref) {
        int[] p = progression.get(ref);
        if (p != null && p[0] < STEP_LABELS.length) {
            p[0]++;
            MissionData d = missionData.get(ref);
            if (d != null) {
                d.done = p[0];
            }
        }
    }

    // ------------------------------------------------------------------ navigation / UI

    public void register(ExpensesController c) { this.expenses = c; }

    public ExpensesController expenses() { return expenses; }

    // ------------------------------------------------------------------ receipts (saved)

    /** Started missions of this driver, for the receipt form. */
    public List<Mission> missionsPourRecu() {
        return declarations().missionsPourRecu();
    }

    /** Saves the receipt through DepenseService (the accountant validates it), then re-reads the list. */
    public Depense soumettreRecu(Long missionId, TypeDepense type, String station, BigDecimal montant,
                                 BigDecimal litres) {
        Depense depense = declarations().soumettreRecu(missionId, type, station, montant, litres);
        chargerDeclarations();
        return depense;
    }

    public SyntheseRecus syntheseRecus() {
        return syntheseRecus;
    }

    /** The driver's receipts as the accountant sees them (statuses included). */
    private void chargerDeclarations() {
        if (chauffeur == null) {
            syntheseRecus = SyntheseRecus.VIDE;
            expenseRows.clear();
            return;
        }
        try {
            List<Depense> recus = declarations().mesRecus();
            syntheseRecus = declarations().synthese(recus); // before setAll: the receipts page refreshes on change
            expenseRows.setAll(recus.stream().map(this::ligneRecu).toList());
        } catch (RuntimeException e) {
            setErreur(e);
        }
    }

    private ExpenseRow ligneRecu(Depense d) {
        String classe = switch (d.getStatut()) {
            case EN_ATTENTE -> "amber";
            case VALIDEE -> "green";
            case REFUSEE -> "red";
        };
        String statut = DepenseService.libelleStatut(d.getStatut())
                + (d.getStatut() == StatutDepense.REFUSEE && d.getMotifRefus() != null ? " : " + d.getMotifRefus() : "");
        return new ExpenseRow("N° " + d.getId(), referenceMission(d.getMissionId()), d.getType().getLibelle(),
                d.getStation(), Formats.mad(d.getMontant()), statut, classe);
    }

    private String referenceMission(Long missionId) {
        return missionsByRef.values().stream().filter(m -> m.getId().equals(missionId))
                .map(Mission::getReference).findFirst().orElse("—");
    }

    public void navigate(String tabId) {
        String page = PAGES.get(tabId);
        if (page == null) {
            return;
        }
        Navigator.ouvrir(page);
    }

    public void toast(String message) {
        Platform.runLater(() -> {
            try {
                Label label = new Label(message);
                label.setWrapText(true);
                label.setStyle("-fx-background-color:#172033; -fx-text-fill:white; -fx-padding:10 14; "
                        + "-fx-background-radius:8; -fx-font-size:12px;");
                StackPane pane = new StackPane(label);
                pane.setStyle("-fx-padding:8;");
                Stage stage = new Stage(StageStyle.TRANSPARENT);
                stage.setScene(new Scene(pane, Color.TRANSPARENT));
                stage.setResizable(false);
                Window owner = Window.getWindows().stream().filter(Window::isShowing).findFirst().orElse(null);
                if (owner != null) {
                    stage.initOwner(owner);
                    stage.setX(owner.getX() + owner.getWidth() - 380);
                    stage.setY(owner.getY() + owner.getHeight() - 130);
                }
                stage.show();
                PauseTransition timer = new PauseTransition(Duration.seconds(3.5));
                timer.setOnFinished(e -> stage.close());
                timer.play();
            } catch (RuntimeException ex) {
                Dialogues.info("Espace chauffeur", message);
            }
        });
    }

    public void openExpenseModal() { openModal("/ma/translogix/fxml/chauffeur/modals/ExpenseModal.fxml"); }

    private void openModal(String ressource) {
        try {
            closeModal();
            Parent contenu = FXMLLoader.load(getClass().getResource(ressource));
            modalStage = new Stage();
            modalStage.initModality(Modality.APPLICATION_MODAL);
            modalStage.setTitle("Espace Chauffeur | TransLogix");
            Scene scene = new Scene(contenu);
            // A modal is its own window: it needs the driver stylesheet (the zip shell used to provide it).
            scene.getStylesheets().add(getClass().getResource("/ma/translogix/css/translogix.css").toExternalForm());
            modalStage.setScene(scene);
            modalStage.setResizable(false);
            modalStage.show();
        } catch (IOException | RuntimeException e) {
            closeModal();
            Dialogues.erreur("Impossible d'ouvrir " + ressource + "\n" + MessagesErreur.pourUtilisateur(e));
        }
    }

    public void closeModal() {
        if (modalStage != null) {
            modalStage.close();
            modalStage = null;
        }
    }



    // ------------------------------------------------------------------ helpers

    private static String libelleStatut(StatutMission s) {
        return switch (s) {
            case PLANIFIEE -> "Planifié";
            case EN_COURS -> "En cours";
            case LIVREE, FACTUREE -> "Terminé";
            case ANNULEE -> "Annulée";
        };
    }

    /** Same colours as the other spaces: planned blue, in progress amber, done green. */
    private static String classeStatut(StatutMission s) {
        return switch (s) {
            case PLANIFIEE -> "blue";
            case EN_COURS -> "amber";
            case LIVREE, FACTUREE -> "green";
            case ANNULEE -> "gray";
        };
    }

    private static int progressionInitial(StatutMission s) {
        return switch (s) {
            case EN_COURS -> 3;
            case LIVREE, FACTUREE -> STEP_LABELS.length;
            default -> 0;
        };
    }

    private static String[] instructions(Mission m, Client client, Vehicule vehicule) {
        List<String> liste = new ArrayList<>();
        if (m.getCargaison() != null && !m.getCargaison().isBlank()) {
            liste.add("Cargaison : " + m.getCargaison()
                    + (m.getPoidsTonnes() == null ? "" : " (" + m.getPoidsTonnes() + " T)."));
        }
        liste.add("Client : " + (client == null ? "—" : client.getNom()) + ". Présenter la lettre de voiture signée.");
        if (vehicule != null) {
            liste.add("Véhicule affecté : " + nvl(vehicule.getMarque()) + " " + nvl(vehicule.getModele())
                    + " (" + vehicule.getMatricule() + ").");
        }
        liste.add("Respecter les temps de conduite et de repos.");
        return liste.toArray(new String[0]);
    }

    private static String nvl(String s) { return s == null ? "" : s; }

    private static void loadFont(String path) {
        try (InputStream in = EspaceChauffeurUi.class.getResourceAsStream(path)) {
            if (in != null) {
                Font.loadFont(in, 16);
            }
        } catch (IOException ignored) {
            // The UI still works without the icon font.
        }
    }
}
