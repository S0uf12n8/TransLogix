package ma.translogix.dao.jdbc;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import ma.translogix.dao.VehiculeDao;
import ma.translogix.model.StatutVehicule;
import ma.translogix.model.Vehicule;

/**
 * Fleet vehicles in MySQL (table vehicules, see db/schema.sql). Same contract as InMemoryVehiculeDao.
 * Every query is a PreparedStatement with ? parameters, names its columns, and goes through
 * SqlErreurs so database errors reach the user in French.
 */
public class JdbcVehiculeDao implements VehiculeDao {

    private static final String COLONNES = "id, matricule, marque, modele, capacite_tonnes, statut";
    private static final String FROM = " FROM vehicules";
    private static final String SELECT_TOUS = "SELECT " + COLONNES + FROM + " ORDER BY matricule";
    private static final String SELECT_PAR_ID = "SELECT " + COLONNES + FROM + " WHERE id = ?";
    private static final String SELECT_PAR_MATRICULE = "SELECT " + COLONNES + FROM + " WHERE matricule = ?";
    private static final String INSERT = "INSERT INTO vehicules (matricule, marque, modele, capacite_tonnes, statut)"
            + " VALUES (?, ?, ?, ?, ?)";
    private static final String UPDATE = "UPDATE vehicules SET matricule = ?, marque = ?, modele = ?,"
            + " capacite_tonnes = ?, statut = ? WHERE id = ?";
    private static final String DELETE = "DELETE FROM vehicules WHERE id = ?";

    private final ConnexionBase base;

    public JdbcVehiculeDao(ConnexionBase base) {
        this.base = base;
    }

    @Override
    public Vehicule save(Vehicule vehicule) {
        return SqlErreurs.executer(() -> {
            try (Connection c = base.ouvrir();
                 PreparedStatement ps = c.prepareStatement(INSERT, Statement.RETURN_GENERATED_KEYS)) {
                remplir(ps, vehicule);
                ps.executeUpdate();
                try (ResultSet cles = ps.getGeneratedKeys()) {
                    cles.next();
                    vehicule.setId(cles.getLong(1));
                }
                return vehicule;
            }
        });
    }

    /** @throws IllegalArgumentException if no row has this id (same as the in-memory DAO) */
    @Override
    public void update(Vehicule vehicule) {
        int lignes = SqlErreurs.executer(() -> {
            try (Connection c = base.ouvrir(); PreparedStatement ps = c.prepareStatement(UPDATE)) {
                remplir(ps, vehicule);
                ps.setLong(6, vehicule.getId());
                return ps.executeUpdate();
            }
        });
        if (lignes == 0) {
            throw new IllegalArgumentException("Véhicule inconnu : " + vehicule.getId());
        }
    }

    @Override
    public List<Vehicule> findAll() {
        return SqlErreurs.executer(() -> {
            try (Connection c = base.ouvrir();
                 PreparedStatement ps = c.prepareStatement(SELECT_TOUS);
                 ResultSet rs = ps.executeQuery()) {
                List<Vehicule> resultat = new ArrayList<>();
                while (rs.next()) {
                    resultat.add(lire(rs));
                }
                return resultat;
            }
        });
    }

    @Override
    public Optional<Vehicule> findById(Long id) {
        return unSeul(SELECT_PAR_ID, ps -> ps.setLong(1, id));
    }

    @Override
    public Optional<Vehicule> findByMatricule(String matricule) {
        if (matricule == null || matricule.isBlank()) {
            return Optional.empty();
        }
        return unSeul(SELECT_PAR_MATRICULE, ps -> ps.setString(1, matricule));
    }

    @Override
    public void delete(Long id) {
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

    private Optional<Vehicule> unSeul(String sql, Parametres parametres) {
        return SqlErreurs.executer(() -> {
            try (Connection c = base.ouvrir(); PreparedStatement ps = c.prepareStatement(sql)) {
                parametres.appliquer(ps);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(lire(rs)) : Optional.empty();
                }
            }
        });
    }

    /** Parameters 1 to 5, in the column order of INSERT and UPDATE. */
    private static void remplir(PreparedStatement ps, Vehicule v) throws SQLException {
        ps.setString(1, v.getMatricule());
        if (v.getMarque() == null) {
            ps.setNull(2, Types.VARCHAR);
        } else {
            ps.setString(2, v.getMarque());
        }
        if (v.getModele() == null) {
            ps.setNull(3, Types.VARCHAR);
        } else {
            ps.setString(3, v.getModele());
        }
        ps.setBigDecimal(4, v.getCapaciteTonnes());
        ps.setString(5, v.getStatut() == null ? null : v.getStatut().name());
    }

    private static Vehicule lire(ResultSet rs) throws SQLException {
        Vehicule v = new Vehicule();
        v.setId(rs.getLong("id"));
        v.setMatricule(rs.getString("matricule"));
        v.setMarque(rs.getString("marque"));
        v.setModele(rs.getString("modele"));
        v.setCapaciteTonnes(rs.getBigDecimal("capacite_tonnes"));
        v.setStatut(StatutVehicule.valueOf(rs.getString("statut")));
        return v;
    }
}
