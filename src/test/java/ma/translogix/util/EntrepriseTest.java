package ma.translogix.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Properties;
import org.junit.jupiter.api.Test;

class EntrepriseTest {

    @Test
    void seulsLesIdentifiantsRemplisSontImprimes() {
        Properties p = new Properties();
        p.setProperty("nom", " Atlas Fret ");
        p.setProperty("ice", "001234567000089");
        p.setProperty("rc", "  ");
        p.setProperty("patente", "45123");
        p.setProperty("email", "contact@atlasfret.ma");

        Entreprise e = Entreprise.depuis(p);

        assertEquals("Atlas Fret", e.nom());
        assertEquals("ICE 001234567000089 · Patente 45123", e.mentionsLegales());
        assertEquals("contact@atlasfret.ma", e.contact());
    }

    @Test
    void sansFichierLeNomParDefautEstTransLogixEtRienNEstInvente() {
        Entreprise e = Entreprise.depuis(new Properties());

        assertEquals("TransLogix", e.nom());
        assertEquals("", e.mentionsLegales());
        assertEquals("", e.contact());
    }

    @Test
    void leFichierLivreSeLitEnUtf8() {
        Entreprise e = Entreprise.chargee();

        assertEquals("TransLogix", e.nom());
        assertEquals("Transport routier de marchandises", e.activite());
    }
}
