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
import ma.translogix.controller.chauffeur.Rows.IncidentRow;
import ma.translogix.controller.common.Dialogues;
import ma.translogix.model.Client;
import ma.translogix.model.Depense;
import ma.translogix.model.DocumentConformite;
import ma.translogix.model.Employe;
import ma.translogix.model.GraviteIncident;
import ma.translogix.model.Incident;
import ma.translogix.model.Mission;
import ma.translogix.model.StatutConformite;
import ma.translogix.model.StatutDepense;
import ma.translogix.model.StatutIncident;
import ma.translogix.model.StatutMission;
import ma.translogix.model.TypeDepense;
import ma.translogix.model.TypeIncident;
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
 * Bridge between the 12 driver FXML sections and the main TransLogix application.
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
            Map.entry("driver-incidents", "chauffeur/incidents.fxml"),
            Map.entry("driver-notifications", "chauffeur/notifications.fxml"),
            Map.entry("driver-mission-detail", "chauffeur/mission-detail.fxml"),
            Map.entry("driver-pod", "chauffeur/pod.fxml"),
            Map.entry("driver-inspection", "chauffeur/inspection.fxml"),
            Map.entry("driver-chat", "chauffeur/chat.fxml"),
            Map.entry("driver-exceptional", "chauffeur/exceptional.fxml"),
            Map.entry("driver-history", "chauffeur/history.fxml"));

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
    public final ObservableList<Notification> notifications = FXCollections.observableArrayList();
    public final Map<String, MissionData> missionData = new LinkedHashMap<>();
    /** Receipts and incidents have no service in the main app yet: they stay session-local. */
    public final ObservableList<ExpenseRow> expenseRows = FXCollections.observableArrayList();
    public final ObservableList<IncidentRow> incidentRows = FXCollections.observableArrayList();

    /** Mission ref currently shown by the detail / POD screens. */
    public String selectedMissionRef;

    private final Map<String, int[]> progression = new LinkedHashMap<>();
    private final Map<String, Mission> missionsByRef = new LinkedHashMap<>();
    private final Map<Long, Client> clientsParId = new HashMap<>();
    private final Map<Long, Vehicule> vehiculesParId = new HashMap<>();
    private Long loadedForUserId;
    private boolean charge;
    private Employe chauffeur;
    private List<DocumentConformite> documents = List.of();
    private String erreur;
    private String erreurDocuments;
    private int notifSeq = 1000;

    // Registered page controllers (the shell loads each page once per visit).
    private ExpensesController expenses;
    private IncidentsController incidents;
    /** KPI row of the receipts page, computed with the receipts read by the last chargerDeclarations(). */
    private SyntheseRecus syntheseRecus = SyntheseRecus.VIDE;
    private MissionDetailController missionDetail;
    private ChatController chat;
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

    /** Compliance documents of the logged-in driver, read once per reload. */
    public List<DocumentConformite> documents() {
        assureCharge();
        return documents;
    }

    /** French message explaining why the driver data could not be loaded, if any. */
    public String erreur() {
        assureCharge();
        return erreur;
    }

    /** French message explaining why the compliance documents could not be loaded, if any. */
    public String erreurDocuments() {
        assureCharge();
        return erreurDocuments;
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

    private List<DocumentConformite> fetchDocuments() {
        if (chauffeur == null || chauffeur.getId() == null) {
            return List.of();
        }
        try {
            return List.copyOf(ma.translogix.AppContext.conformiteService().documentsDe(chauffeur.getId()));
        } catch (RuntimeException e) {
            // Shown on the profile screen only: missions may still be perfectly readable.
            erreurDocuments = MessagesErreur.pourUtilisateur(e);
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

    /** Re-read missions, clients, vehicles and compliance from the main services. */
    public void reload() {
        loadedForUserId = currentUserId();
        charge = true;
        erreur = null;
        erreurDocuments = null;
        chauffeur = fetchChauffeur();
        List<Mission> missions = fetchMissions();
        documents = fetchDocuments();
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
        rebuildNotifications(missions);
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
        rebuildNotifications(List.copyOf(missionsByRef.values()));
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
    public void register(IncidentsController c) { this.incidents = c; }
    public void register(MissionDetailController c) { this.missionDetail = c; }
    public void register(ChatController c) { this.chat = c; }

    public ExpensesController expenses() { return expenses; }
    public IncidentsController incidents() { return incidents; }

    // ------------------------------------------------------------------ incidents and receipts (saved)

    /** Planned or running missions of this driver, for the incident form. */
    public List<Mission> missionsPourIncident() {
        return declarations().missionsPourIncident();
    }

    /** Started missions of this driver, for the receipt form. */
    public List<Mission> missionsPourRecu() {
        return declarations().missionsPourRecu();
    }

    /** Saves the incident through IncidentService (the dispatcher sees it at once), then re-reads the list. */
    public Incident signalerIncident(Long missionId, TypeIncident type, GraviteIncident gravite, String description,
                                     String localisation) {
        Incident incident = declarations().signalerIncident(missionId, type, gravite, description, localisation);
        chargerDeclarations();
        addNotification("alert", "Signalement transmis", incident.getReference() + " · " + type.getLibelle()
                + " · gravité " + gravite.getLibelle() + ". Le dispatching le voit dans ses incidents.", null, null, null);
        return incident;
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

    /** The driver's incidents and receipts as the dispatcher and the accountant see them (statuses included). */
    private void chargerDeclarations() {
        if (chauffeur == null) {
            syntheseRecus = SyntheseRecus.VIDE;
            incidentRows.clear();
            expenseRows.clear();
            return;
        }
        try {
            incidentRows.setAll(declarations().mesIncidents().stream().map(this::ligneIncident).toList());
            List<Depense> recus = declarations().mesRecus();
            syntheseRecus = declarations().synthese(recus); // before setAll: the receipts page refreshes on change
            expenseRows.setAll(recus.stream().map(this::ligneRecu).toList());
        } catch (RuntimeException e) {
            setErreur(e);
        }
    }

    private IncidentRow ligneIncident(Incident i) {
        String gravite = switch (i.getGravite()) {
            case FAIBLE -> "green";
            case MOYENNE -> "amber";
            case URGENTE -> "red";
        };
        return new IncidentRow(i.getReference(), referenceMission(i.getMissionId()), i.getType().getLibelle(),
                i.getGravite().getLibelle(), gravite, i.getLocalisation(), i.getDescription(),
                i.getStatut().getLibelle(), i.getStatut() == StatutIncident.RESOLU ? "green" : "amber");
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
    public void openIncidentModal() { openModal("/ma/translogix/fxml/chauffeur/modals/IncidentModal.fxml"); }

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

    public void scrollChat() {
        if (chat != null) {
            chat.scrollChat();
        }
    }

    public void openMissionDetail(String ref) {
        if (ref == null || !missionData.containsKey(ref)) {
            toast("Détail non disponible pour cette mission.");
            return;
        }
        selectedMissionRef = ref;
        if (missionDetail != null) {
            missionDetail.renderMissionDetail(ref);
        }
        navigate("driver-mission-detail");
    }

    // ------------------------------------------------------------------ notifications

    public void addNotification(String type, String title, String text, String actionLabel, String ref, String tab) {
        notifications.add(0, new Notification(++notifSeq, type, title, text, "À l'instant", false,
                actionLabel, ref, tab));
    }

    /** The shell has no unread badge for the driver menu yet: nothing to update. */
    public void updateNotifBadges(int unread) {
        // kept so NotificationsController needs no change
    }

    private void rebuildNotifications(List<Mission> missions) {
        List<Notification> serviceNotifs = new ArrayList<>();
        int serviceSeq = 1; // ids below 1000: session notifications use 1001+ and survive a reload
        for (Mission m : missions) {
            String ref = m.getReference();
            if (m.getStatut() == StatutMission.EN_COURS) {
                serviceNotifs.add(new Notification(serviceSeq++, "mission", "Mission en cours",
                        ref + " · " + m.getItineraire() + " · " + clientName(m) + ".", "En cours", false,
                        "Voir la mission", ref, null));
            } else if (m.getStatut() == StatutMission.PLANIFIEE) {
                serviceNotifs.add(new Notification(serviceSeq++, "instruction", "Nouvelle mission assignée",
                        ref + " · " + m.getItineraire() + ". Consultez la fiche et confirmez la prise en compte.",
                        "À venir", false, "Voir la mission", ref, null));
            } else if (m.getStatut() == StatutMission.LIVREE || m.getStatut() == StatutMission.FACTUREE) {
                serviceNotifs.add(new Notification(serviceSeq++, "mission", "Livraison enregistrée",
                        ref + " · " + m.getItineraire() + ".", "Terminé", true,
                        "Voir la mission", ref, null));
            }
        }
        for (DocumentConformite d : documents) {
            try {
                StatutConformite statut = ma.translogix.AppContext.conformiteService().statut(d);
                if (statut == StatutConformite.VALIDE) {
                    continue;
                }
                serviceNotifs.add(new Notification(serviceSeq++, "alert", "Document à renouveler",
                        (d.getType() == null ? "Document" : d.getType().getLibelle()) + " · " + statut
                                + (d.getDateExpiration() == null ? "" : " · échéance " + DATE.format(d.getDateExpiration())),
                        "Conformité", false, "Voir mes documents", null, "driver-profile"));
            } catch (RuntimeException ignored) {
                // Document without a usable expiry date: skip only this notification.
            }
        }
        List<Notification> session = notifications.stream().filter(n -> n.id > 1000).toList();
        notifications.setAll(serviceNotifs);
        notifications.addAll(0, session);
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

    private static String classeStatut(StatutMission s) {
        return switch (s) {
            case PLANIFIEE -> "amber";
            case EN_COURS -> "blue";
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
        liste.add("Respecter les temps de conduite et de repos, et signaler tout incident au Dispatching.");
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
