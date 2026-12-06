package work.igor.voiture.ecrans.parler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** L'ouverture, l'écoute et les deux fins de la paupière de « Parler à Igor » (croquis 74, 2.1). */
class SpecPaupiereTest {

    @Test fun `la fente s'elargit puis la paupiere s'ouvre`() {
        // Au tout début, un trait (paupière fermée).
        assertEquals(0f, SpecPaupiere.ouverture(0), 0.001f)
        assertTrue("la fente s'élargit", SpecPaupiere.fente(SpecPaupiere.FENTE_DUREE) > SpecPaupiere.fente(0))
        // Elle s'ouvre progressivement, et finit grande ouverte.
        assertTrue(SpecPaupiere.ouverture(SpecPaupiere.LID_DEBUT + 100) > 0f)
        assertTrue(SpecPaupiere.ouverture(SpecPaupiere.LID_DEBUT + 100) < 1f)
        assertEquals(1f, SpecPaupiere.ouverture(SpecPaupiere.OUVERTE), 0.02f)
    }

    @Test fun `la pupille se dilate avec la voix, jusqu'au cercle du seuil`() {
        // Au repos, la pupille est petite ; au plein niveau, elle atteint le maximum.
        assertEquals(SpecPaupiere.PUP_MIN, SpecPaupiere.rayonPupille(0f), 0.001f)
        assertEquals(SpecPaupiere.PUP_MAX, SpecPaupiere.rayonPupille(1f), 0.001f)
        // La pupille atteint le cercle du seuil quand le niveau atteint le seuil.
        val seuil = 0.5f
        assertEquals(SpecPaupiere.rayonSeuil(seuil), SpecPaupiere.rayonPupille(seuil), 0.001f)
        // Sous le seuil, la pupille reste dans le cercle ; au-dessus, elle le dépasse.
        assertTrue(SpecPaupiere.rayonPupille(0.2f) < SpecPaupiere.rayonSeuil(seuil))
        assertTrue(SpecPaupiere.rayonPupille(0.8f) > SpecPaupiere.rayonSeuil(seuil))
    }

    @Test fun `fin autoradio - l'oeil file et cligne une fois, puis se pose`() {
        assertEquals("au départ, au milieu", 0f, SpecPaupiere.volOeil(0), 0.001f)
        assertTrue("il avance", SpecPaupiere.volOeil(300) > 0f)
        // Le clignement : ouvert, puis fermé au milieu du clin, puis ouvert.
        assertEquals(1f, SpecPaupiere.clinVol(SpecPaupiere.CLIN_DEBUT), 0.001f)
        assertEquals(0f, SpecPaupiere.clinVol(SpecPaupiere.CLIN_DEBUT + SpecPaupiere.CLIN_DUREE / 2), 0.02f)
        assertEquals(1f, SpecPaupiere.clinVol(SpecPaupiere.CLIN_DEBUT + SpecPaupiere.CLIN_DUREE), 0.001f)
        assertFalse(SpecPaupiere.poseAutoradio(SpecPaupiere.POSE - 100))
        assertTrue(SpecPaupiere.poseAutoradio(SpecPaupiere.POSE + 50))
    }

    @Test fun `fin telephone - la paupiere se ferme, le trait descend et s'efface`() {
        assertEquals(0f, SpecPaupiere.fermeture(0), 0.001f)
        assertEquals(1f, SpecPaupiere.fermeture(SpecPaupiere.FERME_DUREE), 0.001f)
        // Le trait ne descend qu'après la fermeture, et arrive en bas.
        assertEquals(0f, SpecPaupiere.descente(SpecPaupiere.DESCENTE_DEBUT), 0.001f)
        assertEquals(1f, SpecPaupiere.descente(SpecPaupiere.DESCENTE_DEBUT + SpecPaupiere.DESCENTE_DUREE), 0.001f)
        // Puis il s'efface, et le volet est refermé.
        assertTrue(SpecPaupiere.opaciteVolet(SpecPaupiere.DESCENTE_DEBUT + SpecPaupiere.DESCENTE_DUREE) > 0.9f)
        assertEquals(0f, SpecPaupiere.opaciteVolet(SpecPaupiere.VOLET_FIN), 0.02f)
        assertTrue(SpecPaupiere.poseTelephone(SpecPaupiere.VOLET_FIN))
    }
}
