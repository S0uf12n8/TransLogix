package ma.translogix.chauffeur;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Intégration vue/contrôleur sans FXMLLoader : on vérifie le XML, le contrôleur Chauffeur visé et
 * l'existence réelle de chaque méthode onAction. Aucun toolkit JavaFX n'est démarré (CI headless).
 */
class ChauffeurFxmlWiringTest {

    private static final String RACINE = "/ma/translogix/fxml/chauffeur/";
    private static final String NS_FX = "http://javafx.com/fxml/1";
    private static final String CONTROLEURS = "ma.translogix.controller.chauffeur.";

    private static final List<String> ECRANS = List.of(
            "dashboard.fxml", "missions.fxml", "expenses.fxml", "profile.fxml", "incidents.fxml",
            "notifications.fxml", "mission-detail.fxml", "pod.fxml", "inspection.fxml", "chat.fxml",
            "exceptional.fxml", "history.fxml",
            "components/InfoBlock.fxml", "components/InspectionItem.fxml", "components/MissionStep.fxml",
            "components/NotificationItem.fxml", "modals/ExpenseModal.fxml", "modals/IncidentModal.fxml");

    @Test
    void tousLesFxmlChauffeurSontValidesEtChaqueActionExisteDansSonControleur() throws Exception {
        for (String chemin : ECRANS) {
            Document document = lire(chemin);
            String controleur = document.getDocumentElement().getAttributeNS(NS_FX, "controller");

            assertTrue(controleur.startsWith(CONTROLEURS), chemin + " pointe hors du périmètre Chauffeur");
            Class<?> type = Class.forName(controleur, false, getClass().getClassLoader());
            Set<String> methodes = Arrays.stream(type.getDeclaredMethods())
                    .map(Method::getName).collect(Collectors.toSet());

            for (String action : actions(document.getDocumentElement())) {
                assertTrue(methodes.contains(action), chemin + " : #" + action + " absent de " + controleur);
            }
        }
    }

    @Test
    void lesFxEidsDesFiltresEtDesErreursSontCablesDansLeurControleur() throws Exception {
        assertFxEid("missions.fxml", "emptyState", "MissionsController");
        assertFxEid("missions.fxml", "searchField", "MissionsController");
        assertFxEid("history.fxml", "histStatus", "HistoryController");
        assertFxEid("history.fxml", "histSearch", "HistoryController");
        assertFxEid("profile.fxml", "docsBox", "ProfileController");
        assertFxEid("pod.fxml", "podMission", "PodController");
        assertFxEid("notifications.fxml", "notifList", "NotificationsController");
    }

    private static void assertFxEid(String fxml, String id, String controleur) throws Exception {
        Document document = lire(fxml);
        List<String> ids = new ArrayList<>();
        collecte(document.getDocumentElement(), "id", ids);
        assertTrue(ids.contains(id), fxml + " : fx:id=\"" + id + "\" manquant");

        Class<?> type = Class.forName(CONTROLEURS + controleur, false,
                ChauffeurFxmlWiringTest.class.getClassLoader());
        assertNotNull(type.getDeclaredField(id), controleur + " : champ @" + id + " manquant");
    }

    private static Document lire(String chemin) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        try (InputStream in = ChauffeurFxmlWiringTest.class.getResourceAsStream(RACINE + chemin)) {
            assertNotNull(in, "Ressource introuvable : " + chemin);
            return factory.newDocumentBuilder().parse(in);
        }
    }

    private static List<String> actions(Element racine) {
        List<String> resultat = new ArrayList<>();
        collecte(racine, "onAction", resultat);
        return resultat.stream().map(v -> v.startsWith("#") ? v.substring(1) : v).toList();
    }

    /** Collecte récursivement les attributs fx:id ou onAction (sans namespace pour ce dernier). */
    private static void collecte(Node noeud, String attribut, List<String> resultat) {
        if (noeud instanceof Element element) {
            if ("id".equals(attribut)) {
                String valeur = element.getAttributeNS(NS_FX, attribut);
                if (!valeur.isEmpty()) resultat.add(valeur);
            } else if (element.hasAttribute(attribut)) {
                String valeur = element.getAttribute(attribut).trim();
                if (!valeur.isEmpty()) resultat.add(valeur);
            }
        }
        NodeList enfants = noeud.getChildNodes();
        for (int i = 0; i < enfants.getLength(); i++) {
            collecte(enfants.item(i), attribut, resultat);
        }
    }
}
