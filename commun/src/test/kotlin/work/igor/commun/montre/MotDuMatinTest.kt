package work.igor.commun.montre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotDuMatinTest {
    private val mot = MotIgor("Nuit courte, gardez la sortie facile.", listOf("montre"), "2026-12-20")

    @Test fun `read aloud once a day, only when switched on and only the morning word of the day`() {
        assertTrue(MotDuMatin.aDire(allume = true, mot = mot, dejaDit = null, aujourdhui = "2026-12-20"))
        assertTrue(MotDuMatin.aDire(true, mot, "2026-12-19", "2026-12-20"))
        assertFalse(MotDuMatin.aDire(true, mot, "2026-12-20", "2026-12-20"))
        assertFalse(MotDuMatin.aDire(false, mot, null, "2026-12-20"))
        assertFalse(MotDuMatin.aDire(true, null, null, "2026-12-20"))
        // Un mot d'hier (cache, site lent) ne se dit pas aujourd'hui.
        assertFalse(MotDuMatin.aDire(true, mot.copy(date = "2026-12-19"), null, "2026-12-20"))
    }

    @Test fun `the sources are said in words`() {
        assertEquals("d'après la montre et la météo", MotDuMatin.sources(listOf("montre", "meteo")))
        assertEquals("d'après la montre, l'agenda et les séances", MotDuMatin.sources(listOf("montre", "agenda", "seances")))
        assertEquals(null, MotDuMatin.sources(emptyList()))
    }
}
