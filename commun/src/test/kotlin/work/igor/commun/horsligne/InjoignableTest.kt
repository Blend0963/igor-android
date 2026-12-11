package work.igor.commun.horsligne

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.SiteException
import java.io.IOException

/** Le mode dégradé ne reste pas collé (relecture de sécurité du 11 décembre 2026). */
class InjoignableTest {
    @Test fun `l'etat injoignable vit 2 min apres la derniere panne, puis le site est reessaye`() {
        var t = 1_000_000L
        val s = SuiviMaison(horloge = { t })
        assertFalse(s.injoignable())
        s.echec(IOException())
        assertTrue(s.injoignable())
        t += SuiviMaison.INJOIGNABLE_MS - 1
        assertTrue(s.injoignable())
        t += 2
        assertFalse(s.injoignable())
        // Une nouvelle panne le rafraîchit, même si l'état ne change pas.
        s.echec(IOException())
        assertTrue(s.injoignable())
        s.reussi()
        assertFalse(s.injoignable())
        // Home Assistant muet n'est jamais « injoignable ».
        s.echec(SiteException(502, "x"))
        assertFalse(s.injoignable())
    }

    @Test fun `la sonde du site - une reponse, meme un refus, dit qu'il repond , une panne reseau ou 4 s de silence non`() = runTest {
        assertTrue(SondeSite.repond(backgroundScope) { })
        assertTrue(SondeSite.repond(backgroundScope) { throw SiteException(403, "x") })
        assertFalse(SondeSite.repond(backgroundScope) { throw IOException("réseau") })
        assertFalse(SondeSite.repond(backgroundScope) { throw SiteException(503, "redémarre") })
        val avant = testScheduler.currentTime
        assertFalse(SondeSite.repond(backgroundScope) { delay(60_000) })
        assertEquals(SondeSite.DELAI_MS, testScheduler.currentTime - avant)
    }
}
