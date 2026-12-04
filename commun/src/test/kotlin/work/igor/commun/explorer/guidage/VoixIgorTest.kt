package work.igor.commun.explorer.guidage

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoixIgorTest {
    @Test fun `the choice is kept by its key, Igor's voice by default`() {
        assertEquals(ChoixVoix.IGOR, ChoixVoix.lis(null)); assertEquals(ChoixVoix.IGOR, ChoixVoix.lis("autre"))
        assertEquals(ChoixVoix.TELEPHONE, ChoixVoix.lis("telephone")); assertEquals(ChoixVoix.IGOR, ChoixVoix.lis("igor"))
        assertEquals(listOf("Voix d'Igor", "Voix du téléphone"), ChoixVoix.entries.map { it.nom })
    }

    @Test fun `after a 404, a 503 or a 403 Igor's voice is not asked again this session`() {
        for (r in listOf(RefusVoix.SITE_ANCIEN, RefusVoix.SANS_VOIX, RefusVoix.INTERDIT)) {
            var t = 0L
            val repli = RepliVoix { t }
            assertTrue(repli.igorPossible()); assertNull(repli.raison)
            repli.note(r)
            assertFalse(repli.igorPossible())
            t += 24 * 3_600_000L
            assertFalse(repli.igorPossible()); assertEquals(r, repli.raison)
            // Un refus passager venu après (une réponse en retard) ne le raccourcit pas.
            repli.note(RefusVoix.RESEAU); t += 11 * 60_000L
            assertFalse(repli.igorPossible()); assertEquals(r, repli.raison)
            // L'utilisateur rechoisit « Voix d'Igor » : on réessaie.
            repli.oublie(); assertTrue(repli.igorPossible())
        }
    }

    @Test fun `ten minutes after a network error, two after a slow answer, one after a breakdown`() {
        for ((r, ms) in listOf(RefusVoix.RESEAU to 600_000L, RefusVoix.LENTE to 120_000L, RefusVoix.PANNE to 60_000L, RefusVoix.TROP to 60_000L)) {
            var t = 5_000L
            val repli = RepliVoix { t }
            repli.note(r)
            assertFalse(repli.igorPossible()); assertEquals(r, repli.raison)
            t += ms - 1; assertFalse("$r", repli.igorPossible())
            t += 1; assertTrue("$r", repli.igorPossible()); assertNull(repli.raison)
        }
    }

    @Test fun `a refused phrase stops nothing, a phrase said clears the refusal`() {
        var t = 0L
        val repli = RepliVoix { t }
        repli.note(RefusVoix.PHRASE); assertTrue(repli.igorPossible()); assertNull(repli.raison)
        repli.note(RefusVoix.RESEAU); assertFalse(repli.igorPossible())
        repli.reussi(); assertTrue(repli.igorPossible()); assertNull(repli.raison)
    }

    @Test fun `the cache keeps repeated phrases, bounded in number and in bytes`() {
        val c = CacheVoix(maxPhrases = 3, maxOctets = 100)
        c.garde("a", ByteArray(10) { 1 }); c.garde("b", ByteArray(10) { 2 }); c.garde("c", ByteArray(10) { 3 })
        assertArrayEquals(ByteArray(10) { 1 }, c.lis("a"))                   // « a » vient d'être dite
        c.garde("d", ByteArray(10) { 4 })                                    // la moins récemment dite s'en va : « b »
        assertNull(c.lis("b")); assertEquals(3, c.taille); assertEquals(30, c.octets)
        c.garde("gros", ByteArray(90))                                       // 90 + 10 : il ne reste qu'un autre
        assertEquals(2, c.taille); assertTrue(c.octets <= 100); assertEquals(90, c.lis("gros")!!.size)
        c.garde("enorme", ByteArray(101)); assertNull(c.lis("enorme"))        // plus gros que le cache : pas gardé
        c.garde("vide", ByteArray(0)); assertNull(c.lis("vide"))
        c.garde("gros", ByteArray(20)); assertEquals(20, c.lis("gros")!!.size) // la même phrase : remplacée, pas comptée deux fois
        assertTrue(c.octets <= 30)
    }

    @Test fun `the phrase asked - trimmed, 600 characters at most`() {
        assertEquals("Tournez à droite", VoixIgor.texte("  Tournez à droite \n"))
        assertNull(VoixIgor.texte("  ")); assertNull(VoixIgor.texte("a".repeat(601)))
        assertEquals(600, VoixIgor.texte("a".repeat(600))!!.length)
    }

    @Test fun `the Voice tab says who speaks, and why when it is the phone`() {
        assertEquals("Voix d'Igor", VoixIgor.quiParle(ChoixVoix.IGOR, null))
        assertEquals("Voix du téléphone", VoixIgor.quiParle(ChoixVoix.TELEPHONE, null))
        assertEquals("Voix du téléphone", VoixIgor.quiParle(ChoixVoix.TELEPHONE, RefusVoix.SANS_VOIX))
        assertEquals("Voix du téléphone (Igor n'a pas de voix réglée)", VoixIgor.quiParle(ChoixVoix.IGOR, RefusVoix.SANS_VOIX))
        assertEquals("Voix du téléphone (mettez Igor à jour pour avoir sa voix)", VoixIgor.quiParle(ChoixVoix.IGOR, RefusVoix.SITE_ANCIEN))
        for (r in RefusVoix.entries - RefusVoix.PHRASE) assertTrue(VoixIgor.quiParle(ChoixVoix.IGOR, r).startsWith("Voix du téléphone ("))
        assertEquals("Voix d'Igor", VoixIgor.quiParle(ChoixVoix.IGOR, RefusVoix.PHRASE))
    }

    @Test fun `what each answer of the site means`() {
        assertEquals(RefusVoix.SITE_ANCIEN, VoixIgor.refus(404)); assertEquals(RefusVoix.SANS_VOIX, VoixIgor.refus(503))
        assertEquals(RefusVoix.INTERDIT, VoixIgor.refus(403)); assertEquals(RefusVoix.TROP, VoixIgor.refus(429))
        assertEquals(RefusVoix.PHRASE, VoixIgor.refus(400)); assertEquals(RefusVoix.PANNE, VoixIgor.refus(502))
    }
}
