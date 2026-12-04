package work.igor.explorer.ecrans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.explorer.ecrans.etat.GesteFeuille

class GesteFeuilleTest {
    private val d = 2.625f      // un Pixel : 2,625 px par dp
    private val h = 1400f

    @Test fun `the sheet follows the finger, never above its place nor below its height`() {
        assertEquals(40f, GesteFeuille.tire(0f, 40f, h), 0f)
        assertEquals(0f, GesteFeuille.tire(10f, -40f, h), 0f)
        assertEquals(h, GesteFeuille.tire(1390f, 40f, h), 0f)
        assertEquals(0f, GesteFeuille.tire(0f, 40f, -1f), 0f)
    }

    @Test fun `released past 30 percent of its height, or 160 dp on a tall sheet - it closes`() {
        // 160 dp = 420 px ; 30 % de 1400 = 420 px.
        assertFalse(GesteFeuille.ferme(419f, h, 0f, d))
        assertTrue(GesteFeuille.ferme(420f, h, 0f, d))
        // Un petit panneau : 30 % de sa hauteur.
        assertFalse(GesteFeuille.ferme(89f, 300f, 0f, d)); assertTrue(GesteFeuille.ferme(90f, 300f, 0f, d))
        // Un très grand panneau : 160 dp suffisent.
        assertTrue(GesteFeuille.ferme(421f, 3000f, 0f, d))
    }

    @Test fun `a quick flick down closes, a quick flick up puts it back`() {
        val vif = GesteFeuille.VITESSE_DP_S * d
        assertTrue(GesteFeuille.ferme(40f, h, vif, d))
        assertFalse(GesteFeuille.ferme(40f, h, vif - 1f, d))
        // Un toucher qui tremble (moins de 12 dp) ne ferme rien, même vif.
        assertFalse(GesteFeuille.ferme(20f, h, vif * 3, d))
        // Tiré bien bas mais relancé vers le haut : il revient.
        assertFalse(GesteFeuille.ferme(900f, h, -vif, d))
        // Une remontée lente n'annule pas la distance.
        assertTrue(GesteFeuille.ferme(900f, h, -vif + 1f, d))
    }

    @Test fun `nothing closes a sheet at rest or not yet measured`() {
        assertFalse(GesteFeuille.ferme(0f, h, 99999f, d))
        assertFalse(GesteFeuille.ferme(50f, 0f, 99999f, d))
    }

    @Test fun `the content scrolls first - the sheet only takes what is left, downwards, under the finger`() {
        // À sa place : le contenu garde tout.
        assertEquals(0f, GesteFeuille.avantLeContenu(0f, -30f), 0f)
        assertEquals(0f, GesteFeuille.avantLeContenu(0f, 30f), 0f)
        // Descendu de 20 px, le doigt remonte de 30 : le panneau en prend 20, le contenu défile des 10 restants.
        assertEquals(-20f, GesteFeuille.avantLeContenu(20f, -30f), 0f)
        assertEquals(-30f, GesteFeuille.avantLeContenu(200f, -30f), 0f)
        // Descendu, le doigt continue de descendre : c'est après le contenu que le panneau prend.
        assertEquals(0f, GesteFeuille.avantLeContenu(20f, 30f), 0f)
        // Le contenu est en haut, il reste 25 px vers le bas : le panneau les prend, sous le doigt seulement.
        assertEquals(25f, GesteFeuille.apresLeContenu(25f, doigt = true), 0f)
        assertEquals(0f, GesteFeuille.apresLeContenu(25f, doigt = false), 0f)
        assertEquals(0f, GesteFeuille.apresLeContenu(-25f, doigt = true), 0f)
    }
}
