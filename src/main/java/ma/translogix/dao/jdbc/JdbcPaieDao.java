package ma.translogix.dao.jdbc;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import ma.translogix.dao.PaieDao;
import ma.translogix.model.ModePaiementSalaire;
import ma.translogix.model.Paie;
import ma.translogix.model.StatutPaie;

/**
 * Payroll records in MySQL (table paies, see db/schema.sql). Same contract as InMemoryPaieDao.
 * Every query is a PreparedStatement with ? parameters, names its columns, and goes through
 * SqlErreurs so database errors reach the user in French. The month is stored as "YYYY-MM".
 */
public class JdbcPaieDao implements PaieDao {

    private static final String COLONNES = "id, numero, employe_id, periode, salaire_base, primes, deductions,"
            + " net, date_paiement, mode_paiement, reference, statut";
    private static final String SELECT = "SELECT " + COLONNES + " FROM paies";
    private static final String SELECT_TOUS = SELECT + " ORDER BY id";
    private static final String SELECT_PAR_ID = SELECT + " WHERE id = ?";
    private static final String SELECT_PAR_EMPLOYE_ET_PERIODE = SELECT + " WHERE employe_id = ? AND periode = ?";
    private static final String SELECT_PAR_NUMERO = SELECT + " WHERE numero = ?";
    private static final String INSERT = "INSERT INTO paies (numero, employe_id, periode, salaire_base, primes,"
            + " deductions, net, date_paiement, mode_paiement, reference, statut)"
            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String UPDATE = "UPDATE paies SET numero = ?, employe_id = ?, periode = ?, salaire_base = ?,"
            + " primes = ?, deductions = ?, net = ?, date_paiement = ?, mode_paiement = ?, reference = ?, statut = ?"
            + " WHERE id = ?";

    private final ConnexionBase base;

    public JdbcPaieDao(ConnexionBase base) {
        this.base = base;
    }

    @Override
    public Paie save(Paie paie) {
        return SqlErreurs.executer(() -> {
            try (Connection c = base.ouvrir();
                 PreparedStatement ps = c.prepareStatement(INSERT, Statement.RETURN_GENERATED_KEYS)) {
                remplir(ps, paie);
                ps.executeUpdate();
                try (ResultSet cles = ps.getGeneratedKeys()) {
                    cles.next();
                    paie.setId(cles.getLong(1));
                }
                return paie;
            }
        });
    }

    /** @throws IllegalArgumentException if no row has this id (same as the in-memory DAO) */
    @Override
    public void update(Paie paie) {
        int lignes = SqlErreurs.executer(() -> {
            try (Connection c = base.ouvrir(); PreparedStatement ps = c.prepareStatement(UPDATE)) {
                remplir(ps, paie);
                ps.setLong(12, paie.getId());
                return ps.executeUpdate();
            }
        });
        if (lignes == 0) {
            throw new IllegalArgumentException("Fiche de paie inconnue : " + paie.getId());
        }
    }

    @Override
    public List<Paie> findAll() {
        return SqlErreurs.executer(() -> {
            try (Connection c = base.ouvrir();
                 PreparedStatement ps = c.prepareStatement(SELECT_TOUS);
                 ResultSet rs = ps.executeQuery()) {
                List<Paie> resultat = new ArrayList<>();
                while (rs.next()) {
                    resultat.add(lire(rs));
                }
                return resultat;
            }
        });
    }

    @Override
    public Optional<Paie> findById(Long id) {
        return une(SELECT_PAR_ID, ps -> ps.setLong(1, id));
    }

    @Override
    public Optional<Paie> findByEmployeEtPeriode(Long employeId, YearMonth periode) {
        if (employeId == null || periode == null) {
            return Optional.empty();
        }
        return une(SELECT_PAR_EMPLOYE_ET_PERIODE, ps -> {
            ps.setLong(1, employeId);
            ps.setString(2, periode.toString());
        });
    }

    @Override
    public Optional<Paie> findByNumero(String numero) {
        if (numero == null) {
            return Optional.empty();
        }
        return une(SELECT_PAR_NUMERO, ps -> ps.setString(1, numero));
    }

    private interface Parametres {
        void appliquer(PreparedStatement ps) throws SQLException;
    }

    private Optional<Paie> une(String sql, Parametres parametres) {
        return SqlErreurs.executer(() -> {
            try (Connection c = base.ouvrir(); PreparedStatement ps = c.prepareStatement(sql)) {
                parametres.appliquer(ps);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(lire(rs)) : Optional.empty();
                }
            }
        });
    }

    /** Parameters 1 to 11, in the column order of INSERT and UPDATE. */
    private static void remplir(PreparedStatement ps, Paie p) throws SQLException {
        ps.setString(1, p.getNumero());
        ps.setLong(2, p.getEmployeId());
        ps.setString(3, p.getPeriode() == null ? null : p.getPeriode().toString());
        ps.setBigDecimal(4, p.getSalaireBase());
        ps.setBigDecimal(5, p.getPrimes());
        ps.setBigDecimal(6, p.getDeductions());
        ps.setBigDecimal(7, p.getNet());
        if (p.getDatePaiement() == null) {
            ps.setNull(8, Types.DATE);
        } else {
            ps.setDate(8, Date.valueOf(p.getDatePaiement()));
        }
        if (p.getModePaiement() == null) {
            ps.setNull(9, Types.VARCHAR);
        } else {
            ps.setString(9, p.getModePaiement().name());
        }
        if (p.getReference() == null) {
            ps.setNull(10, Types.VARCHAR);
        } else {
            ps.setString(10, p.getReference());
        }
        ps.setString(11, p.getStatut().name());
    }

    private static Paie lire(ResultSet rs) throws SQLException {
        Date date = rs.getDate("date_paiement");
        String mode = rs.getString("mode_paiement");
        return new Paie(rs.getLong("id"), rs.getString("numero"), rs.getLong("employe_id"),
                YearMonth.parse(rs.getString("periode")), rs.getBigDecimal("salaire_base"), rs.getBigDecimal("primes"),
                rs.getBigDecimal("deductions"), rs.getBigDecimal("net"), date == null ? null : date.toLocalDate(),
                mode == null ? null : ModePaiementSalaire.valueOf(mode), rs.getString("reference"),
                StatutPaie.valueOf(rs.getString("statut")));
    }
}
