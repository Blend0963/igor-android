package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le tableau de la tablette (croquis 172, planche B) : le partage entre la grille et la feuille, les pastilles, les curseurs. */
class TableauTabletteTest {
    @Test fun `a la largeur du croquis, quatre colonnes a gauche et la feuille a droite`() {
        val p = TableauTablette.partage(1180f)
        assertEquals(4, p.colonnes)
        assertEquals(702f, p.grille, 0.01f)
        assertTrue(p.feuilleACote)
    }

    @Test fun `une tablette plus large garde quatre colonnes, les tuiles un peu plus larges`() {
        val p = TableauTablette.partage(1333f)
        assertEquals(4, p.colonnes)
        assertEquals(855f, p.grille, 0.01f)
        assertTrue(p.feuilleACote)
    }

    @Test fun `tres large, les tuiles ne s'etirent pas sans fin, une colonne s'ajoute`() {
        // 1700 : la grille fait 1222 ; à quatre, une tuile ferait 296 de large (plus de 240) : cinq colonnes.
        assertEquals(5, TableauTablette.partage(1700f).colonnes)
    }

    @Test fun `une tablette de 1024 garde la feuille a droite, sur trois colonnes`() {
        val p = TableauTablette.partage(1024f)
        assertEquals(3, p.colonnes)
        assertTrue(p.feuilleACote)
    }

    @Test fun `debout ou etroite, la grille prend la largeur et la feuille revient en bas`() {
        val p = TableauTablette.partage(800f)
        assertFalse(p.feuilleACote)
        assertEquals(744f, p.grille, 0.01f)
        assertEquals(4, p.colonnes)
        val etroite = TableauTablette.partage(393f)
        assertFalse(etroite.feuilleACote)
        assertEquals(2, etroite.colonnes)
        assertEquals(2, TableauTablette.partage(0f).colonnes)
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
