package ma.translogix.controller.rh;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import ma.translogix.AppContext;
import ma.translogix.controller.common.Dialogues;
import ma.translogix.model.DemandeConge;
import ma.translogix.model.Employe;
import ma.translogix.model.StatutConge;
import ma.translogix.service.CongeService;
import ma.translogix.util.Formats;
import ma.translogix.util.ValidationException;

/**
 * "Congés & Absences": the table and the counters come from CongeService. Every action goes through the
 * service; the Gérant sees the page read-only.
 *
 * <p>The "Demandes Récentes" section is a single {@link GridPane}: the header row and every data row
 * are children of the same grid, so a column has one x for all rows. The header text and the cell
 * content both start at the same left padding, which keeps each value strictly under its header
 * (a TableView snaps its header and its body separately and can drift by one physical pixel).</p>
 */
public class CongesController {

    private static final String[] ENTETES = {"EMPLOYÉ", "TYPE", "PÉRIODE", "JOURS", "STATUT", "ACTION"};

    /** Header cell: pale background, thin bottom rule. */
    private static final String STYLE_ENTETE = "-fx-padding: 10 10 10 10; -fx-background-color: #f8fafc; "
            + "-fx-border-color: transparent transparent #e2e8f0 transparent; -fx-border-width: 0 0 1 0;";
    /** Data cell: same left padding as the header, thin bottom rule. */
    private static final String STYLE_CELLULE = "-fx-padding: 12 10 12 10; "
            + "-fx-border-color: transparent transparent #eef2f7 transparent; -fx-border-width: 0 0 1 0;";
    private static final String STYLE_TEXTE_ENTETE =
            "-fx-text-fill: #64748b; -fx-font-size: 10px; -fx-font-weight: bold;";

    @FXML private GridPane grilleDemandes;
    @FXML private Label totalAttente;
    @FXML private Label totalApprouves;
    @FXML private Label totalRefuses;
    @FXML private Button nouvelleDemande;

    private Map<Long, Employe> employesParId = Map.of();

    @FXML
    private void initialize() {
        if (RhUi.lectureSeule()) {
            RhUi.masquer(nouvelleDemande);
        }
        rafraichir();
    }

    @FXML
    private void nouvelleDemande() {
        if (RhUi.<CongeFormulaireController>ouvrirFormulaire(grilleDemandes, CongeFormulaireController.FXML, f -> { })) {
            rafraichir();
        }
    }

    private void traiter(DemandeConge demande, boolean accorder) {
        String verbe = accorder ? "accorder" : "refuser";
        if (!Dialogues.confirmer("Décision sur une demande de congé",
                "Voulez-vous " + verbe + " la demande de " + nom(demande) + " ?")) {
            return;
        }
        try {
            if (accorder) {
                AppContext.congeService().approuver(demande.getId());
            } else {
                AppContext.congeService().refuser(demande.getId());
            }
            rafraichir();
        } catch (ValidationException e) {
            Dialogues.erreur(e.getMessage());
        }
    }

    private void rafraichir() {
        employesParId = AppContext.employeService().lister().stream()
                .collect(Collectors.toMap(Employe::getId, Function.identity(), (a, b) -> a));

        grilleDemandes.getChildren().clear();
        int ligne = 0;
        ajouterEntete(ligne++);

        List<DemandeConge> demandes = AppContext.congeService().lister();
        if (demandes.isEmpty()) {
            ajouterVide(ligne);
        } else {
            for (DemandeConge demande : demandes) {
                ajouterLigne(ligne++, demande);
            }
        }

        CongeService.Compteurs compteurs = AppContext.congeService().compteurs();
        totalAttente.setText(String.valueOf(compteurs.enAttente()));
        totalApprouves.setText(String.valueOf(compteurs.approuves()));
        totalRefuses.setText(String.valueOf(compteurs.refuses()));
    }

    private void ajouterEntete(int ligne) {
        for (int colonne = 0; colonne < ENTETES.length; colonne++) {
            Label titre = new Label(ENTETES[colonne]);
            titre.setStyle(STYLE_TEXTE_ENTETE);
            grilleDemandes.add(cellule(titre, STYLE_ENTETE, Pos.CENTER_LEFT), colonne, ligne);
        }
    }

    private void ajouterVide(int ligne) {
        Label vide = new Label("Aucune demande de congé enregistrée.");
        vide.getStyleClass().add("empty-placeholder");
        grilleDemandes.add(cellule(vide, STYLE_CELLULE, Pos.CENTER), 0, ligne, ENTETES.length, 1);
    }

    private void ajouterLigne(int ligne, DemandeConge demande) {
        Label nom = new Label(nom(demande));
        nom.getStyleClass().add("cell-strong");
        Label matricule = new Label(matricule(demande));
        matricule.getStyleClass().add("cell-sub");
        grilleDemandes.add(cellule(new VBox(2, nom, matricule), STYLE_CELLULE, Pos.CENTER_LEFT), 0, ligne);

        grilleDemandes.add(cellule(texte(demande.getType().getLibelle()), STYLE_CELLULE, Pos.CENTER_LEFT), 1, ligne);
        grilleDemandes.add(cellule(texte(periode(demande)), STYLE_CELLULE, Pos.CENTER_LEFT), 2, ligne);
        grilleDemandes.add(cellule(texte(String.valueOf(demande.getNbJours())), STYLE_CELLULE, Pos.CENTER_LEFT), 3, ligne);

        Label badge = new Label("● " + demande.getStatut().getLibelle());
        badge.setMinWidth(Region.USE_PREF_SIZE);
        badge.getStyleClass().add(classeStatut(demande.getStatut().getLibelle()));
        grilleDemandes.add(cellule(badge, STYLE_CELLULE, Pos.CENTER_LEFT), 4, ligne);

        grilleDemandes.add(cellule(actions(demande), STYLE_CELLULE, Pos.CENTER_LEFT), 5, ligne);
    }

    private Node actions(DemandeConge demande) {
        if (demande.getStatut() != StatutConge.EN_ATTENTE || RhUi.lectureSeule()) {
            return new Region();
        }
        Button accorder = bouton("Accorder", "link-orange");
        Button refuser = bouton("Refuser", "link-red");
        accorder.setOnAction(e -> traiter(demande, true));
        refuser.setOnAction(e -> traiter(demande, false));
        HBox boutons = new HBox(6, accorder, refuser);
        boutons.setAlignment(Pos.CENTER_LEFT);
        return boutons;
    }

    private static Button bouton(String texte, String styleClass) {
        Button bouton = new Button(texte);
        bouton.getStyleClass().add(styleClass);
        bouton.setMinWidth(Region.USE_PREF_SIZE);
        // The link style has a 6px inner left padding: remove it so the label starts exactly on the
        // column's left edge, under the A of ACTION.
        bouton.setStyle("-fx-padding: 2 6 2 0;");
        return bouton;
    }

    /** One grid cell: a StackPane whose content is pinned to the column's left edge. */
    private static StackPane cellule(Node contenu, String style, Pos alignement) {
        StackPane cellule = new StackPane(contenu);
        cellule.setStyle(style);
        cellule.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        StackPane.setAlignment(contenu, alignement);
        return cellule;
    }

    private static Label texte(String valeur) {
        Label label = new Label(valeur);
        label.getStyleClass().add("cell-normal");
        return label;
    }

    private String nom(DemandeConge demande) {
        Employe employe = employesParId.get(demande.getEmployeId());
        return employe == null ? "Employé supprimé" : employe.getNomComplet();
    }

    private String matricule(DemandeConge demande) {
        Employe employe = employesParId.get(demande.getEmployeId());
        return employe == null ? "—" : employe.getMatricule();
    }

    private static String periode(DemandeConge demande) {
        return Formats.date(demande.getDateDebut()) + " → " + Formats.date(demande.getDateFin());
    }

    private static String classeStatut(String libelle) {
        for (StatutConge statut : StatutConge.values()) {
            if (statut.getLibelle().equals(libelle)) {
                return switch (statut) {
                    case EN_ATTENTE -> "badge-amber";
                    case APPROUVE -> "badge-green";
                    case REFUSE -> "badge-red";
                };
            }
        }
        return "badge-gray";
    }
}
