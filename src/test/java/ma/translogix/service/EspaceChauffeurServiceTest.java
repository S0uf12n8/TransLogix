package ma.translogix.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import ma.translogix.dao.memory.InMemoryClientDao;
import ma.translogix.dao.memory.InMemoryFactureDao;
import ma.translogix.model.Client;
import ma.translogix.model.Employe;
import ma.translogix.model.Mission;
import ma.translogix.model.StatutMission;
import ma.translogix.util.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The driver space ([O3]): only his missions, only "start" and "deliver". */
class EspaceChauffeurServiceTest {

    private static final Clock HORLOGE = Clock.fixed(Instant.parse("2026-11-18T10:00:00Z"), ZoneOffset.UTC);
    private static final Long COMPTE_ALPHA = 501L;
    private static final Long COMPTE_SANS_FICHE = 999L;

    private MissionsDeTest flotte;
    private Long client;
    private Employe beta;
    private Long compteConnecte;
    private EspaceChauffeurService espace;

    @BeforeEach
    void setUp() {
        InMemoryClientDao clientDao = new InMemoryClientDao();
        flotte = new MissionsDeTest(clientDao, new InMemoryFactureDao(), HORLOGE);
        client = clientDao.save(new Client(null, "Client Test", null, null, null, null, 30)).getId();
        flotte.employes.lierCompte(flotte.chauffeur.getId(), COMPTE_ALPHA);
        beta = flotte.nouveauChauffeur("Beta");
        compteConnecte = COMPTE_ALPHA;
        espace = new EspaceChauffeurService(flotte.missions, flotte.employeDao, () -> compteConnecte);
    }

    @Test
    void leChauffeurNeVoitQueSesMissions() {
        Mission a1 = flotte.planifiee(client);
        flotte.planifiee(client, beta);
        Mission a2 = flotte.planifiee(client);
        flotte.missions.demarrer(a2.getId());

        List<Long> vues = espace.mesMissions().stream().map(Mission::getId).toList();

        assertEquals(List.of(a2.getId(), a1.getId()), vues); // his mission on the road first
    }

    @Test
    void sansMissionTousLesCompteursSontAZeroDansLOrdreMetier() {
        Map<StatutMission, Long> parStatut = espace.missionsParStatut();

        assertEquals(List.of(StatutMission.PLANIFIEE, StatutMission.EN_COURS, StatutMission.LIVREE,
                StatutMission.FACTUREE, StatutMission.ANNULEE), List.copyOf(parStatut.keySet()));
        assertTrue(parStatut.values().stream().allMatch(nombre -> nombre == 0L));
    }

    @Test
    void compteLesMissionsParStatut() {
        flotte.planifiee(client);
        flotte.planifiee(client);
        flotte.livree(client);

        Map<StatutMission, Long> parStatut = espace.missionsParStatut();

        assertEquals(2L, parStatut.get(StatutMission.PLANIFIEE));
        assertEquals(1L, parStatut.get(StatutMission.LIVREE));
        assertEquals(0L, parStatut.get(StatutMission.EN_COURS));
        assertEquals(0L, parStatut.get(StatutMission.FACTUREE));
        assertEquals(0L, parStatut.get(StatutMission.ANNULEE));
    }

    @Test
    void rechercheHistoriqueParTexteSurReferenceOuVille() {
        Mission casablancaRabat = flotte.planifiee(client);
        Mission autre = flotte.planifiee(client);
        flotte.missions.modifier(autre.getId(), client, autre.getVehiculeId(), autre.getChauffeurId(),
                "Agadir", "Marrakech", autre.getCargaison(), autre.getPoidsTonnes(),
                autre.getDateDebut(), autre.getDateFin());

        List<Mission> trouvees = espace.rechercherHistorique("rabat", null, null, null);

        assertEquals(List.of(casablancaRabat.getId()), trouvees.stream().map(Mission::getId).toList());
    }

    @Test
    void rechercheHistoriqueParStatut() {
        flotte.planifiee(client);
        Mission livree = flotte.livree(client);

        List<Mission> trouvees = espace.rechercherHistorique(null, StatutMission.LIVREE, null, null);

        assertEquals(List.of(livree.getId()), trouvees.stream().map(Mission::getId).toList());
    }

    @Test
    void rechercheHistoriqueParPlageDeDates() {
        Mission premiere = flotte.planifiee(client); // 2026-01-05 08:00
        Mission deuxieme = flotte.planifiee(client); // 2026-01-05 11:00
        // Mission hors plage : autre jour (le lendemain), créée directement pour rester discriminante.
        flotte.missions.creer(client, premiere.getVehiculeId(), flotte.chauffeur.getId(),
                "Tanger", "Fes", "Palettes", new BigDecimal("8"),
                LocalDateTime.of(2026, 1, 6, 8, 0), LocalDateTime.of(2026, 1, 6, 10, 0));

        List<Mission> trouvees = espace.rechercherHistorique(null, null,
                LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 5));

        assertEquals(List.of(premiere.getId(), deuxieme.getId()), trouvees.stream().map(Mission::getId).toList());
    }

    @Test
    void ilDemarrePuisLivreSaMissionViaMissionService() {
        Mission m = flotte.planifiee(client);

        espace.demarrer(m.getId());
        assertEquals(StatutMission.EN_COURS, flotte.missions.trouver(m.getId()).getStatut());
        espace.livrer(m.getId());
        assertEquals(StatutMission.LIVREE, flotte.missions.trouver(m.getId()).getStatut());
    }

    @Test
    void ilNePeutPasChangerLaMissionDUnAutreChauffeur() {
        Mission deBeta = flotte.planifiee(client, beta);

        ValidationException e = assertThrows(ValidationException.class, () -> espace.demarrer(deBeta.getId()));
        assertEquals("La mission " + deBeta.getReference() + " est affectée à un autre chauffeur.", e.getMessage());
        assertEquals(StatutMission.PLANIFIEE, flotte.missions.trouver(deBeta.getId()).getStatut());
    }

    @Test
    void ilNePeutNiFacturerNiAnnuler() {
        Mission enCours = flotte.planifiee(client);
        espace.demarrer(enCours.getId());
        Mission livree = flotte.planifiee(client);
        espace.demarrer(livree.getId());
        espace.livrer(livree.getId());

        assertThrows(ValidationException.class, () -> espace.changerStatut(enCours.getId(), StatutMission.ANNULEE));
        assertThrows(ValidationException.class, () -> espace.changerStatut(livree.getId(), StatutMission.FACTUREE));
        assertEquals(StatutMission.EN_COURS, flotte.missions.trouver(enCours.getId()).getStatut());
        assertEquals(StatutMission.LIVREE, flotte.missions.trouver(livree.getId()).getStatut());
    }

    @Test
    void lesTransitionsInterditesRestentRefuseesParMissionService() {
        Mission m = flotte.planifiee(client);

        assertThrows(ValidationException.class, () -> espace.livrer(m.getId())); // PLANIFIEE -> LIVREE
        assertEquals(StatutMission.PLANIFIEE, flotte.missions.trouver(m.getId()).getStatut());
    }

    @Test
    void unCompteSansFicheChauffeurEstRefuse() {
        compteConnecte = COMPTE_SANS_FICHE;

        assertThrows(ValidationException.class, () -> espace.mesMissions());
    }
}
