package ma.translogix.controller.dispatcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/** A relative moment starts with a capital on its own, and in lower case inside a sentence. */
class DispatcherUiTest {

    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 12, 10);

    @Test
    void seulLeMomentCommenceParUneMajuscule() {
        assertEquals("Aujourd'hui 21:00",
                DispatcherUi.momentRelatif(LocalDateTime.of(2026, 12, 10, 21, 0), AUJOURDHUI));
        assertEquals("Demain 09:00",
                DispatcherUi.momentRelatif(LocalDateTime.of(2026, 12, 11, 9, 0), AUJOURDHUI));
    }

    @Test
    void dansUnePhraseLeMomentEstEnMinuscules() {
        assertEquals("aujourd'hui 21:00",
                DispatcherUi.momentDansPhrase(LocalDateTime.of(2026, 12, 10, 21, 0), AUJOURDHUI));
        assertEquals("hier 16:15",
                DispatcherUi.momentDansPhrase(LocalDateTime.of(2026, 12, 9, 16, 15), AUJOURDHUI));
    }

    @Test
    void uneDateResteTelleQuelle() {
        assertEquals("20/11/2026 09:00",
                DispatcherUi.momentDansPhrase(LocalDateTime.of(2026, 11, 20, 9, 0), AUJOURDHUI));
    }
}
