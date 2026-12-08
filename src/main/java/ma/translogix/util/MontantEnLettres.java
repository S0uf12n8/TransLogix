package ma.translogix.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * An amount in dirhams written in French words, for the sentence "Arrêtée la présente facture à la somme de …"
 * that closes a Moroccan invoice. Traditional spelling: hyphens below one hundred only, "et un" in 21 … 71,
 * "cents" and "quatre-vingts" plural only at the end of the number or before million / milliard.
 */
public final class MontantEnLettres {

    private static final String[] UNITES = {"zéro", "un", "deux", "trois", "quatre", "cinq", "six", "sept", "huit",
        "neuf", "dix", "onze", "douze", "treize", "quatorze", "quinze", "seize", "dix-sept", "dix-huit", "dix-neuf"};
    private static final String[] DIZAINES = {"", "", "vingt", "trente", "quarante", "cinquante", "soixante",
        "soixante", "quatre-vingt", "quatre-vingt"};

    private MontantEnLettres() {
    }

    /** "vingt-quatre mille dirhams et quarante centimes". Rounded to the centime. */
    public static String dirhams(BigDecimal montant) {
        if (montant == null || montant.signum() < 0) {
            throw new IllegalArgumentException("Montant positif attendu : " + montant);
        }
        BigDecimal arrondi = montant.setScale(2, RoundingMode.HALF_UP);
        long entier = arrondi.longValue();
        int centimes = arrondi.remainder(BigDecimal.ONE).movePointRight(2).intValue();
        String texte = nombre(entier) + (entier > 1 ? " dirhams" : " dirham");
        if (centimes > 0) {
            texte += " et " + nombre(centimes) + (centimes > 1 ? " centimes" : " centime");
        }
        return texte;
    }

    /** A whole number in words, 0 to 999 999 999 999. */
    public static String nombre(long n) {
        if (n < 0 || n > 999_999_999_999L) {
            throw new IllegalArgumentException("Nombre hors limites : " + n);
        }
        if (n == 0) {
            return UNITES[0];
        }
        StringBuilder texte = new StringBuilder();
        long milliards = n / 1_000_000_000L;
        long millions = n / 1_000_000L % 1000;
        long milliers = n / 1000 % 1000;
        long reste = n % 1000;
        if (milliards > 0) {
            ajouter(texte, centaines((int) milliards, true) + (milliards > 1 ? " milliards" : " milliard"));
        }
        if (millions > 0) {
            ajouter(texte, centaines((int) millions, true) + (millions > 1 ? " millions" : " million"));
        }
        if (milliers > 0) {
            // "mille", never "un mille"; "deux cent mille" (no plural before the invariable "mille").
            ajouter(texte, milliers == 1 ? "mille" : centaines((int) milliers, false) + " mille");
        }
        if (reste > 0) {
            ajouter(texte, centaines((int) reste, true));
        }
        return texte.toString();
    }

    private static void ajouter(StringBuilder texte, String morceau) {
        if (!texte.isEmpty()) {
            texte.append(' ');
        }
        texte.append(morceau);
    }

    /** 1 … 999. pluriel: "cents" / "quatre-vingts" may take their s (end of the number, or before million). */
    private static String centaines(int n, boolean pluriel) {
        int c = n / 100;
        int r = n % 100;
        StringBuilder texte = new StringBuilder();
        if (c > 0) {
            texte.append(c == 1 ? "cent" : UNITES[c] + " cent");
            if (c > 1 && r == 0 && pluriel) {
                texte.append('s');
            }
        }
        if (r > 0) {
            ajouter(texte, dizaines(r, pluriel));
        }
        return texte.toString();
    }

    /** 1 … 99. */
    private static String dizaines(int n, boolean pluriel) {
        if (n < 20) {
            return UNITES[n];
        }
        int d = n / 10;
        int u = n % 10;
        String base = DIZAINES[d];
        if (d == 7 || d == 9) { // soixante-dix …, quatre-vingt-dix …: the unit is counted from ten
            int suite = 10 + u;
            return base + (d == 7 && u == 1 ? " et " : "-") + UNITES[suite];
        }
        if (u == 0) {
            return d == 8 && pluriel ? base + "s" : base;
        }
        if (u == 1 && d != 8) {
            return base + " et un";
        }
        return base + "-" + UNITES[u];
    }
}
