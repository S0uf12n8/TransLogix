package ma.translogix.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

class MontantEnLettresTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "0|zéro",
        "1|un",
        "16|seize",
        "17|dix-sept",
        "21|vingt et un",
        "22|vingt-deux",
        "70|soixante-dix",
        "71|soixante et onze",
        "77|soixante-dix-sept",
        "80|quatre-vingts",
        "81|quatre-vingt-un",
        "91|quatre-vingt-onze",
        "99|quatre-vingt-dix-neuf",
        "100|cent",
        "101|cent un",
        "200|deux cents",
        "280|deux cent quatre-vingts",
        "1000|mille",
        "1001|mille un",
        "2000|deux mille",
        "80000|quatre-vingt mille",
        "200000|deux cent mille",
        "21052|vingt et un mille cinquante-deux",
        "1000000|un million",
        "200000000|deux cents millions",
        "3000000000|trois milliards"
    })
    void nombresEnToutesLettres(long n, String attendu) {
        assertEquals(attendu, MontantEnLettres.nombre(n));
    }

    @Test
    void montantsEnDirhamsEtCentimes() {
        assertEquals("vingt-quatre mille dirhams", MontantEnLettres.dirhams(new BigDecimal("24000.00")));
        assertEquals("un dirham et un centime", MontantEnLettres.dirhams(new BigDecimal("1.01")));
        // An invoice of the demo seed: 21 052,63 HT + 14 % = 23 999,99 TTC.
        assertEquals("vingt-trois mille neuf cent quatre-vingt-dix-neuf dirhams et quatre-vingt-dix-neuf centimes",
                MontantEnLettres.dirhams(new BigDecimal("23999.99")));
        assertEquals("deux dirhams", MontantEnLettres.dirhams(new BigDecimal("1.999"))); // rounded to the centime
    }

    @Test
    void montantNegatifRefuse() {
        assertThrows(IllegalArgumentException.class, () -> MontantEnLettres.dirhams(new BigDecimal("-1")));
    }
}
