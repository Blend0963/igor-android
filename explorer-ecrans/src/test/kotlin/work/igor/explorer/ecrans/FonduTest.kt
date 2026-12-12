package work.igor.explorer.ecrans

import org.junit.Assert.assertEquals
import org.junit.Test
import work.igor.commun.explorer.Eclairage
import work.igor.explorer.ecrans.ui.Fondu

/** Le fondu du croquis 119 : le noir d'Igor qui descend sur la carte sous les cases, plus fort le jour que la nuit. */
class FonduTest {
    private fun arrets(l: List<Pair<Float, Float>>) = l.map { (f, a) -> Math.round(f * 100) / 100f to Math.round(a * 1000) / 1000f }

    @Test fun `the strength follows the light shown - day, dawn, dusk, night`() {
        assertEquals(0.82f, Fondu.forceFondu(Eclairage.JOUR), 1e-6f)
        assertEquals(0.72f, Fondu.forceFondu(Eclairage.AUBE), 1e-6f)
        assertEquals(0.60f, Fondu.forceFondu(Eclairage.CREPUSCULE), 1e-6f)
        assertEquals(0.50f, Fondu.forceFondu(Eclairage.NUIT), 1e-6f)
        // Pas encore de lumière (avant la première résolution) : le plus doux, celui de la nuit.
        assertEquals(0.50f, Fondu.forceFondu(null), 1e-6f)
        assertEquals(0.50f, Fondu.forceFondu(Eclairage.AUTO), 1e-6f)
    }

    @Test fun `the phone - top and bottom, the middle of the map left clear`() {
        val k = 0.82f
        assertEquals(
            listOf(0f to 0.82f, 0.13f to 0.451f, 0.30f to 0f, 0.62f to 0f, 0.84f to 0.451f, 1f to 0.82f),
            arrets(Fondu.vertical(k, large = false)),
        )
    }

    @Test fun `the car unit - the top softer, the bottom full`() {
        val k = 0.5f
        assertEquals(
            listOf(0f to 0.35f, 0.13f to 0.193f, 0.30f to 0f, 0.62f to 0f, 0.84f to 0.275f, 1f to 0.5f),
            arrets(Fondu.vertical(k, large = true)),
        )
    }

    @Test fun `the car unit - also on the left, under the column`() {
        assertEquals(listOf(0f to 0.6f, 0.22f to 0.36f, 0.46f to 0f), arrets(Fondu.gauche(0.6f)))
    }

    @Test fun `the fade goes to Igor's black`() {
        assertEquals("#0F0E0D", Fondu.NOIR)
    }
}
