package ma.translogix.controller.comptable;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.print.PageLayout;
import javafx.print.PageOrientation;
import javafx.print.Paper;
import javafx.print.Printer;
import javafx.print.PrinterJob;
import javafx.scene.Group;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import ma.translogix.controller.common.Dialogues;
import ma.translogix.model.Client;
import ma.translogix.model.Facture;
import ma.translogix.model.Mission;
import ma.translogix.model.Paiement;
import ma.translogix.model.StatutFacture;
import ma.translogix.service.FactureService.DocumentFacture;
import ma.translogix.util.Entreprise;
import ma.translogix.util.Formats;

/**
 * One invoice as an A4 page (mockup: viewInv in translogix-comptabilite.html): letterhead, client, mission,
 * amounts with 14 % VAT, total in words, payments. Shown first in a preview window, then printed; for a PDF,
 * choose the "Microsoft Print to PDF" printer.
 */
public final class ImpressionFacture {

    private static final String ORANGE = "#ea580c";
    private static final String ENCRE = "#172033";
    private static final String GRIS = "#64748b";
    private static final String TRAIT = "#e2e8f0";
    private static final DateTimeFormatter DATE_HEURE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    /** A4 portrait printable area with default margins, in points: used for the preview. */
    private static final double LARGEUR_APERCU = 523;
    private static final double HAUTEUR_APERCU = 770;

    private ImpressionFacture() {
    }

    /** Preview window with "Imprimer / PDF" and "Fermer". */
    public static void apercu(DocumentFacture document, Window fenetre) {
        Region page = page(document, Entreprise.chargee(), LARGEUR_APERCU, HAUTEUR_APERCU);
        StackPane feuille = new StackPane(page);
        feuille.setPadding(new Insets(28));
        feuille.setStyle("-fx-background-color: white; -fx-effect: dropshadow(gaussian, rgba(15,23,42,0.18), 18, 0, 0, 4);");
        StackPane fond = new StackPane(feuille);
        fond.setPadding(new Insets(20));
        fond.setStyle("-fx-background-color: #eef2f7;");
        ScrollPane defilement = new ScrollPane(fond);
        defilement.setFitToWidth(true);
        defilement.setPrefViewportWidth(LARGEUR_APERCU + 100);
        defilement.setPrefViewportHeight(620);

        ButtonType imprimer = new ButtonType("Imprimer / PDF", ButtonBar.ButtonData.OK_DONE);
        ButtonType fermer = new ButtonType("Fermer", ButtonBar.ButtonData.CANCEL_CLOSE);
        Dialog<ButtonType> dialogue = new Dialog<>();
        dialogue.setTitle("Facture " + document.facture().getNumero());
        dialogue.getDialogPane().setContent(defilement);
        dialogue.getDialogPane().getButtonTypes().setAll(fermer, imprimer);
        dialogue.getDialogPane().lookupButton(imprimer).getStyleClass().add("btn-primary");
        dialogue.getDialogPane().lookupButton(fermer).getStyleClass().add("btn-secondary");
        dialogue.getDialogPane().getStylesheets().add(
                ImpressionFacture.class.getResource("/ma/translogix/css/app.css").toExternalForm());
        if (fenetre != null) {
            dialogue.initOwner(fenetre);
        }
        if (dialogue.showAndWait().orElse(fermer) == imprimer) {
            imprimer(document, fenetre);
        }
    }

    /** Opens the print dialog (A4 portrait), then prints the invoice on one page. */
    public static void imprimer(DocumentFacture document, Window fenetre) {
        PrinterJob job = PrinterJob.createPrinterJob();
        if (job == null) {
            Dialogues.erreur("Aucune imprimante n'est disponible sur ce poste "
                    + "(même « Microsoft Print to PDF » est absente).");
            return;
        }
        Printer imprimante = job.getPrinter();
        job.getJobSettings().setPageLayout(imprimante.createPageLayout(Paper.A4, PageOrientation.PORTRAIT,
                Printer.MarginType.DEFAULT));
        job.getJobSettings().setJobName("Facture " + document.facture().getNumero());
        if (!job.showPrintDialog(fenetre)) {
            return; // cancelled
        }
        PageLayout format = job.getJobSettings().getPageLayout();
        Region page = page(document, Entreprise.chargee(), format.getPrintableWidth(), format.getPrintableHeight());
        new Group(page); // lays the page out outside any window
        page.applyCss();
        page.layout();
        if (job.printPage(format, page)) {
            job.endJob();
        } else {
            job.cancelJob();
            Dialogues.erreur("L'impression a échoué. Vérifiez l'imprimante puis réessayez.");
        }
    }

    /** The invoice laid out for a printable area of largeur x hauteur points. */
    public static Region page(DocumentFacture d, Entreprise entreprise, double largeur, double hauteur) {
        Facture f = d.facture();
        VBox page = new VBox(16);
        page.setStyle("-fx-background-color: white;");
        Region vide = new Region();
        VBox.setVgrow(vide, Priority.ALWAYS);
        page.getChildren().addAll(entete(f, entreprise), trait(ORANGE, 2), parties(d), lignes(d),
                totaux(d), arretee(d), reglements(d), vide, pied(entreprise));
        page.setMinSize(largeur, hauteur);
        page.setPrefSize(largeur, hauteur);
        page.setMaxSize(largeur, hauteur);
        return page;
    }

    // ------------------------------------------------------------------ blocks

    private static HBox entete(Facture f, Entreprise e) {
        ImageView logo = new ImageView(new Image(
                ImpressionFacture.class.getResourceAsStream("/ma/translogix/images/translogix-logo.png")));
        logo.setFitWidth(46);
        logo.setFitHeight(46);
        logo.setPreserveRatio(true);
        VBox societe = new VBox(2, texte(e.nom(), 15, true, ENCRE));
        ajouterSiRempli(societe, e.activite(), 8.5, GRIS);
        ajouterSiRempli(societe, e.adresse(), 8.5, GRIS);
        ajouterSiRempli(societe, e.contact(), 8.5, GRIS);
        HBox gauche = new HBox(10, logo, societe);
        gauche.setAlignment(Pos.CENTER_LEFT);

        VBox droite = new VBox(2, texte("FACTURE", 20, true, ORANGE), texte("N° " + f.getNumero(), 11, true, ENCRE),
                texte("Date d'émission : " + Formats.date(f.getDateEmission()), 8.5, false, GRIS),
                texte("Échéance : " + Formats.date(f.getDateEcheance()), 8.5, false, GRIS));
        droite.setAlignment(Pos.TOP_RIGHT);
        Region espace = new Region();
        HBox.setHgrow(espace, Priority.ALWAYS);
        HBox entete = new HBox(gauche, espace, droite);
        entete.setAlignment(Pos.TOP_LEFT);
        return entete;
    }

    /** "Facturé à" (the client) and "Mission" side by side. */
    private static HBox parties(DocumentFacture d) {
        Client c = d.client();
        VBox client = cadre("FACTURÉ À");
        if (c == null) {
            client.getChildren().add(texte("Client introuvable dans la base", 9, false, GRIS));
        } else {
            client.getChildren().add(texte(c.getNom(), 11, true, ENCRE));
            ajouterSiRempli(client, c.getAdresse(), 8.5, GRIS);
            ajouterSiRempli(client, c.getIce() == null ? null : "ICE " + c.getIce(), 8.5, GRIS);
            ajouterSiRempli(client, c.getTelephone() == null ? null : "Tél. " + c.getTelephone(), 8.5, GRIS);
            ajouterSiRempli(client, c.getEmail(), 8.5, GRIS);
        }
        Mission m = d.mission();
        VBox mission = cadre("MISSION");
        mission.getChildren().add(texte(reference(d), 11, true, ENCRE));
        if (m != null) {
            mission.getChildren().addAll(
                    texte(m.getVilleDepart() + " → " + m.getVilleArrivee(), 8.5, false, GRIS),
                    texte("Du " + DATE_HEURE.format(m.getDateDebut()) + " au " + DATE_HEURE.format(m.getDateFin()),
                            8.5, false, GRIS));
            ajouterSiRempli(mission, cargaison(m), 8.5, GRIS);
        }
        HBox.setHgrow(client, Priority.ALWAYS);
        HBox.setHgrow(mission, Priority.ALWAYS);
        client.setMaxWidth(Double.MAX_VALUE);
        mission.setMaxWidth(Double.MAX_VALUE);
        return new HBox(12, client, mission);
    }

    /** One line: the transport service of the mission. */
    private static GridPane lignes(DocumentFacture d) {
        GridPane grille = new GridPane();
        ColumnConstraints designation = new ColumnConstraints();
        designation.setHgrow(Priority.ALWAYS);
        ColumnConstraints quantite = new ColumnConstraints(60);
        ColumnConstraints montant = new ColumnConstraints(110);
        grille.getColumnConstraints().addAll(designation, quantite, montant);

        grille.add(cellule(texte("DÉSIGNATION", 7.5, true, GRIS), true, false), 0, 0);
        grille.add(cellule(texte("QTÉ", 7.5, true, GRIS), true, true), 1, 0);
        grille.add(cellule(texte("MONTANT HT", 7.5, true, GRIS), true, true), 2, 0);

        Mission m = d.mission();
        String trajet = m == null ? "" : " " + m.getVilleDepart() + " → " + m.getVilleArrivee();
        VBox libelle = new VBox(2, texte("Transport routier de marchandises" + trajet, 9.5, true, ENCRE),
                texte("Mission " + reference(d) + (m == null || cargaison(m) == null ? "" : " · " + cargaison(m)),
                        8, false, GRIS));
        grille.add(cellule(libelle, false, false), 0, 1);
        grille.add(cellule(texte("1", 9.5, false, ENCRE), false, true), 1, 1);
        grille.add(cellule(texte(Formats.mad(d.facture().getMontantHT()), 9.5, false, ENCRE), false, true), 2, 1);
        return grille;
    }

    private static HBox totaux(DocumentFacture d) {
        Facture f = d.facture();
        GridPane grille = new GridPane();
        grille.setHgap(24);
        grille.setVgap(5);
        ligneTotal(grille, 0, "Total HT", Formats.mad(f.getMontantHT()), false);
        ligneTotal(grille, 1, "TVA " + f.getTauxTva().stripTrailingZeros().toPlainString() + " %",
                Formats.mad(f.getMontantTva()), false);
        ligneTotal(grille, 2, "Total TTC", Formats.mad(f.getMontantTtc()), true);
        boolean payee = f.getStatut() == StatutFacture.PAYEE;
        ligneTotal(grille, 3, "Reste à payer",
                Formats.mad(payee || f.getStatut() == StatutFacture.ANNULEE ? BigDecimal.ZERO
                        : f.getMontantTtc()), false);
        grille.setStyle("-fx-background-color: #f8fafc; -fx-background-radius: 6; -fx-padding: 10 14;");

        Label statut = texte(d.statut().toUpperCase(), 10, true, couleurStatut(d));
        statut.setStyle(statut.getStyle() + "-fx-border-color: " + couleurStatut(d) + "; -fx-border-width: 1.5; "
                + "-fx-border-radius: 4; -fx-padding: 4 10;");
        Region espace = new Region();
        HBox.setHgrow(espace, Priority.ALWAYS);
        HBox bloc = new HBox(statut, espace, grille);
        bloc.setAlignment(Pos.CENTER_LEFT);
        return bloc;
    }

    private static VBox arretee(DocumentFacture d) {
        String lettres = d.totalEnLettres();
        Label phrase = texte("Arrêtée la présente facture à la somme de : "
                + Character.toUpperCase(lettres.charAt(0)) + lettres.substring(1) + " toutes taxes comprises.",
                9, false, ENCRE);
        phrase.setWrapText(true);
        int delai = d.client() == null ? 0 : d.client().getDelaiPaiementJours();
        Label conditions = texte("Conditions : paiement à " + delai + " jours, au plus tard le "
                + Formats.date(d.facture().getDateEcheance())
                + ". Règlement par virement, chèque ou effet de commerce.", 8, false, GRIS);
        conditions.setWrapText(true);
        return new VBox(6, phrase, conditions);
    }

    private static VBox reglements(DocumentFacture d) {
        VBox bloc = new VBox(3, texte("RÈGLEMENTS", 7.5, true, GRIS));
        List<Paiement> paiements = d.paiements();
        if (paiements.isEmpty()) {
            bloc.getChildren().add(texte(d.facture().getStatut() == StatutFacture.ANNULEE
                    ? "Facture annulée : aucun règlement attendu." : "Aucun règlement enregistré.", 8.5, false, GRIS));
        }
        for (Paiement p : paiements) {
            bloc.getChildren().add(texte(Formats.date(p.getDate()) + " · " + p.getMode().getLibelle() + " · réf. "
                    + p.getReference() + " · " + Formats.mad(d.facture().getMontantTtc()), 8.5, false, ENCRE));
        }
        return bloc;
    }

    private static VBox pied(Entreprise e) {
        VBox pied = new VBox(2, trait(TRAIT, 1));
        String mentions = e.mentionsLegales();
        Label ligne = texte(e.nom() + (mentions.isEmpty() ? "" : " · " + mentions), 7.5, false, GRIS);
        pied.getChildren().add(ligne);
        ajouterSiRempli(pied, e.rib().isEmpty() ? null : "RIB : " + e.rib(), 7.5, GRIS);
        pied.setAlignment(Pos.CENTER);
        return pied;
    }

    // ------------------------------------------------------------------ helpers

    private static String reference(DocumentFacture d) {
        if (d.mission() != null && d.mission().getReference() != null) {
            return d.mission().getReference();
        }
        String ref = d.facture().getReferenceTrajet();
        return ref == null || ref.isBlank() ? "—" : ref;
    }

    private static String cargaison(Mission m) {
        if (m.getCargaison() == null || m.getCargaison().isBlank()) {
            return null;
        }
        return m.getCargaison() + (m.getPoidsTonnes() == null ? ""
                : " · " + m.getPoidsTonnes().stripTrailingZeros().toPlainString() + " t");
    }

    private static String couleurStatut(DocumentFacture d) {
        return switch (d.statut()) {
            case "Payée" -> "#15803d";
            case "Annulée", "En retard" -> "#b91c1c";
            default -> "#b45309";
        };
    }

    private static VBox cadre(String titre) {
        VBox cadre = new VBox(3, texte(titre, 7.5, true, GRIS));
        cadre.setStyle("-fx-border-color: " + TRAIT + "; -fx-border-radius: 6; -fx-padding: 10 12;");
        return cadre;
    }

    private static StackPane cellule(javafx.scene.Node contenu, boolean entete, boolean aDroite) {
        StackPane cellule = new StackPane(contenu);
        cellule.setAlignment(aDroite ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
        cellule.setStyle((entete ? "-fx-background-color: #f8fafc; " : "")
                + "-fx-border-color: transparent transparent " + TRAIT + " transparent; -fx-padding: 8 10;");
        return cellule;
    }

    private static void ligneTotal(GridPane grille, int ligne, String libelle, String montant, boolean fort) {
        Label gauche = texte(libelle, fort ? 11 : 9, fort, fort ? ENCRE : GRIS);
        Label droite = texte(montant, fort ? 12 : 9, true, fort ? ORANGE : ENCRE);
        GridPane.setHalignment(droite, javafx.geometry.HPos.RIGHT);
        grille.add(gauche, 0, ligne);
        grille.add(droite, 1, ligne);
    }

    private static Region trait(String couleur, double epaisseur) {
        Region trait = new Region();
        trait.setMinHeight(epaisseur);
        trait.setPrefHeight(epaisseur);
        trait.setMaxHeight(epaisseur);
        trait.setStyle("-fx-background-color: " + couleur + ";");
        return trait;
    }

    private static void ajouterSiRempli(VBox bloc, String valeur, double taille, String couleur) {
        if (valeur != null && !valeur.isBlank()) {
            Label l = texte(valeur, taille, false, couleur);
            l.setWrapText(true);
            bloc.getChildren().add(l);
        }
    }

    private static Label texte(String valeur, double taille, boolean gras, String couleur) {
        Label l = new Label(valeur);
        l.setMinHeight(Region.USE_PREF_SIZE);
        l.setStyle("-fx-font-family: 'Segoe UI', Arial; -fx-font-size: " + taille + "px; -fx-text-fill: " + couleur
                + ";" + (gras ? " -fx-font-weight: bold;" : ""));
        return l;
    }
}
