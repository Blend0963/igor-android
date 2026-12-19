package work.igor.commun.degrade

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Reply
import work.igor.commun.SecoursConversation
import work.igor.commun.Talk

/** Lot 2, point 8 : le mode dégradé se dit une fois par coupure, à la première réponse vocale. */
class AnnonceDegradeTest {
    private class Secours : SecoursConversation {
        var coupe = true
        override suspend fun actif() = coupe
        override suspend fun demande(question: String, voix: Boolean) = Reply("Il est midi.", emptyList())
        override suspend fun transcrit(audio: ByteArray, mime: String) = ""
    }

    @Test fun `the first spoken answer of a cut says it once, then not again`() = runTest {
        val s = Secours()
        val t = Talk(ask = { Reply("Du site.", emptyList()) }, transcribe = { _, _ -> "" }, secours = s)
        t.say("Quelle heure est-il ?", voix = true)
        assertEquals("${Talk.ANNONCE_DEGRADE} Il est midi.", t.lines.value.last().text)
        assertTrue(t.lines.value.last().degrade)
        t.say("Et demain ?", voix = true)
        assertEquals("Il est midi.", t.lines.value.last().text)
        // La maison revient, puis repart : la phrase se redit à la coupure suivante.
        s.coupe = false
        t.say("Bonjour", voix = true)
        assertEquals("Du site.", t.lines.value.last().text)
        s.coupe = true
        t.say("Encore ?", voix = true)
        assertTrue(t.lines.value.last().text.startsWith(Talk.ANNONCE_DEGRADE))
    }

    @Test fun `a typed question in the written talk does not say it`() = runTest {
        val t = Talk(ask = { Reply("Du site.", emptyList()) }, transcribe = { _, _ -> "" }, secours = Secours())
        t.say("Quelle heure est-il ?")
        assertFalse(t.lines.value.last().text.contains(Talk.ANNONCE_DEGRADE))
    }

    @Test fun `the model and the time of a device turn follow the answer`() = runTest {
        val t = Talk(ask = { Reply("Du site.", emptyList(), modele = "local", ms = 812) }, transcribe = { _, _ -> "" })
        t.say("Bonjour")
        assertEquals("local", t.lines.value.last().modele)
        assertEquals(812L, t.lines.value.last().ms)
        assertEquals("Igor local", Talk.libelleModele("local"))
        assertEquals("En ligne (Mistral)", Talk.libelleModele("en_ligne"))
        assertEquals("Mistral · demande faite en ligne", Talk.libelleModele("aiguille"))
        assertEquals("Mistral · Igor local trop lent", Talk.libelleModele("repli"))
        assertEquals(null, Talk.libelleModele("autre"))
    }
}
