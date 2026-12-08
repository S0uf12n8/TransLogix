package ma.translogix.controller.admin;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import ma.translogix.model.Employe;
import ma.translogix.model.Role;
import ma.translogix.model.Utilisateur;
import ma.translogix.util.Formats;

/** Read-only details of one account. The data is read by UtilisateursController through the services. */
public class UtilisateurFicheController {

    private static final DateTimeFormatter DATE_HEURE = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm");

    @FXML private Label titre;
    @FXML private Label description;
    @FXML private Label role;
    @FXML private Label statut;
    @FXML private Label email;
    @FXML private Label derniereConnexion;
    @FXML private Label employe;
    @FXML private Label dateEmbauche;

    public void preparer(Utilisateur u, Optional<Employe> fiche, Optional<LocalDateTime> connexion) {
        titre.setText(u.getNomComplet());
        description.setText(u.getRole() == Role.GERANT
                ? "Compte du Gérant : il ne peut être ni supprimé, ni désactivé, ni changer de rôle."
                : "Informations du compte et de la fiche RH liée.");
        role.setText("● " + u.getRole().getLibelle());
        role.getStyleClass().add(u.getRole() == Role.GERANT ? "badge-orange" : "badge-blue");
        statut.setText(u.isActif() ? "● Actif" : "● Inactif");
        statut.getStyleClass().add(u.isActif() ? "badge-green" : "badge-gray");
        email.setText(u.getEmail());
        derniereConnexion.setText(connexion.map(DATE_HEURE::format).orElse("Jamais connecté"));
        employe.setText(fiche
                .map(e -> e.getMatricule() + " · " + e.getPoste().getLibelle() + (e.isActif() ? "" : " (inactif)"))
                .orElse("Aucune fiche employé liée à ce compte"));
        dateEmbauche.setText(fiche.map(e -> Formats.date(e.getDateEmbauche())).orElse("—"));
    }

    public String titre() {
        return titre.getText();
    }
}
