package ma.translogix.controller.chauffeur;

import java.util.Arrays;
import java.util.List;

import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import ma.translogix.controller.common.Dialogues;
import ma.translogix.model.GraviteIncident;
import ma.translogix.model.Incident;
import ma.translogix.model.Mission;
import ma.translogix.model.TypeIncident;
import ma.translogix.util.MessagesErreur;

/**
 * Fenêtre « Signaler un Incident sur la Route ». L'incident est enregistré par IncidentService, comme ceux
 * du dispatching : il apparaît aussitôt dans la page Incidents du dispatcher, qui le clôture.
 */
public class IncidentModalController {
    @FXML private ComboBox<String> tripRef, incidentType, severity;
    @FXML private TextField locationField;
    @FXML private TextArea details;

    /** Missions proposées, dans l'ordre de la liste déroulante. */
    private List<Mission> missions = List.of();

    @FXML
    private void initialize() {
        EspaceChauffeurUi ctx = EspaceChauffeurUi.get();
        try {
            missions = ctx.missionsPourIncident();
        } catch (RuntimeException e) {
            Dialogues.erreur(MessagesErreur.pourUtilisateur(e));
        }
        tripRef.setItems(FXCollections.observableArrayList(missions.stream()
                .map(m -> m.getReference() + " · " + m.getVilleDepart() + " → " + m.getVilleArrivee())
                .toList()));
        tripRef.setPromptText(missions.isEmpty() ? "Aucune mission planifiée ou en cours" : "Choisissez la mission");
        incidentType.setItems(FXCollections.observableArrayList(
                Arrays.stream(TypeIncident.values()).map(TypeIncident::getLibelle).toList()));
        severity.setItems(FXCollections.observableArrayList(
                Arrays.stream(GraviteIncident.values()).map(GraviteIncident::getLibelle).toList()));
        // La mission ouverte dans l'espace chauffeur d'abord, sinon la première.
        int choisie = 0;
        for (int i = 0; i < missions.size(); i++) {
            if (missions.get(i).getReference().equals(ctx.selectedMissionRef)) {
                choisie = i;
            }
        }
        if (!missions.isEmpty()) {
            tripRef.getSelectionModel().select(choisie);
        }
        incidentType.getSelectionModel().selectFirst();
        severity.getSelectionModel().selectFirst();
    }

    @FXML
    private void submit() {
        int mission = tripRef.getSelectionModel().getSelectedIndex();
        if (mission < 0) { Ui.invalid(tripRef, "Sélectionnez une mission planifiée ou en cours."); return; }
        if (!Ui.requireText(locationField)) return;
        if (details.getText() == null || details.getText().isBlank()) {
            Ui.invalid(details, "Veuillez renseigner ce champ.");
            return;
        }
        if (!Dialogues.confirmer("Signaler un incident",
                "Transmettre ce signalement en urgence au dispatching ?")) return;
        TypeIncident type = TypeIncident.values()[incidentType.getSelectionModel().getSelectedIndex()];
        GraviteIncident gravite = GraviteIncident.values()[severity.getSelectionModel().getSelectedIndex()];
        EspaceChauffeurUi ctx = EspaceChauffeurUi.get();
        try {
            Incident incident = ctx.signalerIncident(missions.get(mission).getId(), type, gravite,
                    details.getText(), locationField.getText());
            ctx.toast("Incident " + incident.getReference() + " (gravité : " + gravite.getLibelle()
                    + ") transmis au dispatching. Restez à l'écoute.");
            ctx.closeModal();
        } catch (RuntimeException e) {
            Dialogues.erreur(MessagesErreur.pourUtilisateur(e));
        }
    }

    @FXML private void close() { EspaceChauffeurUi.get().closeModal(); }
}
