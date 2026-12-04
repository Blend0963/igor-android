package work.igor.commun.explorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La vue 2D ou 3D selon le zoom (le site : pitchLaw, pitchHold), et ce que l'utilisateur tient lui-même. */
class InclinaisonTest {
    private val e = 1e-6

    @Test fun `the law of the site - flat under zoom 10,5, full tilt from zoom 14, eased between`() {
        val i = Inclinaison(60.0)
        assertEquals(0.0, i.loi(5.0), e)
        assertEquals(0.0, i.loi(10.5), e)
        assertEquals(30.0, i.loi(12.25), e)          // le milieu : la moitié
        assertEquals(60.0, i.loi(14.0), e)
        assertEquals(60.0, i.loi(18.0), e)
        // Adoucie (smoothstep) : t = 0,25 → 0,15625.
        assertEquals(60.0 * 0.15625, i.loi(10.5 + 3.5 * 0.25), e)
        assertEquals(45.0, Inclinaison(45.0).loi(16.0), e)
    }

    @Test fun `zooming out flattens the map by itself, zooming in tilts it again`() {
        val i = Inclinaison()
        assertEquals(60.0, i.zoom(16.0), e)
        assertEquals(0.0, i.zoom(9.0), e)
        assertEquals(60.0, i.zoom(15.0), e)
        assertNull(i.tenue)
    }

    @Test fun `put back to 2D by the user, the map stays flat while zooming in and out close up`() {
        val i = Inclinaison()
        assertEquals(0.0, i.bouton(false, 16.0), e)
        assertEquals(0.0, i.zoom(17.0), e)
        assertEquals(0.0, i.zoom(13.0), e)
        assertEquals(0.0, i.zoom(11.5), e)            // la loi vaut encore plus d'un demi-degré : toujours tenue
        assertEquals(0.0, i.tenue!!, e)
    }

    @Test fun `zoomed out to the flat map then back in, the map tilts by itself again`() {
        val i = Inclinaison()
        i.bouton(false, 16.0)
        assertEquals(0.0, i.zoom(10.0), e)            // dézoomé jusqu'à plat : lâché
        assertNull(i.tenue)
        assertEquals(60.0, i.zoom(15.0), e)           // réarmé
    }

    @Test fun `flattened with two fingers is held the same way, a tilt of one's own too`() {
        val i = Inclinaison()
        assertEquals(0.0, i.geste(0.0, 16.0), e)
        assertEquals(0.0, i.zoom(14.5), e)
        assertEquals(35.0, i.geste(35.0, 14.5), e)
        assertEquals(35.0, i.zoom(17.0), e)
        assertEquals(35.0, i.zoom(12.0), e)
        assertEquals(0.0, i.zoom(10.2), e)
        assertEquals(60.0, i.zoom(16.0), e)
    }

    @Test fun `the 3D button has the last word over a held 2D`() {
        val i = Inclinaison()
        i.bouton(false, 16.0)
        assertEquals(60.0, i.bouton(true, 16.0), e)
        assertNull(i.tenue)
        assertEquals(0.0, i.zoom(9.0), e)             // et la loi reprend : à plat de haut
    }

    @Test fun `the 3D button seen from high tilts the map all the same, until the law has caught up`() {
        val i = Inclinaison()
        assertEquals(60.0, i.bouton(true, 8.0), e)    // la loi dit 0 : penchée quand même
        assertEquals(60.0, i.zoom(7.0), e)            // dézoomer ne la remet pas à plat
        assertEquals(60.0, i.zoom(12.0), e)
        assertEquals(60.0, i.zoom(14.0), e)           // la loi l'a rejointe : lâchée
        assertNull(i.tenue)
        assertEquals(0.0, i.zoom(9.0), e)
    }

    @Test fun `a 2D after a forced 3D is an ordinary held 2D`() {
        val i = Inclinaison()
        i.bouton(true, 8.0)
        assertEquals(0.0, i.bouton(false, 8.0), e)
        assertEquals(0.0, i.zoom(8.5), e)             // déjà à plat par la loi : lâché au premier zoom
        assertNull(i.tenue)
    }

    @Test fun `what the screen calls 3D`() {
        assertFalse(Inclinaison.en3d(0.0)); assertFalse(Inclinaison.en3d(4.9)); assertTrue(Inclinaison.en3d(5.0)); assertTrue(Inclinaison.en3d(60.0))
        val i = Inclinaison()
        assertEquals(12.0, i.voulue(11.0 + 0.0).let { i.geste(12.0, 15.0) }, e)
        assertEquals(85.0, i.geste(120.0, 15.0), e)   // bornée
    }
}
