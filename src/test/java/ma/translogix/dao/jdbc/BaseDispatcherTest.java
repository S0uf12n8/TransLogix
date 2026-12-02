package ma.translogix.dao.jdbc;

/**
 * Empty test database plus the Dispatcher parents that fuel vouchers and incidents reference:
 * one client, one driver, one truck and two missions. Ids must match the DAO contracts.
 */
final class BaseDispatcherTest {

    private BaseDispatcherTest() {
    }

    static ConnexionBase prete() {
        ConnexionBase base = BaseRhTest.prete();
        BaseDeTest.executer("INSERT INTO clients (id, nom, ice, telephone, email, adresse, delai_paiement_jours)"
                + " VALUES (10, 'Client ZZ', 'ICE-ZZ-1', '0500000000', 'client@zz.test', 'Adresse ZZ', 30)");
        BaseDeTest.executer("INSERT INTO employes (id, matricule, nom, prenom, cin, cnss, poste, type_contrat,"
                + " date_embauche, actif, utilisateur_id) VALUES (21, 'EMP-21', 'Nom21', 'Prenom21', 'CIN-21', NULL,"
                + " 'CHAUFFEUR', 'CDI', '2024-01-01', TRUE, NULL)");
        BaseDeTest.executer("INSERT INTO vehicules (id, matricule, marque, modele, capacite_tonnes, statut)"
                + " VALUES (31, 'V-31', 'Marque', 'Modele', 26.00, 'EN_SERVICE')");
        mission(41, "TRJ-9101", "2026-11-18 08:00:00", "2026-11-18 14:00:00");
        mission(42, "TRJ-9102", "2026-11-19 08:00:00", "2026-11-19 14:00:00");
        return base;
    }

    private static void mission(long id, String reference, String debut, String fin) {
        BaseDeTest.executer("INSERT INTO missions (id, reference, client_id, vehicule_id, chauffeur_id, ville_depart,"
                + " ville_arrivee, cargaison, poids_tonnes, date_debut, date_fin, statut)"
                + " VALUES (" + id + ", '" + reference + "', 10, 31, 21, 'Casablanca', 'Rabat', 'Cargaison ZZ',"
                + " 20.00, '" + debut + "', '" + fin + "', 'PLANIFIEE')");
    }
}
