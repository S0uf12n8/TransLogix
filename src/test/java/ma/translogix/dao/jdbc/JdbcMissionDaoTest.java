package ma.translogix.dao.jdbc;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import ma.translogix.dao.DonneesException;
import ma.translogix.dao.MissionDao;
import ma.translogix.dao.MissionDaoContrat;
import ma.translogix.model.Mission;
import ma.translogix.model.StatutMission;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** Integration test against a real MySQL (CI). Same contract as the in-memory DAO, plus the database rules. */
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class JdbcMissionDaoTest extends MissionDaoContrat {

    @BeforeEach
    void preparerDependances() {
        insererClient();
        insererEmploye(21L);
        insererEmploye(22L);
        insererEmploye(23L);
        insererVehicule(31L, "V-31");
        insererVehicule(32L, "V-32");
        insererVehicule(33L, "V-33");
    }

    @Override
    protected MissionDao daoVide() {
        // BaseRhTest cleans employees too, which we seed as FK targets for missions.
        return new JdbcMissionDao(BaseRhTest.prete());
    }

    @org.junit.jupiter.api.Test
    void refuseUneReferenceEnDoubleParLaContrainteDeLaBase() {
        dao.save(mission("TRJ-9001", 21L, 31L, StatutMission.PLANIFIEE));

        Mission doublon = mission("TRJ-9001", 22L, 32L, StatutMission.PLANIFIEE);
        doublon.setDateDebut(LocalDateTime.of(2026, 11, 18, 8, 0));
        doublon.setDateFin(LocalDateTime.of(2026, 11, 18, 14, 0));
        assertThrows(DonneesException.class, () -> dao.save(doublon));
    }

    private static void insererClient() {
        executer("INSERT INTO clients (id, nom, ice, telephone, email, adresse, delai_paiement_jours)"
                + " VALUES (10, 'Client ZZ', 'ICE-ZZ-1', '0500000000', 'client@zz.test', 'Adresse ZZ', 30)"
                + " ON DUPLICATE KEY UPDATE nom = VALUES(nom)");
    }

    private static void insererEmploye(long id) {
        executer("INSERT INTO employes (id, matricule, nom, prenom, cin, cnss, poste, type_contrat, date_embauche, actif, utilisateur_id)"
                + " VALUES (" + id + ", 'EMP-" + id + "', 'Nom" + id + "', 'Prenom" + id + "', 'CIN-" + id + "', NULL,"
                + " 'CHAUFFEUR', 'CDI', '" + LocalDate.of(2024, 1, 1) + "', TRUE, NULL)"
                + " ON DUPLICATE KEY UPDATE nom = VALUES(nom)");
    }

    private static void insererVehicule(long id, String matricule) {
        executer("INSERT INTO vehicules (id, matricule, marque, modele, capacite_tonnes, statut)"
                + " VALUES (" + id + ", '" + matricule + "', 'Marque', 'Modele', 26.00, 'EN_SERVICE')"
                + " ON DUPLICATE KEY UPDATE matricule = VALUES(matricule)");
    }

    private static void executer(String sql) {
        SqlErreurs.executer(() -> {
            try (Connection c = BaseDeTest.connexion().ouvrir(); Statement st = c.createStatement()) {
                return st.execute(sql);
            }
        });
    }
}
