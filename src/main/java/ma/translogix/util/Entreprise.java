package ma.translogix.util;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * The company that issues the invoices, read from {@code /ma/translogix/entreprise.properties}. Empty values are
 * allowed: a printed invoice only shows the identifiers that were really filled in.
 */
public record Entreprise(String nom, String activite, String adresse, String telephone, String email, String ice,
                         String identifiantFiscal, String rc, String patente, String cnss, String rib) {

    private static final String FICHIER = "/ma/translogix/entreprise.properties";

    /** The configured company, or "TransLogix" alone if the file is missing or unreadable. */
    public static Entreprise chargee() {
        Properties p = new Properties();
        try (InputStream flux = Entreprise.class.getResourceAsStream(FICHIER)) {
            if (flux != null) {
                try (Reader lecteur = new InputStreamReader(flux, StandardCharsets.UTF_8)) {
                    p.load(lecteur);
                }
            }
        } catch (IOException e) {
            p.clear();
        }
        return depuis(p);
    }

    static Entreprise depuis(Properties p) {
        String nom = valeur(p, "nom");
        return new Entreprise(nom.isEmpty() ? "TransLogix" : nom, valeur(p, "activite"), valeur(p, "adresse"),
                valeur(p, "telephone"), valeur(p, "email"), valeur(p, "ice"), valeur(p, "identifiantFiscal"),
                valeur(p, "rc"), valeur(p, "patente"), valeur(p, "cnss"), valeur(p, "rib"));
    }

    /** "ICE 001… · IF … · RC …": only the identifiers that are filled in; empty when none is. */
    public String mentionsLegales() {
        List<String> morceaux = new ArrayList<>();
        ajouter(morceaux, "ICE", ice);
        ajouter(morceaux, "IF", identifiantFiscal);
        ajouter(morceaux, "RC", rc);
        ajouter(morceaux, "Patente", patente);
        ajouter(morceaux, "CNSS", cnss);
        return String.join(" · ", morceaux);
    }

    /** "Tél. … · email": the contact lines that are filled in. */
    public String contact() {
        List<String> morceaux = new ArrayList<>();
        ajouter(morceaux, "Tél.", telephone);
        if (!email.isEmpty()) {
            morceaux.add(email);
        }
        return String.join(" · ", morceaux);
    }

    private static void ajouter(List<String> morceaux, String libelle, String valeur) {
        if (!valeur.isEmpty()) {
            morceaux.add(libelle + " " + valeur);
        }
    }

    private static String valeur(Properties p, String cle) {
        String v = p.getProperty(cle);
        return v == null ? "" : v.trim();
    }
}
