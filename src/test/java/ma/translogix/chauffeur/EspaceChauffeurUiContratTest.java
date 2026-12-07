package ma.translogix.chauffeur;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import ma.translogix.model.StatutMission;
import org.junit.jupiter.api.Test;

/**
 * Contrat de la facade Chauffeur. La classe est chargée SANS initialisation : son bloc static
 * charge les polices JavaFX, ce qui ne doit jamais arriver dans un test headless. On vérifie
 * uniquement la présence de l'API de cache et de gestion d'erreurs introduite en Itération 3.
 */
class EspaceChauffeurUiContratTest {

    private static final String FACADE = "ma.translogix.controller.chauffeur.EspaceChauffeurUi";

    @Test
    void laFacadeExposeLesDonneesEtLesActionsDuChauffeur() throws Exception {
        Class<?> type = facade();

        verifierMethode(type, "chauffeur");
        verifierMethode(type, "documents");
        verifierMethode(type, "missions");
        verifierMethode(type, "erreur");
        verifierMethode(type, "erreurDocuments");
        verifierMethode(type, "reload");
        verifierMethode(type, "demarrer", String.class);
        verifierMethode(type, "livrer", String.class);
        verifierMethode(type, "avancerEtape", String.class);
        verifierMethode(type, "clientName", ma.translogix.model.Mission.class);
    }

    @Test
    void leCacheDuChauffeurEtDesErreursEstPresent() throws Exception {
        Class<?> type = facade();

        assertNotNull(type.getDeclaredField("charge"));
        assertNotNull(type.getDeclaredField("loadedForUserId"));
        assertNotNull(type.getDeclaredField("chauffeur"));
        assertNotNull(type.getDeclaredField("documents"));
        assertNotNull(type.getDeclaredField("missionsByRef"));
        assertNotNull(type.getDeclaredField("erreur"));
        assertNotNull(type.getDeclaredField("erreurDocuments"));
    }

    @Test
    void leChargementUniqueEtLaMiseAJourLocaleSontPrives() throws Exception {
        Class<?> type = facade();

        Method assureCharge = type.getDeclaredMethod("assureCharge");
        assertTrue(Modifier.isPrivate(assureCharge.getModifiers()), "assureCharge doit rester privé");

        Method appliqueStatut = type.getDeclaredMethod("appliquerStatut", String.class, StatutMission.class);
        assertTrue(Modifier.isPrivate(appliqueStatut.getModifiers()), "appliquerStatut doit rester privé");
    }

    private static Class<?> facade() throws ClassNotFoundException {
        return Class.forName(FACADE, false, EspaceChauffeurUiContratTest.class.getClassLoader());
    }

    private static void verifierMethode(Class<?> type, String nom, Class<?>... parametres)
            throws NoSuchMethodException {
        assertNotNull(type.getDeclaredMethod(nom, parametres), nom);
    }
}
