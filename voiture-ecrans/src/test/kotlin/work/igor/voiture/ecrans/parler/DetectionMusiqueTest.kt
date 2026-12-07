package work.igor.voiture.ecrans.parler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** « Musique entendue » : en essai au départ, la ligne touchée fait le tour des trois. */
class DetectionMusiqueTest {
    @Test fun `en essai au depart, et une memoire illisible aussi`() {
        assertEquals(DetectionMusique.Essai, DetectionMusique.DEPART)
        assertEquals(DetectionMusique.Essai, DetectionMusique.lit(null))
        assertEquals(DetectionMusique.Essai, DetectionMusique.lit("n'importe quoi"))
        assertEquals(DetectionMusique.Active, DetectionMusique.lit("Active"))
        assertEquals(DetectionMusique.Eteinte, DetectionMusique.lit("Eteinte"))
    }

    @Test fun `le tour des trois`() {
        assertEquals(DetectionMusique.Active, DetectionMusique.Essai.suivant())
        assertEquals(DetectionMusique.Eteinte, DetectionMusique.Active.suivant())
        assertEquals(DetectionMusique.Essai, DetectionMusique.Eteinte.suivant())
    }

    @Test fun `seule allumee bascule, eteinte rien n analyse`() {
        assertTrue(DetectionMusique.Active.bascule)
        assertFalse(DetectionMusique.Essai.bascule)
        assertTrue(DetectionMusique.Essai.analyse)
        assertFalse(DetectionMusique.Eteinte.analyse)
        assertFalse(DetectionMusique.Eteinte.bascule)
    }

    @Test fun `les bandes de l'egaliseur restent entre 0 et 1, et se taisent sans son`() {
        for (t in 0..50) for (i in 0..12) assertTrue(bandeEgaliseur(1f, t, i) in 0f..1f)
        assertEquals(0f, bandeEgaliseur(0f, 7, 3), 0f)
    }
}
