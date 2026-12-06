package ma.translogix.chauffeur;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import ma.translogix.dao.memory.InMemoryClientDao;
import ma.translogix.dao.memory.InMemoryEmployeDao;
import ma.translogix.dao.memory.InMemoryFactureDao;
import ma.translogix.dao.memory.InMemoryMissionDao;
import ma.translogix.dao.memory.InMemoryVehiculeDao;
import ma.translogix.model.Client;
import ma.translogix.model.Employe;
import ma.translogix.model.Mission;
import ma.translogix.model.Poste;
import ma.translogix.model.TypeContrat;
import ma.translogix.dao.memory.InMemoryCongeDao;
import ma.translogix.service.CongeService;
import ma.translogix.service.ClientService;
import ma.translogix.service.EmployeService;
import ma.translogix.service.EspaceChauffeurService;
import ma.translogix.service.MissionService;
import ma.translogix.service.VehiculeService;

/**
 * Fixture Chauffeur : services réels sur DAO mémoire, horloge fixe et créneaux sans chevauchement.
 * Aucune base MySQL, aucun toolkit JavaFX : cette fixture reste utilisable en CI headless.
 */
final class ChauffeurDonnees {

    static final Long COMPTE_ALPHA = 701L;
    static final Long COMPTE_BETA = 702L;
    static final Long COMPTE_SANS_FICHE = 799L;

    private static final Clock HORLOGE = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC);

    final InMemoryEmployeDao employeDao = new InMemoryEmployeDao();
    final InMemoryMissionDao missionDao = new InMemoryMissionDao();
    final EmployeService employes = new EmployeService(employeDao, HORLOGE);
    final MissionService missions;
    final EspaceChauffeurService espace;
    final Employe alpha;
    final Employe beta;

    private final Long clientId;
    private final Long vehiculeId;
    private LocalDateTime prochainDepart = LocalDateTime.of(2026, 12, 3, 8, 0);
    private int numeroCin = 910700;

    ChauffeurDonnees() {
        InMemoryClientDao clientDao = new InMemoryClientDao();
        ClientService clients = new ClientService(clientDao, new InMemoryFactureDao());
        clientId = clients.creer("Client Test", "ICE-TEST", "0522000000", null, "Casablanca",
                Client.DELAI_PAR_DEFAUT).getId();

        InMemoryVehiculeDao vehiculeDao = new InMemoryVehiculeDao();
        VehiculeService vehicules = new VehiculeService(vehiculeDao);
        vehiculeId = vehicules.creer("11111-A-1", "Volvo", "FH", new BigDecimal("26")).getId();

        missions = new MissionService(missionDao, vehiculeDao, employes, clients,
                new CongeService(new InMemoryCongeDao(), employes, HORLOGE), HORLOGE);
        alpha = nouveauChauffeur("Alpha");
        beta = nouveauChauffeur("Beta");
        employes.lierCompte(alpha.getId(), COMPTE_ALPHA);
        employes.lierCompte(beta.getId(), COMPTE_BETA);
        espace = new EspaceChauffeurService(missions, employeDao, () -> COMPTE_ALPHA);
    }

    /** Mission planifiée pour Alpha dans le prochain créneau libre. */
    Mission planifiee() {
        return planifiee(alpha);
    }

    Mission planifiee(Employe chauffeur) {
        LocalDateTime debut = prochainDepart;
        prochainDepart = prochainDepart.plusHours(3);
        return missions.creer(clientId, vehiculeId, chauffeur.getId(), "Casablanca", "Rabat", "Palettes",
                new BigDecimal("12"), debut, debut.plusHours(2));
    }

    private Employe nouveauChauffeur(String nom) {
        return employes.creer(nom, "Test", "ZZ-" + numeroCin++, null, Poste.CHAUFFEUR, TypeContrat.CDI,
                LocalDate.of(2024, 1, 1));
    }
}
