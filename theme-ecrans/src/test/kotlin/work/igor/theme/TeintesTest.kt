package work.igor.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Test
import work.igor.commun.theme.ThemeIgor

/** Les couleurs Compose sont celles de ThemeIgor, sans recopie. */
class TeintesTest {
    @Test fun `les teintes viennent de ThemeIgor`() {
        assertEquals(ThemeIgor.TEXTE.toInt(), Teintes.texte.toArgb())
        assertEquals(ThemeIgor.PALE.toInt(), Teintes.pale.toArgb())
        assertEquals(ThemeIgor.SOURD.toInt(), Teintes.sourd.toArgb())
        assertEquals(ThemeIgor.ROUGE.toInt(), Teintes.rouge.toArgb())
        assertEquals(ThemeIgor.VIOLET.toInt(), Teintes.violet.toArgb())
        assertEquals(ThemeIgor.SARCELLE.toInt(), Teintes.sarcelle.toArgb())
        assertEquals(ThemeIgor.LISERE.toInt(), Teintes.lisere.toArgb())
    }

    @Test fun `une tuile allumée prend 30 pour cent de sa couleur`() {
        assertEquals(ThemeIgor.allume(ThemeIgor.AMBRE).toInt(), Teintes.allume(Teintes.ambre).toArgb())
        assertEquals(ThemeIgor.allume(0xFF336699L).toInt(), Teintes.allume(Color(0xFF336699)).toArgb())
    }

    @Test fun `le verre a deux arrêts, le fond trois`() {
        assertEquals(listOf(ThemeIgor.VERRE_HAUT.toInt(), ThemeIgor.VERRE_BAS.toInt()), Teintes.verre.map { it.toArgb() })
        assertEquals(3, Teintes.fond.size)
        assertEquals(3, Teintes.fondAutoradio.size)
    }
}
