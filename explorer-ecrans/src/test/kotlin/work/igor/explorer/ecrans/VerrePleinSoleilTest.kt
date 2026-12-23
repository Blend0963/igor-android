package work.igor.explorer.ecrans

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.theme.ThemeIgor
import work.igor.explorer.ecrans.ui.Teinte

/** La barre et les boutons ronds sur la carte de jour de l'autoradio : lisibles même posés sur une rue toute blanche. */
class VerrePleinSoleilTest {
    private fun contraste(t: Teinte, encre: Color): Double {
        // Le pire endroit : la carte blanche derrière, sous le haut du dégradé (blanc à 15 %).
        val fond = Color(0x26FFFFFF).compositeOver(t.fume.compositeOver(Color.White))
        return ThemeIgor.contraste(encre.toArgb().toLong() and 0xFFFFFFFFL, fond.toArgb().toLong() and 0xFFFFFFFFL)
    }

    @Test fun `de jour sur l'autoradio, l'ecriture garde 4,5 pour 1`() {
        val t = Teinte.SOMBRE.surCarteClaire(autoradio = true)
        for (e in listOf(t.texte, t.pale, t.sourd)) assertTrue("${contraste(t, e)}", contraste(t, e) >= 4.5)
        // Encore un verre : la carte se devine derrière.
        assertTrue(t.fume.alpha < 0.9f)
    }

    @Test fun `la nuit et le telephone gardent le verre du croquis`() {
        assertEquals(Teinte.FUME, Teinte.SOMBRE.fume)
        assertEquals(Teinte.FUME, Teinte.SOMBRE.surCarteClaire().fume)
        assertEquals(Teinte.FUME, Teinte.SOMBRE.surCarteClaire(autoradio = true).opaque().fume)
    }
}
