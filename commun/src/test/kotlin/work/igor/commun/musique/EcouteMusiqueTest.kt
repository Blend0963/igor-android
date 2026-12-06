package work.igor.commun.musique

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** L'écoute de l'extrait : sa durée, son débit, et le niveau sous lequel rien ne part. */
class EcouteMusiqueTest {
    @Test fun `dix secondes a 64 kb par seconde`() {
        assertEquals(10_000, EcouteMusique.EXTRAIT_MS)
        assertEquals(64_000, EcouteMusique.DEBIT)
    }

    @Test fun `sous le seuil, rien ne part`() {
        assertFalse(EcouteMusique.entendue(0, autoradio = false))
        assertFalse(EcouteMusique.entendue(EcouteMusique.SEUIL_TELEPHONE - 1, autoradio = false))
        assertTrue(EcouteMusique.entendue(EcouteMusique.SEUIL_TELEPHONE, autoradio = false))
        // L'autoradio a un micro plus faible : son seuil est plus bas.
        assertTrue(EcouteMusique.SEUIL_AUTORADIO < EcouteMusique.SEUIL_TELEPHONE)
        assertTrue(EcouteMusique.entendue(EcouteMusique.SEUIL_AUTORADIO, autoradio = true))
        assertFalse(EcouteMusique.entendue(EcouteMusique.SEUIL_AUTORADIO - 1, autoradio = true))
    }
}
