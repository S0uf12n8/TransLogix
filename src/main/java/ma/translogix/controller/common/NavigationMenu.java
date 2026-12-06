package ma.translogix.controller.common;

import java.util.List;
import java.util.Optional;
import ma.translogix.model.Role;
import ma.translogix.util.Navigator;

/**
 * Sidebar entries per role. Each member adds the entries for THEIR role, in their own PR.
 * An entry whose FXML file does not exist yet stays clickable: Navigator shows "Module pas encore livré".
 */
public final class NavigationMenu {

    public static final String RACINE = Navigator.RACINE;

    /**
     * One sidebar entry.
     * @param kicker small text above the page title in the top bar (null: the role name)
     * @param icone  SVG path (24x24 box) drawn left of the label (null: no icon)
     * @param demo   true when the page shows demo values: the top bar then says so
     */
    public record Entree(String libelle, String fxml, String kicker, String icone, boolean demo) {
        /** Short form for members who do not need kicker, icon or demo flag. */
        public Entree(String libelle, String fxml) {
            this(libelle, fxml, null, null, false);
        }
    }

    // Outline icons in a 24x24 box, drawn as strokes (no fill) so they all share one line weight.
    // Shapes follow the Lucide icon set (ISC licence). The shell scales them into a fixed 20x20 box.
    static final String ICONE_TABLEAU = rect(3, 3, 7, 9, 1) + rect(14, 3, 7, 5, 1) + rect(14, 12, 7, 9, 1)
            + rect(3, 16, 7, 5, 1);
    static final String ICONE_UTILISATEUR = "M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2 " + cercle(12, 7, 4);
    static final String ICONE_EQUIPE = "M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2 " + cercle(9, 7, 4)
            + "M22 21v-2a4 4 0 0 0-3-3.87 M16 3.13a4 4 0 0 1 0 7.75";
    static final String ICONE_PORTEFEUILLE = "M19 7V4a1 1 0 0 0-1-1H5a2 2 0 0 0 0 4h15a1 1 0 0 1 1 1v4h-3"
            + "a2 2 0 0 0 0 4h3a1 1 0 0 0 1-1v-2a1 1 0 0 0-1-1 M3 5v14a2 2 0 0 0 2 2h15a1 1 0 0 0 1-1v-4";
    static final String ICONE_CAMION = "M14 18V6a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2v11a1 1 0 0 0 1 1h2 M15 18H9 "
            + "M19 18h2a1 1 0 0 0 1-1v-3.65a1 1 0 0 0-0.22-0.62l-3.48-4.35A1 1 0 0 0 17.52 8H14 "
            + cercle(17, 18, 2) + cercle(7, 18, 2);
    static final String ICONE_COLONNES = "M3 3v16a2 2 0 0 0 2 2h16 M18 17V9 M13 17V5 M8 17v-3";
    static final String ICONE_COURBE = "M3 3v16a2 2 0 0 0 2 2h16 M19 9l-5 5l-4-4l-3 3";
    static final String ICONE_BOUCLIER = "M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-0.67-0.01C7.5 20.5 4 18 4 13V6"
            + "a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z "
            + "M9 12l2 2l4-4";
    static final String ICONE_CARTE = rect(2, 5, 20, 14, 2) + "M16 10h2 M16 14h2 M6.17 15a3 3 0 0 1 5.66 0 "
            + cercle(9, 11, 2);
    static final String ICONE_CALENDRIER = "M8 2v4 M16 2v4 " + rect(3, 4, 18, 18, 2) + "M3 10h18";
    static final String ICONE_FACTURE = "M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7z "
            + "M14 2v4a2 2 0 0 0 2 2h4 M10 9H8 M16 13H8 M16 17H8";
    static final String ICONE_RECU = "M4 2v20l2-1l2 1l2-1l2 1l2-1l2 1l2-1l2 1V2l-2 1l-2-1l-2 1l-2-1l-2 1l-2-1l-2 1z "
            + "M16 8h-6a2 2 0 1 0 0 4h4a2 2 0 1 1 0 4H8 M12 17.5v-11";
    static final String ICONE_MALLETTE = rect(2, 7, 20, 14, 2) + "M16 21V5a2 2 0 0 0-2-2h-4a2 2 0 0 0-2 2v16";
    static final String ICONE_BILLET = rect(2, 6, 20, 12, 2) + cercle(12, 12, 2) + "M6 12h0.01 M18 12h0.01";
    static final String ICONE_POSITION = "M20 10c0 4.99-5.54 10.19-7.4 11.8a1 1 0 0 1-1.2 0C9.54 20.19 4 14.99 4 10"
            + "a8 8 0 0 1 16 0 " + cercle(12, 10, 3);
    static final String ICONE_ALERTE = "M21.73 18l-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3z "
            + "M12 9v4 M12 17h0.01";
    static final String ICONE_URGENCE = cercle(12, 12, 10) + "M12 8v4 M12 16h0.01";
    static final String ICONE_CARBURANT = "M3 22h12 M4 9h10 M14 22V4a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v18 "
            + "M14 13h2a2 2 0 0 1 2 2v2a2 2 0 0 0 4 0V9.83a2 2 0 0 0-0.59-1.42L18 5";
    static final String ICONE_LIVRE = "M12 7v14 M3 18a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h5a4 4 0 0 1 4 4a4 4 0 0 1 4-4h5"
            + "a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1h-6a3 3 0 0 0-3 3a3 3 0 0 0-3-3z";
    static final String ICONE_CLOCHE = "M10.27 21a2 2 0 0 0 3.46 0 M3.26 15.33A1 1 0 0 0 4 17h16a1 1 0 0 0 0.74-1.67"
            + "C19.41 13.96 18 12.5 18 8A6 6 0 0 0 6 8c0 4.5-1.41 5.96-2.74 7.33";
    static final String ICONE_MESSAGE = "M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z";
    static final String ICONE_HISTORIQUE = "M3 12a9 9 0 1 0 9-9a9.75 9.75 0 0 0-6.74 2.74L3 8 M3 3v5h5 M12 7v5l4 2";
    static final String ICONE_CONTROLE = rect(8, 2, 8, 4, 1)
            + "M16 4h2a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h2 M9 14l2 2l4-4";
    static final String ICONE_COLIS = "M16 16l2 2l4-4 M21 10V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4"
            + "A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l2-1.14 M7.5 4.27l9 5.15 M3.29 7L12 12l8.71-5 "
            + "M12 22V12";

    /** Rounded rectangle as an SVG sub-path (corner radius r). */
    private static String rect(double x, double y, double w, double h, double r) {
        return "M" + n(x + r) + " " + n(y) + "h" + n(w - 2 * r)
                + "a" + n(r) + " " + n(r) + " 0 0 1 " + n(r) + " " + n(r)
                + "v" + n(h - 2 * r) + "a" + n(r) + " " + n(r) + " 0 0 1 " + n(-r) + " " + n(r)
                + "h" + n(-(w - 2 * r)) + "a" + n(r) + " " + n(r) + " 0 0 1 " + n(-r) + " " + n(-r)
                + "v" + n(-(h - 2 * r)) + "a" + n(r) + " " + n(r) + " 0 0 1 " + n(r) + " " + n(-r) + "z ";
    }

    /** Circle as an SVG sub-path (two half arcs). */
    private static String cercle(double cx, double cy, double r) {
        return "M" + n(cx - r) + " " + n(cy) + "a" + n(r) + " " + n(r) + " 0 1 0 " + n(2 * r) + " 0"
                + "a" + n(r) + " " + n(r) + " 0 1 0 " + n(-2 * r) + " 0z ";
    }

    private static String n(double valeur) {
        return valeur == Math.rint(valeur) ? Long.toString((long) valeur) : Double.toString(valeur);
    }

    private NavigationMenu() {
    }

    public static List<Entree> pour(Role role) {
        return switch (role) {
            // Gerant menu, from admine.html. Entries pointing to other modules open
            // automatically when their owners add the FXML file.
            case GERANT -> List.of(
                    new Entree("Tableau de bord", "admin/dashboard.fxml", "Vue générale", ICONE_TABLEAU, false),
                    new Entree("Utilisateurs", "admin/utilisateurs.fxml", "Administration", ICONE_UTILISATEUR, false),
                    new Entree("Ressources humaines", "rh/employes.fxml", "Équipe & conformité", ICONE_EQUIPE, false),
                    new Entree("Comptabilité & finance", "comptable/factures.fxml", "Suivi financier",
                            ICONE_PORTEFEUILLE, false),
                    new Entree("Dispatching & flotte", "dispatcher/missions.fxml", "Opérations logistiques",
                            ICONE_CAMION, false),
                    new Entree("Rapports & analytics", "admin/rapports.fxml", "Pilotage & indicateurs",
                            ICONE_COLONNES, false),
                    new Entree("Journal d'audit", "admin/audit.fxml", "Sécurité & traçabilité", ICONE_BOUCLIER, false));
            // RH menu: every delivered page reads the services. The DÉMO payroll and recruitment pages
            // were removed in iteration 3 (no real data source behind them).
            case RH -> List.of(
                    new Entree("Tableau de bord RH", "rh/dashboard.fxml", "Vue synthétique", ICONE_TABLEAU, false),
                    new Entree("Chauffeurs & employés", "rh/employes.fxml", "Effectif & registre du personnel",
                            ICONE_CARTE, false),
                    new Entree("Conformité & permis", "rh/conformite.fxml", "Sécurité & réglementation transport",
                            ICONE_BOUCLIER, false),
                    new Entree("Congés & absences", "rh/conges.fxml", "Suivi du temps de travail",
                            ICONE_CALENDRIER, false));
            // Comptable menu, in contable.html order (+ "Clients", issue [C2]). Pages not delivered yet
            // stay clickable and show "Module pas encore livré" (Iteration 3 scope).
            case COMPTABLE -> List.of(
                    new Entree("Tableau de bord", "comptable/dashboard.fxml", "Synthèse financière",
                            ICONE_TABLEAU, false),
                    new Entree("Facturation clients", "comptable/factures.fxml", "Ventes & chiffre d'affaires",
                            ICONE_FACTURE, false),
                    new Entree("Clients", "comptable/clients.fxml", "Portefeuille clients", ICONE_MALLETTE, false),
                    new Entree("Valider dépenses", "comptable/depenses.fxml", "Contrôle des charges de route",
                            ICONE_RECU, false),
                    new Entree("Créances & recouvrement", "comptable/recouvrement.fxml", "Balance âgée & relances",
                            ICONE_BILLET, false),
                    new Entree("Trésorerie & bilan", "comptable/tresorerie.fxml", "Analyse financière & marges",
                            ICONE_COURBE, false),
                    new Entree("Paiement des employés", "comptable/paie.fxml", "Salaires du personnel",
                            ICONE_PORTEFEUILLE, false),
                    new Entree("Journal comptable", "comptable/journal.fxml", "Traçabilité & écritures",
                            ICONE_LIVRE, false));
            // Dispatcher menu, in dispatcher.html order. Incidents and fuel vouchers are Iteration 3 (DÉMO).
            case DISPATCHER -> List.of(
                    new Entree("Ordres & trajets", "dispatcher/missions.fxml", "Opérations en direct",
                            ICONE_CAMION, false),
                    new Entree("Suivi flotte", "dispatcher/flotte.fxml", "Flotte & disponibilité",
                            ICONE_POSITION, false),
                    new Entree("Planning chauffeurs", "dispatcher/planning.fxml", "Ressources & disponibilité",
                            ICONE_CALENDRIER, false),
                    new Entree("Incidents & alertes", "dispatcher/incidents.fxml", "Gestion des aléas",
                            ICONE_ALERTE, true),
                    new Entree("Carburant & bons", "dispatcher/carburant.fxml", "Carburant & péages",
                            ICONE_CARBURANT, true));
            // Driver menu: the 12 screens of the espace-chauffeur integration. Missions, detail, history
            // and the two administrative pages read the main services; the rest are still demo pages.
            case CHAUFFEUR -> List.of(
                    new Entree("Tableau de bord", "chauffeur/dashboard.fxml", "Cockpit chauffeur",
                            ICONE_TABLEAU, false),
                    new Entree("Mes ordres de transport", "chauffeur/missions.fxml", "Carnet de route",
                            ICONE_CAMION, false),
                    new Entree("Reçus & carburant", "chauffeur/expenses.fxml", "Frais de route & justificatifs",
                            ICONE_RECU, true),
                    new Entree("Permis & documents", "chauffeur/profile.fxml", "Dossier administratif",
                            ICONE_CARTE, false),
                    new Entree("Incidents & support", "chauffeur/incidents.fxml", "Urgence & assistance routière",
                            ICONE_ALERTE, true),
                    new Entree("Notifications", "chauffeur/notifications.fxml", "Centre de messages",
                            ICONE_CLOCHE, true),
                    new Entree("Détail de mission", "chauffeur/mission-detail.fxml", "Fiche mission",
                            ICONE_FACTURE, false),
                    new Entree("Preuve de livraison", "chauffeur/pod.fxml", "Livraison",
                            ICONE_COLIS, true),
                    new Entree("Inspection du camion", "chauffeur/inspection.fxml", "Sécurité véhicule",
                            ICONE_CONTROLE, true),
                    new Entree("Messagerie Dispatching", "chauffeur/chat.fxml", "Communication",
                            ICONE_MESSAGE, true),
                    new Entree("Intervention exceptionnelle", "chauffeur/exceptional.fxml", "Impossibilité justifiée",
                            ICONE_URGENCE, true),
                    new Entree("Historique des missions", "chauffeur/history.fxml", "Archives",
                            ICONE_HISTORIQUE, false));
        };
    }

    /**
     * The sidebar entry to highlight for a page: the entry with that exact file,
     * otherwise the first entry in the same folder (rh/conformite.fxml -> "Ressources humaines").
     */
    public static Optional<Entree> entreePour(Role role, String fxml) {
        List<Entree> entrees = pour(role);
        Optional<Entree> exacte = entrees.stream().filter(e -> e.fxml().equals(fxml)).findFirst();
        if (exacte.isPresent()) {
            return exacte;
        }
        String dossier = dossier(fxml);
        if (dossier.isEmpty()) {
            return Optional.empty();
        }
        return entrees.stream().filter(e -> dossier(e.fxml()).equals(dossier)).findFirst();
    }

    /**
     * Which pages a role may open (checked by the shell before loading any page, whatever the button or link):
     * its own module folder only; the Gérant oversees every module except the driver's personal space.
     * The menu hides the other modules, this check makes sure they also cannot be reached another way.
     */
    public static boolean autorise(Role role, String fxml) {
        if (role == null || fxml == null) {
            return false;
        }
        String dossier = dossier(fxml.trim());
        return switch (role) {
            case GERANT -> List.of("admin", "rh", "comptable", "dispatcher").contains(dossier);
            case RH -> dossier.equals("rh");
            case COMPTABLE -> dossier.equals("comptable");
            case DISPATCHER -> dossier.equals("dispatcher");
            case CHAUFFEUR -> dossier.equals("chauffeur");
        };
    }

    public static String sousTitre(Role role) {
        return switch (role) {
            case GERANT -> "PILOTAGE TRANSPORT · MAROC";
            case RH -> "PORTAIL RH";
            case COMPTABLE -> "COMPTA & FINANCE";
            case DISPATCHER -> "EXPLOITATION LOGISTIQUE";
            case CHAUFFEUR -> "ESPACE CHAUFFEUR";
        };
    }

    private static String dossier(String fxml) {
        int slash = fxml == null ? -1 : fxml.lastIndexOf('/');
        return slash < 0 ? "" : fxml.substring(0, slash);
    }
}
