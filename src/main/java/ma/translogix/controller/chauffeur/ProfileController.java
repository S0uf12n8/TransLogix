package ma.translogix.controller.chauffeur;

import java.time.format.DateTimeFormatter;
import java.util.Locale;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.text.Text;
import ma.translogix.controller.common.Dialogues;
import ma.translogix.model.Employe;

/** Mon profil : informations personnelles du chauffeur connecté. */
public class ProfileController {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.FRENCH);

    @FXML private Label avatarInitials, driverNameLabel, cinLabel, cnssLabel;
    @FXML private Text hireDateText, contractText, depotText;

    @FXML
    private void initialize() {
        EspaceChauffeurUi ctx = EspaceChauffeurUi.get();
        Employe chauffeur = ctx.chauffeur();
        if (chauffeur == null) {
            avatarInitials.setText("—");
            driverNameLabel.setText("—");
            cinLabel.setText("CIN : —");
            cnssLabel.setText("CNSS : —");
            hireDateText.setText(" —");
            contractText.setText(" —");
            depotText.setText(" —");
            return;
        }

        avatarInitials.setText(initiales(chauffeur));
        driverNameLabel.setText(nvl(chauffeur.getNomComplet()));
        cinLabel.setText("CIN : " + nvl(chauffeur.getCin()));
        cnssLabel.setText("CNSS : " + nvl(chauffeur.getCnss()));
        hireDateText.setText(chauffeur.getDateEmbauche() == null
                ? " —" : " " + DATE.format(chauffeur.getDateEmbauche()));

        String contrat = "—";
        if (chauffeur.getTypeContrat() != null) {
            contrat = chauffeur.getTypeContrat().getLibelle();
            if (contrat == null || contrat.isBlank()) contrat = chauffeur.getTypeContrat().toString();
        }
        contractText.setText(" " + contrat);
        depotText.setText(" —"); // Employe n'a pas de dépôt de rattachement
    }

    @FXML private void requestAttestation() {
        Employe chauffeur = EspaceChauffeurUi.get().chauffeur();
        String nom = chauffeur == null ? "—" : nvl(chauffeur.getNomComplet());
        Dialogues.info("Attestation de travail",
                "Votre demande a été transmise aux RH pour " + nom + ".");
    }

    private static String nvl(String s) { return s == null || s.isBlank() ? "—" : s; }

    private static String initiales(Employe e) {
        String prenom = e.getPrenom() == null ? "" : e.getPrenom().trim();
        String nom = e.getNom() == null ? "" : e.getNom().trim();
        String initiales = (prenom.isEmpty() ? "" : prenom.substring(0, 1))
                + (nom.isEmpty() ? "" : nom.substring(0, 1));
        return initiales.isEmpty() ? "—" : initiales.toUpperCase(Locale.FRENCH);
    }
}
