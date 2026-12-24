package work.igor.commun.voiture

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LienVoitureTest {
    @Test fun `une annonce manquee est rattrapee a la lecture suivante`() {
        val l = LienVoiture(); l.commence(false); assertTrue(l.relit(true)); assertTrue(l.dans)
    }

    @Test fun `la coupure de l'ancienne liaison, arrivee apres la nouvelle, ne fait pas descendre de voiture`() {
        val l = LienVoiture(); l.annonce(true, true); assertTrue(l.annonce(false, true)); assertTrue(l.relit(true))
    }

    @Test fun `une vraie coupure se voit tout de suite, meme sans annonce apres deux lectures`() {
        val l = LienVoiture(); l.annonce(true, true); assertFalse(l.annonce(false, false))
        l.annonce(true, true); assertTrue(l.relit(false)); assertFalse(l.relit(false))
        l.annonce(true, true); assertTrue(l.relit(false)); assertTrue(l.relit(true)); assertTrue("une absence isolée", l.relit(false))
    }

    @Test fun `sans lecture possible, les annonces seules decident`() {
        val l = LienVoiture(); assertFalse(l.commence(null)); assertTrue(l.annonce(true, null)); repeat(5) { assertTrue(l.relit(null)) }; assertFalse(l.annonce(false, null))
    }
}
