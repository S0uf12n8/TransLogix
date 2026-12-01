package ma.translogix.chauffeur;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import ma.translogix.dao.DonneesException;
import ma.translogix.dao.EmployeDao;
import ma.translogix.model.Employe;
import ma.translogix.model.Mission;
import ma.translogix.model.Poste;
import ma.translogix.model.StatutMission;
import ma.translogix.service.EspaceChauffeurService;
import ma.translogix.util.MessagesErreur;
import ma.translogix.util.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Intégration Chauffeur : EspaceChauffeurService -> MissionService -> DAO mémoire, sans MySQL ni JavaFX. */
class EspaceChauffeurServiceIntegrationTest {

    private ChauffeurDonnees donnees;

    @BeforeEach
    void setUp() {
        donnees = new ChauffeurDonnees();
    }

    @Test
    void leChauffeurNeVoitQueSesMissionsEtTrieEnCoursPuisPlanifiees() {
        Mission a1 = donnees.planifiee();          // 08:00
        Mission deBeta = donnees.planifiee(donnees.beta);
        Mission a2 = donnees.planifiee();          // 11:00
        donnees.missions.demarrer(a2.getId());

        List<Long> vues = donnees.espace.mesMissions().stream().map(Mission::getId).toList();

        assertEquals(List.of(a2.getId(), a1.getId()), vues);
        assertFalse(vues.contains(deBeta.getId()));
    }

    @Test
    void demarrerPuisLivrerRespecteLesTransitionsEtRefuseLaFacturation() {
        Mission m = donnees.planifiee();

        donnees.espace.demarrer(m.getId());
        assertEquals(StatutMission.EN_COURS, statut(m));

        donnees.espace.livrer(m.getId());
        assertEquals(StatutMission.LIVREE, statut(m));

        assertThrows(ValidationException.class,
                () -> donnees.espace.changerStatut(m.getId(), StatutMission.FACTUREE));
        assertEquals(StatutMission.LIVREE, statut(m));

        Mission autre = donnees.planifiee();
        assertThrows(ValidationException.class, () -> donnees.espace.livrer(autre.getId()));
        assertEquals(StatutMission.PLANIFIEE, statut(autre));
    }

    @Test
    void uneMissionFactureeResteVisibleDansLePerimetreDuChauffeur() {
        Mission m = donnees.planifiee();
        donnees.espace.demarrer(m.getId());
        donnees.espace.livrer(m.getId());
        donnees.missions.marquerFacturee(m.getId());

        List<Mission> vues = donnees.espace.mesMissions();

        assertEquals(1, vues.size());
        assertEquals(StatutMission.FACTUREE, vues.get(0).getStatut());
        assertEquals(m.getId(), vues.get(0).getId());
    }

    @Test
    void laMissionDUnAutreChauffeurEstRefuseeSansModification() {
        Mission deBeta = donnees.planifiee(donnees.beta);

        ValidationException e = assertThrows(ValidationException.class, () -> donnees.espace.demarrer(deBeta.getId()));

        assertEquals("La mission " + deBeta.getReference() + " est affectée à un autre chauffeur.", e.getMessage());
        assertEquals(StatutMission.PLANIFIEE, statut(deBeta));
    }

    @Test
    void unCompteSansFicheChauffeurEstRefuseAvecUnMessageFrancais() {
        EspaceChauffeurService sansFiche = new EspaceChauffeurService(donnees.missions, donnees.employeDao,
                () -> ChauffeurDonnees.COMPTE_SANS_FICHE);

        ValidationException e = assertThrows(ValidationException.class, sansFiche::mesMissions);

        assertEquals("Ce compte n'est lié à aucun chauffeur. Demandez au service RH de lier votre fiche.",
                e.getMessage());
    }

    @Test
    void uneErreurBaseEstConvertieEnMessageUtilisateurSansDetailTechnique() {
        EmployeDao enPanne = employeDaoEnPanne(donnees.employeDao);
        EspaceChauffeurService service = new EspaceChauffeurService(donnees.missions, enPanne,
                () -> ChauffeurDonnees.COMPTE_ALPHA);

        DonneesException e = assertThrows(DonneesException.class, service::mesMissions);
        String message = MessagesErreur.pourUtilisateur(e);

        assertEquals("Connexion à la base impossible.", message);
        assertTrue(MessagesErreur.estConnexion(e));
        assertFalse(message.contains("SQLException"));
    }

    private StatutMission statut(Mission m) {
        return donnees.missionDao.findById(m.getId()).orElseThrow().getStatut();
    }

    private static EmployeDao employeDaoEnPanne(EmployeDao delegate) {
        return new EmployeDao() {
            @Override public List<Employe> findAll() { return delegate.findAll(); }
            @Override public Optional<Employe> findById(Long id) { return delegate.findById(id); }
            @Override public Employe save(Employe employe) { return delegate.save(employe); }
            @Override public void update(Employe employe) { delegate.update(employe); }
            @Override public void delete(Long id) { delegate.delete(id); }
            @Override public List<Employe> findByPoste(Poste poste) { return delegate.findByPoste(poste); }
            @Override public Optional<Employe> findByCin(String cin) { return delegate.findByCin(cin); }
            @Override public Optional<Employe> findByMatricule(String matricule) {
                return delegate.findByMatricule(matricule);
            }
            @Override public Optional<Employe> findByUtilisateurId(Long utilisateurId) {
                throw new DonneesException(DonneesException.Type.CONNEXION,
                        "Connexion à la base impossible.", new SQLException());
            }
        };
    }
}
