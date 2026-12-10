package ma.translogix.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The RH job list: four available jobs, plus the legacy values kept for existing MySQL rows. */
class PosteTest {

    @Test
    void lesPostesDisponiblesSontLesQuatrePostesDuModuleRh() {
        assertEquals(List.of(Poste.CHAUFFEUR, Poste.ADMIN, Poste.COMPTABLE, Poste.DISPATCHER),
                Poste.DISPONIBLES);
        assertEquals(List.of("Chauffeur", "Admin", "Comptable", "Dispatcher"),
                Poste.DISPONIBLES.stream().map(Poste::getLibelle).toList());
    }

    @Test
    void lesAnciensPostesRestentLisiblesPourLesDonneesExistantes() {
        assertEquals("Agent de dépôt", Poste.AGENT_DEPOT.getLibelle());
        assertEquals("Mécanicien", Poste.MECANICIEN.getLibelle());
        assertEquals("Administratif", Poste.ADMINISTRATIF.getLibelle());
    }
}
