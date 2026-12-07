package ma.translogix.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import ma.translogix.model.Depense;
import ma.translogix.model.GraviteIncident;
import ma.translogix.model.Incident;
import ma.translogix.model.Mission;
import ma.translogix.model.StatutDepense;
import ma.translogix.model.StatutMission;
import ma.translogix.model.TypeDepense;
import ma.translogix.model.TypeIncident;
import ma.translogix.service.DepenseService.CritereDepense;
import ma.translogix.util.ValidationException;

/**
 * What a driver sends from the road: incidents for the dispatcher, expense receipts for the accountant.
 * Only for the logged-in driver's own missions. Every rule stays in IncidentService and DepenseService, and
 * both write through their DAO, so the dispatcher's and the accountant's pages show exactly what was sent.
 */
public class DeclarationsChauffeurService {

    /** Missions a receipt can be attached to: started ones (a receipt cannot precede the mission). */
    private static final Set<StatutMission> MISSIONS_AVEC_RECUS =
            EnumSet.of(StatutMission.EN_COURS, StatutMission.LIVREE, StatutMission.FACTUREE);

    /** The KPI row of the driver's receipts page, from recorded receipts only. */
    public record SyntheseRecus(BigDecimal enAttente, BigDecimal valideCeMois) {
        public static final SyntheseRecus VIDE = new SyntheseRecus(BigDecimal.ZERO, BigDecimal.ZERO);
    }

    private final EspaceChauffeurService espace;
    private final IncidentService incidents;
    private final DepenseService depenses;
    private final Clock horloge;

    public DeclarationsChauffeurService(EspaceChauffeurService espace, IncidentService incidents,
                                        DepenseService depenses, Clock horloge) {
        this.espace = espace;
        this.incidents = incidents;
        this.depenses = depenses;
        this.horloge = horloge;
    }

    /** The driver's missions an incident can be declared for (IncidentService decides: planned or running). */
    public List<Mission> missionsPourIncident() {
        Set<Long> miennes = idsDeMesMissions();
        return incidents.missionsEligibles().stream().filter(m -> miennes.contains(m.getId())).toList();
    }

    /** The driver's incidents, newest first, with the status the dispatcher gives them. */
    public List<Incident> mesIncidents() {
        Set<Long> miennes = idsDeMesMissions();
        return incidents.lister().stream().filter(i -> miennes.contains(i.getMissionId())).toList();
    }

    /** Declares an incident on one of HIS missions, dated now; the dispatcher sees it at once. */
    public Incident signalerIncident(Long missionId, TypeIncident type, GraviteIncident gravite,
                                     String description, String localisation) {
        if (missionId == null) {
            throw new ValidationException("Choisissez la mission concernée.");
        }
        if (!idsDeMesMissions().contains(missionId)) {
            throw new ValidationException("Cette mission n'est pas affectée à votre compte.");
        }
        return incidents.declarer(missionId, type, gravite, description, localisation, LocalDateTime.now(horloge));
    }

    /** The driver's started missions (running, delivered or invoiced), most recent first. */
    public List<Mission> missionsPourRecu() {
        return espace.mesMissions().stream().filter(m -> MISSIONS_AVEC_RECUS.contains(m.getStatut())).toList();
    }

    /** The driver's receipts, most recent first, with the accountant's decision. */
    public List<Depense> mesRecus() {
        return depenses.rechercher(new CritereDepense(null, null, null, espace.chauffeur().getId(), null, null));
    }

    /**
     * Submits a receipt dated today for the accountant ("En attente"). DepenseService checks that the mission
     * is this driver's, the amount, the litres (fuel only) and duplicates.
     */
    public Depense soumettreRecu(Long missionId, TypeDepense type, String station, BigDecimal montant,
                                 BigDecimal litres) {
        if (missionId == null) {
            throw new ValidationException("Choisissez la mission concernée.");
        }
        return depenses.creer(missionId, espace.chauffeur().getId(), type, station, montant, litres,
                LocalDate.now(horloge));
    }

    /** Waiting amount (all) and amount validated this month, from the given receipts (the page's list). */
    public SyntheseRecus synthese(List<Depense> recus) {
        YearMonth ceMois = YearMonth.now(horloge);
        BigDecimal enAttente = recus.stream()
                .filter(d -> d.getStatut() == StatutDepense.EN_ATTENTE)
                .map(Depense::getMontant)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal valideCeMois = recus.stream()
                .filter(d -> d.getStatut() == StatutDepense.VALIDEE && YearMonth.from(d.getDate()).equals(ceMois))
                .map(Depense::getMontant)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new SyntheseRecus(enAttente, valideCeMois);
    }

    private Set<Long> idsDeMesMissions() {
        return espace.mesMissions().stream().map(Mission::getId).collect(Collectors.toSet());
    }
}
