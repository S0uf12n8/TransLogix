package ma.translogix.model;

import java.util.List;

/** Job of an employee ([M2]). */
public enum Poste {
    CHAUFFEUR("Chauffeur"),
    ADMIN("Admin"),
    COMPTABLE("Comptable"),
    DISPATCHER("Dispatcher"),

    // Legacy jobs, no longer offered in the RH forms or the filters. They stay declared so the employees
    // saved before this list changed still load from MySQL (JdbcEmployeDao reads the stored enum name).
    AGENT_DEPOT("Agent de dépôt"),
    MECANICIEN("Mécanicien"),
    ADMINISTRATIF("Administratif");

    /** The four jobs offered in the RH screens, in display order. */
    public static final List<Poste> DISPONIBLES = List.of(CHAUFFEUR, ADMIN, COMPTABLE, DISPATCHER);

    private final String libelle;

    Poste(String libelle) {
        this.libelle = libelle;
    }

    public String getLibelle() {
        return libelle;
    }

    @Override
    public String toString() {
        return libelle;
    }
}
