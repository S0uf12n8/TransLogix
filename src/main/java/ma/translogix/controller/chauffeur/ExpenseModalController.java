package ma.translogix.controller.chauffeur;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextField;
import ma.translogix.controller.common.Dialogues;
import ma.translogix.model.Depense;
import ma.translogix.model.Mission;
import ma.translogix.model.TypeDepense;
import ma.translogix.util.Formats;
import ma.translogix.util.MessagesErreur;

/**
 * Fenêtre « Saisir un Bon / Reçu ». Le reçu est enregistré par DepenseService, daté du jour, « En attente » :
 * le comptable le voit dans « Valider dépenses » et le valide ou le refuse.
 */
public class ExpenseModalController {
    @FXML private ComboBox<String> tripRef, type;
    @FXML private TextField station, amount, liters;

    /** Missions proposées, dans l'ordre de la liste déroulante. */
    private List<Mission> missions = List.of();

    @FXML
    private void initialize() {
        EspaceChauffeurUi ctx = EspaceChauffeurUi.get();
        try {
            missions = ctx.missionsPourRecu();
        } catch (RuntimeException e) {
            Dialogues.erreur(MessagesErreur.pourUtilisateur(e));
        }
        tripRef.setItems(FXCollections.observableArrayList(missions.stream()
                .map(m -> m.getReference() + " · " + m.getVilleDepart() + " → " + m.getVilleArrivee())
                .toList()));
        tripRef.setPromptText(missions.isEmpty() ? "Aucune mission démarrée" : "Choisissez la mission");
        type.setItems(FXCollections.observableArrayList(
                Arrays.stream(TypeDepense.values()).map(TypeDepense::getLibelle).toList()));
        if (!missions.isEmpty()) {
            tripRef.getSelectionModel().selectFirst();
        }
        type.getSelectionModel().selectFirst();
        // Les litres ne concernent que le carburant (règle de DepenseService).
        type.getSelectionModel().selectedIndexProperty().addListener((o, a, b) -> majLitres());
        majLitres();
        Ui.numberOnly(amount);
        Ui.numberOnly(liters);
    }

    private TypeDepense typeChoisi() {
        return TypeDepense.values()[type.getSelectionModel().getSelectedIndex()];
    }

    private void majLitres() {
        boolean carburant = typeChoisi() == TypeDepense.CARBURANT;
        liters.setDisable(!carburant);
        if (!carburant) {
            liters.clear();
        }
    }

    @FXML
    private void submit() {
        int mission = tripRef.getSelectionModel().getSelectedIndex();
        if (mission < 0) { Ui.invalid(tripRef, "Sélectionnez une mission démarrée."); return; }
        if (!Ui.requireText(station) || !Ui.requireText(amount)) return;
        BigDecimal montant = nombre(amount);
        if (montant == null) return;
        BigDecimal litres = null;
        if (!liters.isDisabled() && liters.getText() != null && !liters.getText().isBlank()) {
            litres = nombre(liters);
            if (litres == null) return;
        }
        EspaceChauffeurUi ctx = EspaceChauffeurUi.get();
        try {
            Depense depense = ctx.soumettreRecu(missions.get(mission).getId(), typeChoisi(), station.getText(),
                    montant, litres);
            ctx.toast("Reçu de " + Formats.mad(depense.getMontant()) + " transmis pour validation comptable.");
            ctx.closeModal();
        } catch (RuntimeException e) {
            Dialogues.erreur(MessagesErreur.pourUtilisateur(e));
        }
    }

    /** « 1500 » ou « 1500.50 » ; null (et bulle d'erreur) si la saisie n'est pas un nombre. */
    private static BigDecimal nombre(TextField champ) {
        try {
            return new BigDecimal(champ.getText().trim());
        } catch (NumberFormatException e) {
            Ui.invalid(champ, "Veuillez saisir une valeur valide.");
            return null;
        }
    }

    @FXML private void close() { EspaceChauffeurUi.get().closeModal(); }
}
