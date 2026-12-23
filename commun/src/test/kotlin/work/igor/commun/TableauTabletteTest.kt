package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le tableau de la tablette (23 décembre 2026) : la grille sur tout l'écran, la feuille à droite, les pastilles, les curseurs. */
class TableauTabletteTest {
    /** Les tuiles tiennent toutes dans l'écran et le remplissent : la dernière rangée touche le bas. */
    private fun remplit(n: Int, l: Float, h: Float): TableauTablette.Grille {
        val g = TableauTablette.grille(n, l, h)
        val rangs = (n + g.colonnes - 1) / g.colonnes
        assertEquals("$n tuiles sur $l × $h", h, rangs * g.hauteur + (rangs - 1) * TableauTablette.ECART, 0.1f)
        return g
    }

    @Test fun `les tuiles remplissent tout l'ecran, sans trou quand leur nombre le permet`() {
        assertEquals(6, remplit(24, 1293f, 680f).colonnes)
        assertEquals(5, remplit(20, 1140f, 640f).colonnes)
        assertEquals(4, remplit(12, 1140f, 640f).colonnes)
        for (n in 1..30) remplit(n, 1293f, 680f)
    }

    @Test fun `peu de tuiles, leur contenu grandit sans exces`() {
        assertEquals(1.5f, TableauTablette.grille(6, 1293f, 680f).echelle, 0.001f)
        assertEquals(1.2f, TableauTablette.grille(24, 1293f, 680f).echelle, 0.2f)
    }

    @Test fun `trop nombreuses, elles gardent une hauteur lisible et defilent`() {
        val g = TableauTablette.grille(60, 740f, 400f)
        assertEquals(TableauTablette.TUILE_MIN, g.hauteur, 0.001f)
        assertEquals(1f, g.echelle, 0.001f)
        assertTrue(g.colonnes in 2..5)
        assertEquals(1, TableauTablette.grille(0, 740f, 400f).colonnes)
    }

    @Test fun `la feuille s'ouvre a droite sur une tablette, meme debout, en bas sur un ecran etroit`() {
        assertTrue(TableauTablette.feuilleACote(1333f))
        assertTrue(TableauTablette.feuilleACote(800f))
        assertFalse(TableauTablette.feuilleACote(393f))
    }

    @Test fun `la pastille cerclee est celle de la couleur de la lampe, a peu pres`() {
        val p = TableauTablette.PASTILLES
        assertEquals(7, p.size)
        assertEquals(0, TableauTablette.pastilleChoisie(p[0].hs.hue.toDouble(), p[0].hs.saturation.toDouble()))
        assertEquals(3, TableauTablette.pastilleChoisie(p[3].hs.hue + 3.0, p[3].hs.saturation - 4.0))
        // Le rouge est au bord du cercle des teintes : 357° et 1° sont voisins.
        assertEquals(5, TableauTablette.pastilleChoisie(1.0, p[5].hs.saturation.toDouble()))
        assertNull(TableauTablette.pastilleChoisie(180.0, 90.0))
        assertNull(TableauTablette.pastilleChoisie(null, null))
    }

    @Test fun `un curseur horizontal donne sa valeur au pas pres, entre ses bornes`() {
        assertEquals(62f, TableauTablette.valeurCurseur(0.616f, 1f, 100f, 1f), 0.001f)
        assertEquals(1f, TableauTablette.valeurCurseur(-0.2f, 1f, 100f, 1f), 0.001f)
        assertEquals(100f, TableauTablette.valeurCurseur(1.4f, 1f, 100f, 1f), 0.001f)
        assertEquals(20.5f, TableauTablette.valeurCurseur(0.482f, 7f, 35f, 0.5f), 0.001f)
        assertEquals(0.5f, TableauTablette.partCurseur(50.5f, 1f, 100f), 0.001f)
        assertEquals(0f, TableauTablette.partCurseur(5f, 5f, 5f), 0.001f)
    }

    @Test fun `les kelvins s'ecrivent avec leur espace des milliers`() {
        assertEquals("2 900 K", TableauTablette.kelvins(2900))
        assertEquals("900 K", TableauTablette.kelvins(900))
        assertEquals("10 000 K", TableauTablette.kelvins(10000))
    }
}
