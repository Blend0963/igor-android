package work.igor.telephone

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

/** L'information du jour de la barre de la tablette (mur complet, L6) : l'heure et la date, en français. */
class BarreTabletteTest {
    @Test fun `l'heure et la date se disent en francais`() {
        val t = LocalDateTime.of(2026, 12, 13, 19, 30)
        assertEquals("19:30", JourTablette.heure(t))
        assertEquals("dimanche 13 décembre", JourTablette.date(t))
        assertEquals("07:05", JourTablette.heure(LocalDateTime.of(2027, 1, 1, 7, 5)))
        assertEquals("vendredi 1 janvier", JourTablette.date(LocalDateTime.of(2027, 1, 1, 7, 5)))
    }
}
