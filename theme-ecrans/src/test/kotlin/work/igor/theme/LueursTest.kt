package work.igor.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

/** Les deux lueurs du fond se pilotent (couleur, intensité) ; sans rien dire, ce sont celles de la matière, inchangées. */
class LueursTest {
    @Test fun `par defaut, les lueurs sont celles de la matiere`() {
        for (m in listOf(Matiere.Igor, Matiere.Autoradio, Matiere.Sport)) {
            val l = Lueurs.de(m)
            assertEquals(m.lueurHaut, l.haut.teinte)
            assertEquals(m.lueurBas, l.bas.teinte)
        }
    }

    @Test fun `l'intensite module la force d'une lueur sans toucher a sa couleur`() {
        val l = Lueur(Color(0x57B9762A), 0.5f)
        assertEquals(Color(0x57B9762A).alpha * 0.5f, l.teinte.alpha, 0.005f)
        assertEquals(Color(0x57B9762A).red, l.teinte.red, 0.001f)
        assertEquals(0f, Lueur(Color.Red, 0f).teinte.alpha, 0f)
        // Jamais plus forte que pleine, jamais négative.
        assertEquals(1f, Lueur(Color.Red, 3f).teinte.alpha, 0f)
        assertEquals(0f, Lueur(Color.Red, -1f).teinte.alpha, 0f)
    }
}
