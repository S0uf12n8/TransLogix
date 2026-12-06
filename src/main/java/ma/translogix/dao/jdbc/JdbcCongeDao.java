package ma.translogix.dao.jdbc;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import ma.translogix.dao.CongeDao;
import ma.translogix.model.DemandeConge;
import ma.translogix.model.StatutConge;
import ma.translogix.model.TypeConge;

/**
 * Leave requests in MySQL (table conges, see db/schema.sql). Same contract as InMemoryCongeDao.
 * Every query is a PreparedStatement with ? parameters, names its columns, and goes through
 * SqlErreurs so database errors reach the user in French.
 */
public class JdbcCongeDao implements CongeDao {

    private static final String COLONNES =
            "id, employe_id, type, date_debut, date_fin, nb_jours, statut, motif, date_demande";
    private static final String SELECT_TOUS = "SELECT " + COLONNES + " FROM conges ORDER BY id";
    private static final String SELECT_PAR_ID = "SELECT " + COLONNES + " FROM conges WHERE id = ?";
    private static final String SELECT_PAR_EMPLOYE =
            "SELECT " + COLONNES + " FROM conges WHERE employe_id = ? ORDER BY id";
    private static final String SELECT_PAR_STATUT = "SELECT " + COLONNES + " FROM conges WHERE statut = ? ORDER BY id";
    private static final String INSERT = "INSERT INTO conges"
            + " (employe_id, type, date_debut, date_fin, nb_jours, statut, motif, date_demande)"
            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String UPDATE = "UPDATE conges SET employe_id = ?, type = ?, date_debut = ?, date_fin = ?,"
            + " nb_jours = ?, statut = ?, motif = ?, date_demande = ? WHERE id = ?";
    private static final String DELETE = "DELETE FROM conges WHERE id = ?";

    private final ConnexionBase base;

    public JdbcCongeDao(ConnexionBase base) {
        this.base = base;
    }

    @Override
    public List<DemandeConge> findAll() {
        return SqlErreurs.executer(() -> plusieurs(SELECT_TOUS, ps -> { }));
    }

    @Override
    public Optional<DemandeConge> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return SqlErreurs.executer(() -> unSeul(SELECT_PAR_ID, ps -> ps.setLong(1, id)));
    }

    @Override
    public List<DemandeConge> findByEmploye(Long employeId) {
        if (employeId == null) {
            return List.of();
        }
        return SqlErreurs.executer(() -> plusieurs(SELECT_PAR_EMPLOYE, ps -> ps.setLong(1, employeId)));
    }

    @Override
    public List<DemandeConge> findByStatut(StatutConge statut) {
        if (statut == null) {
            return List.of();
        }
        return SqlErreurs.executer(() -> plusieurs(SELECT_PAR_STATUT, ps -> ps.setString(1, statut.name())));
    }

    @Override
    public DemandeConge save(DemandeConge demande) {
        return SqlErreurs.executer(() -> {
            try (Connection c = base.ouvrir();
                 PreparedStatement ps = c.prepareStatement(INSERT, Statement.RETURN_GENERATED_KEYS)) {
                remplir(ps, demande);
                ps.executeUpdate();
                try (ResultSet cles = ps.getGeneratedKeys()) {
                    cles.next();
                    demande.setId(cles.getLong(1));
                }
                return demande;
            }
        });
    }

    /** @throws IllegalArgumentException if no row has this id (same as the in-memory DAO) */
    @Override
    public void update(DemandeConge demande) {
        Long id = demande.getId();
        if (id == null) {
            throw new IllegalArgumentException("Demande de congé inconnue : null");
        }
        int lignes = SqlErreurs.executer(() -> {
            try (Connection c = base.ouvrir(); PreparedStatement ps = c.prepareStatement(UPDATE)) {
                remplir(ps, demande);
                ps.setLong(9, id);
                return ps.executeUpdate();
            }
        });
        if (lignes == 0) {
            throw new IllegalArgumentException("Demande de congé inconnue : " + id);
        }
    }

    @Override
    public void delete(Long id) {
        if (id == null) {
            return;
        }
        SqlErreurs.executer(() -> {
            try (Connection c = base.ouvrir(); PreparedStatement ps = c.prepareStatement(DELETE)) {
                ps.setLong(1, id);
                return ps.executeUpdate();
            }
        });
    }

    @FunctionalInterface
    private interface Parametres {
        void appliquer(PreparedStatement ps) throws SQLException;
    }

    private Optional<DemandeConge> unSeul(String sql, Parametres parametres) throws SQLException {
        try (Connection c = base.ouvrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            parametres.appliquer(ps);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(lire(rs)) : Optional.empty();
            }
        }
    }

    private List<DemandeConge> plusieurs(String sql, Parametres parametres) throws SQLException {
        try (Connection c = base.ouvrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            parametres.appliquer(ps);
            try (ResultSet rs = ps.executeQuery()) {
                List<DemandeConge> resultat = new ArrayList<>();
                while (rs.next()) {
                    resultat.add(lire(rs));
                }
                return resultat;
            }
        }
    }

    /** Parameters 1 to 8, in the column order of INSERT and UPDATE. */
    private static void remplir(PreparedStatement ps, DemandeConge demande) throws SQLException {
        ps.setLong(1, demande.getEmployeId());
        ps.setString(2, demande.getType().name());
        ps.setDate(3, Date.valueOf(demande.getDateDebut()));
        ps.setDate(4, Date.valueOf(demande.getDateFin()));
        ps.setLong(5, demande.getNbJours());
        ps.setString(6, demande.getStatut().name());
        if (demande.getMotif() == null) {
            ps.setNull(7, Types.VARCHAR);
        } else {
            ps.setString(7, demande.getMotif());
        }
        ps.setDate(8, Date.valueOf(demande.getDateDemande()));
    }

    private static DemandeConge lire(ResultSet rs) throws SQLException {
        return new DemandeConge(rs.getLong("id"), rs.getLong("employe_id"),
                TypeConge.valueOf(rs.getString("type")), rs.getDate("date_debut").toLocalDate(),
                rs.getDate("date_fin").toLocalDate(), rs.getLong("nb_jours"),
                StatutConge.valueOf(rs.getString("statut")), rs.getString("motif"),
                rs.getDate("date_demande").toLocalDate());
    }
}
