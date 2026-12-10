package work.igor.telephone.coeur

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.telephone.IgorColors

/** Le menu « + » du fil (prendre une photo, joindre un fichier) : lisible, dans la palette d'Igor (défaut 15). */
class MenuPiecesCouleursTest {
    private fun contraste(a: Color, b: Color): Float {
        val (h, l) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (h + 0.05f) / (l + 0.05f)
    }

    @Test fun `le texte du menu se lit sur son fond`() {
        assertTrue(contraste(MenuIgor.texte, MenuIgor.fond) >= 4.5f)
        assertTrue(contraste(MenuIgor.icone, MenuIgor.fond) >= 4.5f)
    }

    @Test fun `le fond du menu est celui d'Igor, jamais le blanc de Material`() {
        assertTrue(MenuIgor.fond == IgorColors.carte2)
        assertTrue(MenuIgor.fond.luminance() < 0.1f)
    }

    @Test fun `une entree indisponible reste visible mais effacee`() {
        assertTrue(contraste(MenuIgor.inactif, MenuIgor.fond) >= 2f)
        assertTrue(contraste(MenuIgor.inactif, MenuIgor.fond) < contraste(MenuIgor.texte, MenuIgor.fond))
    }
}
