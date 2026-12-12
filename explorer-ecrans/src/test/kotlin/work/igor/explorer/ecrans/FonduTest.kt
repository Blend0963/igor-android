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

    @Test fun `the phone - top and bottom, the middle of the map and the guidance arrow left clear`() {
        val k = 0.82f
        assertEquals(
            listOf(0f to 0.82f, 0.13f to 0.451f, 0.30f to 0f, 0.70f to 0f, 0.88f to 0.451f, 1f to 0.82f),
            arrets(Fondu.vertical(k, large = false)),
        )
    }

    @Test fun `the car unit - the top softer down to 22 percent, the bottom from 78 percent`() {
        val k = 0.5f
        assertEquals(
            listOf(0f to 0.35f, 0.22f to 0f, 0.78f to 0f, 1f to 0.5f),
            arrets(Fondu.vertical(k, large = true)),
        )
    }

    @Test fun `the car unit - also on the left, under the column`() {
        assertEquals(listOf(0f to 0.6f, 0.22f to 0.36f, 0.46f to 0f), arrets(Fondu.gauche(0.6f)))
    }

    /** L'opacité du fondu vertical à [f] (interpolée entre les arrêts, comme le dégradé). */
    private fun a(l: List<Pair<Float, Float>>, f: Float): Float {
        val avant = l.last { it.first <= f }; val apres = l.first { it.first >= f }
        if (apres.first == avant.first) return avant.second
        return avant.second + (apres.second - avant.second) * (f - avant.first) / (apres.first - avant.first)
    }

    @Test fun `the vehicle arrow, three quarters down, keeps its light`() {
        // L'autoradio : aucun voile ; le téléphone : un voile léger (0,55 k × 5/18 ≈ 0,15 k), au lieu de 0,325 k avant la relecture.
        assertEquals(0f, a(Fondu.vertical(0.82f, large = true), 0.75f), 0f)
        assertEquals(0.55f * 0.82f * 5f / 18f, a(Fondu.vertical(0.82f, large = false), 0.75f), 1e-4f)
        // Le centre de la carte, de 30 à 70 % au téléphone et de 22 à 78 % à l'autoradio, est en pleine lumière.
        for (f in listOf(0.30f, 0.5f, 0.70f)) assertEquals(0f, a(Fondu.vertical(0.82f, large = false), f), 0f)
        for (f in listOf(0.22f, 0.5f, 0.78f)) assertEquals(0f, a(Fondu.vertical(0.82f, large = true), f), 0f)
    }

    @Test fun `the fade goes to Igor's black`() {
        assertEquals("#0F0E0D", Fondu.NOIR)
    }
}
