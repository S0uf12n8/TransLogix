package ma.translogix.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import ma.translogix.dao.ClientDao;
import ma.translogix.dao.CritereFacture;
import ma.translogix.dao.FactureDao;
import ma.translogix.dao.PaiementDao;
import ma.translogix.dao.UniteDeTravail;
import ma.translogix.model.Client;
import ma.translogix.model.Facture;
import ma.translogix.model.Mission;
import ma.translogix.model.ModePaiement;
import ma.translogix.model.Paiement;
import ma.translogix.model.StatutFacture;
import ma.translogix.model.StatutMission;
import ma.translogix.util.MontantEnLettres;
import ma.translogix.util.Recherche;
import ma.translogix.util.ValidationException;

/**
 * Business rules for invoices and payments. Issue [C3]. No JavaFX and no SQL here.
 * <ul>
 *   <li>Only a LIVREE mission is invoiced, once (cancelled invoice included); the client comes from the mission,
 *       and the mission then moves to FACTUREE through MissionService (promise 2).</li>
 *   <li>VAT 14 %, HALF_UP, 2 decimals; TTC = HT + VAT.</li>
 *   <li>Due date = emission date + payment delay (the client's delay unless another condition is chosen).</li>
 *   <li>"En retard" is computed (unpaid and past due), never stored.</li>
 *   <li>A payment sets PAYEE; a cancelled or already paid invoice cannot be paid.</li>
 *   <li>Creating an invoice (insert + mission FACTUREE) and recording a payment (insert + invoice PAYEE) each
 *       run in one {@link UniteDeTravail}: with MySQL, both writes are saved or neither is (#76).</li>
 * </ul>
 */
public class FactureService {
    /** Moroccan VAT rate on road transport, in percent. */
    public static final BigDecimal TAUX_TVA = new BigDecimal("14.00");

    private static final BigDecimal CENT = new BigDecimal("100");
    private static final Pattern NUMERO = Pattern.compile("FACT-(\\d{4})-(\\d{3,})");
    private static final Comparator<Facture> RECENTES_D_ABORD =
            Comparator.comparing(Facture::getDateEmission).thenComparing(Facture::getId).reversed();

    /** Figures of the comptable dashboard, all computed from the stored invoices and payments. */
    public record Synthese(BigDecimal chiffreAffairesMoisHT, int facturesDuMois, BigDecimal factureMoisTtc,
                           BigDecimal encaissementsMois, BigDecimal creancesEnRetard, int facturesEnRetard) {
    }

    /** One slice of the status pie chart, or one row of a status report. */
    public record Part(String libelle, long nombre) {
    }

    /** Monthly revenue, HT excluding cancelled invoices (same rule as {@link Synthese}). */
    public record ChiffreMensuel(YearMonth mois, BigDecimal montantHt) {
    }

    /** Aging bracket of an unpaid invoice, measured in calendar days past its due date. */
    public enum TrancheAge {
        NON_ECHUE("Non échues"),
        J1_A_30("1–30 j"),
        J31_A_60("31–60 j"),
        J61_A_90("61–90 j"),
        PLUS_DE_90("+90 j");

        private final String libelle;

        TrancheAge(String libelle) {
            this.libelle = libelle;
        }

        public String getLibelle() {
            return libelle;
        }

        /** Same limits as the aging computation; used by the page's bracket filter. */
        public static TrancheAge pourJours(long jours) {
            if (jours <= 0) {
                return NON_ECHUE;
            }
            if (jours <= 30) {
                return J1_A_30;
            }
            if (jours <= 60) {
                return J31_A_60;
            }
            if (jours <= 90) {
                return J61_A_90;
            }
            return PLUS_DE_90;
        }
    }

    /** One bar of the aging chart: invoice count and total TTC in that bracket. */
    public record TrancheAgee(TrancheAge tranche, int nombreFactures, BigDecimal montantTtc) {
    }

    /** One row of the "clients to chase" table, sorted most urgent first by the service. */
    public record ClientARelancer(Long clientId, String nomClient, String ice, int nombreFacturesEnRetard,
                                  BigDecimal totalDuTtc, LocalDate echeanceLaPlusAncienne, long joursDeRetard) {
    }

    /** All real figures of the "Créances & recouvrement" page, computed in one pass. */
    public record Recouvrement(List<TrancheAgee> tranches, List<ClientARelancer> clientsARelancer,
                               BigDecimal totalEnRetard, int nombreClientsARelancer, Long plusAncienDelaiJours) {
    }

    /** Mutable accumulator for the overdue invoices of one client. */
    private static final class SuiviClient {
        private final Client client;
        private int nombre;
        private BigDecimal total = BigDecimal.ZERO.setScale(2);
        private LocalDate echeanceLaPlusAncienne;

        private SuiviClient(Client client) {
            this.client = client;
        }

        private void ajouter(Facture facture) {
            nombre++;
            total = total.add(montantTtc(facture));
            LocalDate echeance = facture.getDateEcheance();
            if (echeance != null
                    && (echeanceLaPlusAncienne == null || echeance.isBefore(echeanceLaPlusAncienne))) {
                echeanceLaPlusAncienne = echeance;
            }
        }
    }

    private final FactureDao dao;
    private final ClientDao clientDao;
    private final PaiementDao paiementDao;
    private final MissionService missions;
    private final Clock horloge;
    private final UniteDeTravail unite;

    /** In memory (tests): units run one at a time under the application-wide lock. */
    public FactureService(FactureDao dao, ClientDao clientDao, PaiementDao paiementDao, MissionService missions,
                          Clock horloge) {
        this(dao, clientDao, paiementDao, missions, horloge, UniteDeTravail.verrouLocal());
    }

    /** {@code unite} must be the same kind as the DAOs: {@code JdbcUniteDeTravail} with the JDBC DAOs. */
    public FactureService(FactureDao dao, ClientDao clientDao, PaiementDao paiementDao, MissionService missions,
                          Clock horloge, UniteDeTravail unite) {
        this.dao = dao;
        this.clientDao = clientDao;
        this.paiementDao = paiementDao;
        this.missions = missions;
        this.horloge = horloge;
        this.unite = unite;
    }

    /** VAT of an amount excluding tax, at 14 %, rounded HALF_UP to 2 decimals. */
    public static BigDecimal calculerTva(BigDecimal montantHT) {
        return arrondir(montantHT).multiply(TAUX_TVA).divide(CENT, 2, RoundingMode.HALF_UP);
    }

    /** HT + VAT, 2 decimals. */
    public static BigDecimal calculerTtc(BigDecimal montantHT) {
        return arrondir(montantHT).add(calculerTva(montantHT));
    }

    /** All invoices, newest first. */
    public List<Facture> lister() {
        return dao.findAll().stream().sorted(RECENTES_D_ABORD).toList();
    }

    /**
     * Invoices matching every supplied criterion, newest first. "En retard" is a displayed status,
     * not a stored one, so the last check uses {@link #libelleStatut(Facture)}; the DAO receives only
     * the stored statuses it can express in SQL.
     */
    public List<Facture> rechercher(CritereFacture critere) {
        CritereFacture c = critere == null ? CritereFacture.TOUT : critere;
        List<Long> idsClients = new ArrayList<>();
        if (c.motCle() != null && !c.motCle().isBlank()) {
            for (Client client : clientDao.findAll()) {
                if (Recherche.correspond(c.motCle(), client.getNom(), client.getIce(), client.getTelephone())) {
                    idsClients.add(client.getId());
                }
            }
        }
        String statutStocke = "En retard".equals(c.statut()) ? null : c.statut();
        CritereFacture pourDao = new CritereFacture(c.motCle(), idsClients, c.clientId(), statutStocke,
                c.du(), c.au(), c.montantMin(), c.montantMax());
        return dao.search(pourDao).stream()
                .filter(f -> c.statut() == null || c.statut().equals(libelleStatut(f)))
                .sorted(RECENTES_D_ABORD)
                .toList();
    }

    public List<Facture> dernieres(int n) {
        return lister().stream().limit(n).toList();
    }

    public Facture trouver(Long id) {
        return dao.findById(id).orElseThrow(() -> new ValidationException("Facture introuvable."));
    }

    /** Delivered missions without an invoice yet: what the "Créer une facture" dialog offers. */
    public List<Mission> missionsAFacturer() {
        return missions.lister().stream()
                .filter(m -> m.getStatut() == StatutMission.LIVREE)
                .filter(m -> dao.findByMission(m.getId()).isEmpty())
                .toList();
    }

    /** Invoices a delivered mission, dated today. delaiJours null means "the client's payment delay". */
    public Facture creer(Long missionId, BigDecimal montantHT, Integer delaiJours) {
        return creer(missionId, montantHT, delaiJours, aujourdhui());
    }

    /** Same, with an explicit emission date (demo seed data). The invoice and the FACTUREE mark are one unit. */
    public Facture creer(Long missionId, BigDecimal montantHT, Integer delaiJours, LocalDate dateEmission) {
        return unite.executer(() -> creerDansUnite(missionId, montantHT, delaiJours, dateEmission));
    }

    private Facture creerDansUnite(Long missionId, BigDecimal montantHT, Integer delaiJours,
                                   LocalDate dateEmission) {
        if (missionId == null) {
            throw new ValidationException("Choisissez une mission livrée.");
        }
        Mission mission = missions.trouver(missionId);
        dao.findByMission(missionId).ifPresent(f -> {
            throw new ValidationException("La mission " + mission.getReference() + " est déjà facturée ("
                    + f.getNumero() + ").");
        });
        if (mission.getStatut() != StatutMission.LIVREE) {
            throw new ValidationException("Seule une mission livrée peut être facturée (" + mission.getReference()
                    + " est « " + mission.getStatut().getLibelle() + " »).");
        }
        Client client = clientDao.findById(mission.getClientId())
                .orElseThrow(() -> new ValidationException("Client introuvable."));
        if (montantHT == null || montantHT.signum() <= 0) {
            throw new ValidationException("Le montant HT doit être supérieur à 0.");
        }
        int delai = delaiJours == null ? client.getDelaiPaiementJours() : delaiJours;
        if (delai < 0) {
            throw new ValidationException("Le délai de paiement ne peut pas être négatif.");
        }
        Facture facture = new Facture();
        facture.setNumero(prochainNumero(dateEmission.getYear()));
        facture.setClientId(client.getId());
        facture.setMissionId(mission.getId());
        facture.setReferenceTrajet(mission.getReference());
        facture.setMontantHT(arrondir(montantHT));
        facture.setTauxTva(TAUX_TVA);
        facture.setMontantTva(calculerTva(montantHT));
        facture.setMontantTtc(calculerTtc(montantHT));
        facture.setDateEmission(dateEmission);
        facture.setDateEcheance(dateEmission.plusDays(delai));
        facture.setStatut(StatutFacture.EN_ATTENTE);
        // Same unit: if marking the mission fails, the invoice insert is rolled back (MySQL).
        Facture enregistree = dao.save(facture);
        missions.marquerFacturee(mission.getId());
        return enregistree;
    }

    /** Records the client's payment; the invoice becomes PAYEE. The payment and the PAYEE mark are one unit. */
    public Paiement enregistrerPaiement(Long factureId, ModePaiement mode, String reference, LocalDate date) {
        return unite.executer(() -> enregistrerPaiementDansUnite(factureId, mode, reference, date));
    }

    private Paiement enregistrerPaiementDansUnite(Long factureId, ModePaiement mode, String reference,
                                                  LocalDate date) {
        Facture facture = trouver(factureId);
        if (facture.getStatut() == StatutFacture.ANNULEE) {
            throw new ValidationException("Une facture annulée ne peut pas être réglée.");
        }
        if (facture.getStatut() == StatutFacture.PAYEE) {
            throw new ValidationException("La facture " + facture.getNumero() + " est déjà réglée.");
        }
        if (mode == null) {
            throw new ValidationException("Choisissez le mode de paiement.");
        }
        if (reference == null || reference.isBlank()) {
            throw new ValidationException("Le numéro de pièce est obligatoire.");
        }
        if (date == null) {
            throw new ValidationException("La date d'encaissement est obligatoire.");
        }
        if (date.isAfter(aujourdhui())) {
            throw new ValidationException("La date d'encaissement ne peut pas être dans le futur.");
        }
        if (date.isBefore(facture.getDateEmission())) {
            throw new ValidationException("La date d'encaissement est antérieure à la date d'émission.");
        }
        Paiement paiement = paiementDao.save(new Paiement(null, factureId, mode, reference.trim(), date));
        facture.setStatut(StatutFacture.PAYEE);
        dao.update(facture);
        return paiement;
    }

    /** Cancels an unpaid invoice (kept for history, never deleted). */
    public void annuler(Long factureId) {
        Facture facture = trouver(factureId);
        if (facture.getStatut() == StatutFacture.PAYEE) {
            throw new ValidationException("Une facture réglée ne peut pas être annulée.");
        }
        facture.setStatut(StatutFacture.ANNULEE);
        dao.update(facture);
    }

    /** Payments recorded for one invoice, oldest first. Read-only: a payment is never edited or deleted. */
    public List<Paiement> paiementsDe(Long factureId) {
        return paiementDao.findByFacture(factureId);
    }

    /** All recorded payments (newest first), for reports. Read-only: a payment is never edited or deleted. */
    public List<Paiement> paiements() {
        return paiementDao.findAll().stream()
                .sorted(Comparator.comparing(Paiement::getDate, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(Paiement::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    /**
     * Everything a printed invoice shows. client and mission are null only if they were deleted from the
     * database after the invoice was issued: the invoice keeps its own number, amounts and trip reference.
     */
    public record DocumentFacture(Facture facture, Client client, Mission mission, List<Paiement> paiements,
                                  String statut, String totalEnLettres) {
    }

    /** The data of one invoice for printing, with the TTC amount in words. */
    public DocumentFacture document(Long factureId) {
        Facture f = trouver(factureId);
        Client client = f.getClientId() == null ? null : clientDao.findById(f.getClientId()).orElse(null);
        Mission mission;
        try {
            mission = missions.trouver(f.getMissionId());
        } catch (ValidationException e) {
            mission = null;
        }
        return new DocumentFacture(f, client, mission, paiementsDe(factureId), libelleStatut(f),
                MontantEnLettres.dirhams(f.getMontantTtc()));
    }

    /** Unpaid and past its due date. Computed every time, never stored. */
    public boolean estEnRetard(Facture facture) {
        return facture.getStatut() == StatutFacture.EN_ATTENTE && facture.getDateEcheance().isBefore(aujourdhui());
    }

    /** Status shown to the user: "En retard" for an overdue EN_ATTENTE invoice, otherwise the stored status. */
    public String libelleStatut(Facture facture) {
        return estEnRetard(facture) ? "En retard" : facture.getStatut().getLibelle();
    }

    public Synthese synthese() {
        YearMonth mois = YearMonth.from(aujourdhui());
        List<Facture> toutes = dao.findAll();
        List<Facture> duMois = toutes.stream()
                .filter(f -> f.getStatut() != StatutFacture.ANNULEE)
                .filter(f -> YearMonth.from(f.getDateEmission()).equals(mois))
                .toList();
        List<Facture> enRetard = toutes.stream().filter(this::estEnRetard).toList();
        BigDecimal encaisse = paiementDao.findAll().stream()
                .filter(p -> YearMonth.from(p.getDate()).equals(mois))
                .map(p -> trouver(p.getFactureId()).getMontantTtc())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Synthese(
                somme(duMois, Facture::getMontantHT), duMois.size(), somme(duMois, Facture::getMontantTtc),
                encaisse, somme(enRetard, Facture::getMontantTtc), enRetard.size());
    }

    /**
     * Balance âgée des factures impayées et liste des clients à relancer. Les factures et les clients ne sont lus
     * qu'une seule fois. Seules les factures EN_ATTENTE comptent : une facture réglée ou annulée n'est plus une créance.
     */
    public Recouvrement recouvrement() {
        LocalDate aujourdHui = aujourdhui();
        Map<Long, Client> clientsParId = new HashMap<>();
        for (Client client : clientDao.findAll()) {
            clientsParId.put(client.getId(), client);
        }

        Map<TrancheAge, Integer> comptes = new EnumMap<>(TrancheAge.class);
        Map<TrancheAge, BigDecimal> montants = new EnumMap<>(TrancheAge.class);
        for (TrancheAge tranche : TrancheAge.values()) {
            comptes.put(tranche, 0);
            montants.put(tranche, BigDecimal.ZERO.setScale(2));
        }

        Map<Long, SuiviClient> suivis = new HashMap<>();
        for (Facture facture : dao.findAll()) {
            if (facture.getStatut() != StatutFacture.EN_ATTENTE) {
                continue;
            }
            long jours = joursDeRetard(facture, aujourdHui);
            TrancheAge tranche = TrancheAge.pourJours(jours);
            comptes.merge(tranche, 1, Integer::sum);
            montants.merge(tranche, montantTtc(facture), BigDecimal::add);
            if (jours > 0 && facture.getClientId() != null) {
                Long clientId = facture.getClientId();
                Client client = clientsParId.get(clientId);
                suivis.computeIfAbsent(clientId, id -> new SuiviClient(client)).ajouter(facture);
            }
        }

        List<TrancheAgee> tranches = new ArrayList<>();
        for (TrancheAge tranche : TrancheAge.values()) {
            tranches.add(new TrancheAgee(tranche, comptes.get(tranche), arrondir(montants.get(tranche))));
        }

        List<ClientARelancer> clients = new ArrayList<>();
        BigDecimal totalEnRetard = BigDecimal.ZERO.setScale(2);
        Long plusAncienDelai = null;
        for (SuiviClient suivi : suivis.values()) {
            long jours = ChronoUnit.DAYS.between(suivi.echeanceLaPlusAncienne, aujourdHui);
            Client client = suivi.client;
            clients.add(new ClientARelancer(
                    client == null ? null : client.getId(),
                    client == null ? "Client inconnu" : client.getNom(),
                    client == null ? null : client.getIce(),
                    suivi.nombre,
                    arrondir(suivi.total),
                    suivi.echeanceLaPlusAncienne,
                    jours));
            totalEnRetard = totalEnRetard.add(suivi.total);
            if (plusAncienDelai == null || jours > plusAncienDelai) {
                plusAncienDelai = jours;
            }
        }
        clients.sort(Comparator
                .comparingLong(ClientARelancer::joursDeRetard).reversed()
                .thenComparing((a, b) -> b.totalDuTtc().compareTo(a.totalDuTtc()))
                .thenComparing(c -> c.nomClient() == null ? "" : c.nomClient(), String.CASE_INSENSITIVE_ORDER));

        return new Recouvrement(List.copyOf(tranches), List.copyOf(clients), arrondir(totalEnRetard),
                clients.size(), plusAncienDelai);
    }

    /**
     * Invoice counts for the status pie chart. "En retard" is a displayed status computed from the due date,
     * so it is counted here even though the enum has no such value. The order is the chart legend order.
     */
    public List<Part> facturesParStatut() {
        Map<String, Long> comptes = new LinkedHashMap<>();
        comptes.put(StatutFacture.PAYEE.getLibelle(), 0L);
        comptes.put(StatutFacture.EN_ATTENTE.getLibelle(), 0L);
        comptes.put("En retard", 0L);
        comptes.put(StatutFacture.ANNULEE.getLibelle(), 0L);
        for (Facture facture : dao.findAll()) {
            comptes.merge(libelleStatut(facture), 1L, Long::sum);
        }
        return comptes.entrySet().stream().map(e -> new Part(e.getKey(), e.getValue())).toList();
    }

    /**
     * Monthly revenue over the last {@code nombreMois} months (current month included), in chronological order.
     * Months without invoices are returned with zero so the bar chart keeps a regular time axis. Cancelled
     * invoices never count; a paid invoice is not added twice (payments are not revenue).
     */
    public List<ChiffreMensuel> chiffreAffairesParMois(int nombreMois) {
        int nb = Math.max(1, Math.min(nombreMois, 24));
        YearMonth courant = YearMonth.from(aujourdhui());
        YearMonth debut = courant.minusMonths(nb - 1L);
        Map<YearMonth, BigDecimal> totaux = new TreeMap<>();
        for (int i = 0; i < nb; i++) {
            totaux.put(debut.plusMonths(i), BigDecimal.ZERO.setScale(2));
        }
        for (Facture facture : dao.findAll()) {
            if (facture.getStatut() == StatutFacture.ANNULEE || facture.getDateEmission() == null
                    || facture.getMontantHT() == null) {
                continue;
            }
            YearMonth mois = YearMonth.from(facture.getDateEmission());
            if (!mois.isBefore(debut) && !mois.isAfter(courant)) {
                totaux.merge(mois, facture.getMontantHT(), BigDecimal::add);
            }
        }
        return totaux.entrySet().stream().map(e -> new ChiffreMensuel(e.getKey(), e.getValue())).toList();
    }

    /** FACT-YYYY-NNN: highest number of that year + 1. */
    private String prochainNumero(int annee) {
        int max = 0;
        for (Facture f : dao.findAll()) {
            Matcher m = NUMERO.matcher(f.getNumero());
            if (m.matches() && Integer.parseInt(m.group(1)) == annee) {
                max = Math.max(max, Integer.parseInt(m.group(2)));
            }
        }
        return String.format("FACT-%d-%03d", annee, max + 1);
    }

    private LocalDate aujourdhui() {
        return LocalDate.now(horloge);
    }

    /** Negative or zero: the due date is today or later, so the invoice is not overdue yet. */
    private static long joursDeRetard(Facture facture, LocalDate aujourdHui) {
        if (facture.getDateEcheance() == null) {
            return 0;
        }
        return ChronoUnit.DAYS.between(facture.getDateEcheance(), aujourdHui);
    }

    private static BigDecimal montantTtc(Facture facture) {
        return facture.getMontantTtc() == null ? BigDecimal.ZERO.setScale(2) : facture.getMontantTtc();
    }

    private static BigDecimal arrondir(BigDecimal montant) {
        return montant.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal somme(List<Facture> factures, Function<Facture, BigDecimal> champ) {
        return factures.stream().map(champ).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
