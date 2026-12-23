package work.igor.commun.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PalierVerreTest {
    private val R = ReglePalier

    @Test fun `le flou demande le niveau d'API et la capacite, les deux`() {
        assertEquals(PalierVerre.Flou, R.dessin(31) { true })
        assertEquals(PalierVerre.Flou, R.fenetres(36) { true })
        assertEquals(PalierVerre.Plein, R.dessin(33) { false })
        assertEquals(PalierVerre.Plein, R.fenetres(33) { false })
    }

    @Test fun `sous Android 12, rien n'est sonde`() {
        assertEquals(PalierVerre.Plein, R.dessin(30) { error("ne doit pas etre lu") })
        assertEquals(PalierVerre.Plein, R.fenetres(29) { error("ne doit pas etre lu") })
    }

    @Test fun `un autoradio qui ment sur son API reste plein, sans plantage`() {
        assertEquals(PalierVerre.Plein, R.dessin(33) { throw NoClassDefFoundError("android/graphics/RenderEffect") })
        assertEquals(PalierVerre.Plein, R.fenetres(33) { throw NoSuchMethodError("isCrossWindowBlurEnabled") })
        assertEquals(PalierVerre.Plein, R.dessin(33) { throw IllegalStateException() })
    }

    @Test fun `la ligne dit ce que l'appareil sait faire`() {
        assertEquals("API 33 · flou : oui", R.ligne(33, PalierVerre.Flou, PalierVerre.Flou))
        assertEquals("API 29 · flou : non", R.ligne(29, PalierVerre.Plein, PalierVerre.Plein))
        assertEquals("API 33 · flou : oui · entre fenêtres : non", R.ligne(33, PalierVerre.Flou, PalierVerre.Plein))
    }

    @Test fun `le volet est presque plein sans flou, et le flou part avant lui`() {
        val v = VerreAssistant
        assertEquals(0.94f, v.opacite(0f), 1e-4f)
        assertEquals(0.76f, v.opacite(1f), 1e-4f)
        assertEquals(24f, v.rayon(1f, 1f), 1e-4f)
        assertEquals(0f, v.rayon(1f, 0.5f), 1e-4f)
        assertEquals(0f, v.rayon(1f, 0.2f), 1e-4f)
        assertEquals(0f, v.rayon(0f, 1f), 1e-4f)
    }

    /** Le volet flou posé sur une page blanche : l'écriture secondaire garde 4,5:1. */
    @Test fun `lisible sur une page blanche`() {
        val gris = Math.round(0x18 * v0 + 255 * (1 - v0)).toInt()
        val fond = 0xFF000000L or (gris * 0x010101L)
        assertTrue("pale ${ThemeIgor.contraste(TextesVolet.PALE, fond)}", ThemeIgor.contraste(TextesVolet.PALE, fond) >= 4.5)
        assertTrue("sourd ${ThemeIgor.contraste(TextesVolet.SOURD, fond)}", ThemeIgor.contraste(TextesVolet.SOURD, fond) >= 4.5)
        assertTrue("ambre ${ThemeIgor.contraste(TextesVolet.AMBRE, fond)}", ThemeIgor.contraste(TextesVolet.AMBRE, fond) >= 4.5)
        assertTrue("cyan ${ThemeIgor.contraste(TextesVolet.CYAN, fond)}", ThemeIgor.contraste(TextesVolet.CYAN, fond) >= 4.5)
    }
    private val v0 = VerreAssistant.OPACITE_FLOU
}
