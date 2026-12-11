package work.igor.commun.coeur

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.SiteException
import work.igor.commun.TexteDirect

/** Le client du micro en direct (`/site/app/igor/stt/direct…`) : chemins, méthodes, corps, et chaque refus. */
class ClientDicteeDirecteTest {
    private data class Appel(val methode: String, val chemin: String, val corps: ByteArray?, val type: String?)

    /** Une fausse porte qui sait aussi le corps brut (comme celle du site), d'après un script. */
    private class Porte2(vararg reponses: Pair<Int, String>) : Porte, PorteStt {
        val appels = mutableListOf<Appel>()
        private val file = ArrayDeque(reponses.toList())
        private fun suivante(): Answer { val (s, t) = file.removeFirst(); return Answer(s, t) }
        override suspend fun appel(method: String, path: String, body: ByteArray?): Answer { appels += Appel(method, path, body, null); return suivante() }
        override suspend fun appelBrut(method: String, path: String, body: ByteArray, contentType: String): Answer {
            appels += Appel(method, path, body, contentType); return suivante()
        }
    }

    @Test fun `l'ouverture envoie le format et rend l'identifiant`() = runTest {
        val p = Porte2(200 to """{"id":"5f0c2a9e-1b7d-4c3a-9e2f-0a1b2c3d4e5f"}""")
        assertEquals("5f0c2a9e-1b7d-4c3a-9e2f-0a1b2c3d4e5f", ClientDicteeDirecte(p).ouvre())
        val a = p.appels.single()
        assertEquals("POST", a.methode)
        assertEquals("/site/app/igor/stt/direct", a.chemin)
        assertEquals("""{"v":1,"format":"pcm_s16le","hz":16000}""", a.corps!!.decodeToString())
    }

    @Test fun `sans temps reel (503), le repli sans erreur`() = runTest {
        assertNull(ClientDicteeDirecte(Porte2(503 to """{"error":"non_reglee"}""")).ouvre())
    }

    @Test fun `limite, indisponible, refus, le repli aussi`() = runTest {
        for (r in listOf(429 to """{"error":"limite"}""", 502 to """{"error":"indisponible"}""", 403 to "{}", 404 to "Cannot POST")) {
            assertNull(ClientDicteeDirecte(Porte2(r)).ouvre())
        }
    }

    @Test fun `un identifiant qui n'a pas la forme permise n'est jamais mis dans une adresse`() = runTest {
        assertNull(ClientDicteeDirecte(Porte2(200 to """{"id":"../fils"}""")).ouvre())
        assertNull(ClientDicteeDirecte(Porte2(200 to """{"autre":1}""")).ouvre())
    }

    @Test fun `une porte sans corps brut, le repli, rien ne part`() = runTest {
        var appels = 0
        val p = Porte { _, _, _ -> appels++; Answer(200, "{}") }
        assertNull(ClientDicteeDirecte(p).ouvre())
        assertEquals(0, appels)
    }

    @Test fun `un morceau part brut, numerote, et rend le texte et la partie confirmee`() = runTest {
        val p = Porte2(200 to """{"texte":"Bonjour à","sur":"Bonjour"}""")
        val pcm = ByteArray(12_800) { it.toByte() }
        assertEquals(TexteDirect("Bonjour à", "Bonjour"), ClientDicteeDirecte(p).morceau("ab-12", 3, pcm))
        val a = p.appels.single()
        assertEquals("POST", a.methode)
        assertEquals("/site/app/igor/stt/direct/ab-12/3", a.chemin)
        assertEquals("application/octet-stream", a.type)
        assertArrayEquals(pcm, a.corps)
    }

    @Test fun `un morceau sans partie confirmee la rend vide`() = runTest {
        assertEquals(TexteDirect("Bon", ""), ClientDicteeDirecte(Porte2(200 to """{"texte":"Bon"}""")).morceau("ab", 0, ByteArray(2)))
    }

    @Test fun `un morceau refuse leve une erreur (le repli suit)`() = runTest {
        for (r in listOf(400 to """{"error":"ordre"}""", 404 to """{"error":"introuvable"}""", 413 to """{"error":"trop"}""", 502 to """{"error":"indisponible"}""")) {
            try { ClientDicteeDirecte(Porte2(r)).morceau("ab", 1, ByteArray(4)); fail("${r.first} accepté") } catch (e: SiteException) { assertEquals(r.first, e.status) }
        }
    }

    @Test fun `un morceau impair, vide ou trop gros ne part pas`() = runTest {
        for (taille in listOf(0, 3, 65_538)) {
            val p = Porte2()
            try { ClientDicteeDirecte(p).morceau("ab", 0, ByteArray(taille)); fail("$taille accepté") } catch (e: SiteException) { assertEquals(0, e.status) }
            assertTrue(p.appels.isEmpty())
        }
    }

    @Test fun `la fin rend le texte final`() = runTest {
        val p = Porte2(200 to """{"texte":"Bonjour à tous."}""")
        assertEquals("Bonjour à tous.", ClientDicteeDirecte(p).fin("ab"))
        val a = p.appels.single()
        assertEquals("POST", a.methode)
        assertEquals("/site/app/igor/stt/direct/ab/fin", a.chemin)
        assertEquals("{}", a.corps!!.decodeToString())
    }

    @Test fun `la fin refusee leve une erreur (le secours suit)`() = runTest {
        try { ClientDicteeDirecte(Porte2(502 to """{"error":"indisponible"}""")).fin("ab"); fail() } catch (e: SiteException) { assertEquals(502, e.status) }
    }

    @Test fun `annuler supprime la session`() = runTest {
        val p = Porte2(200 to """{"ok":true}""")
        ClientDicteeDirecte(p).annule("ab")
        assertEquals(Appel("DELETE", "/site/app/igor/stt/direct/ab", null, null), p.appels.single())
    }

    @Test fun `annuler une session deja fermee ne dit rien`() = runTest {
        ClientDicteeDirecte(Porte2(404 to """{"error":"introuvable"}""")).annule("ab")
    }

    @Test fun `trop long (413) se distingue - le mot trop est garde`() = runTest {
        try { ClientDicteeDirecte(Porte2(413 to """{"error":"trop"}""")).morceau("ab", 9, ByteArray(4)); fail() } catch (e: SiteException) {
            assertEquals(413, e.status)
            assertEquals("trop", e.error)
        }
    }

    @Test fun `le direct non regle (503 non_reglee) est retenu cinq minutes, les autres refus non`() = runTest {
        var t = 1_000_000L
        val m = NonRegle { t }
        assertNull(ClientDicteeDirecte(Porte2(503 to """{"error":"non_reglee"}"""), m).ouvre())
        assertTrue(m.actif())
        t += 4 * 60_000; assertTrue(m.actif())
        t += 2 * 60_000; assertFalse(m.actif())
        val m2 = NonRegle { t }
        assertNull(ClientDicteeDirecte(Porte2(502 to """{"error":"indisponible"}"""), m2).ouvre())
        assertNull(ClientDicteeDirecte(Porte2(503 to """{"error":"autre"}"""), m2).ouvre())
        assertFalse(m2.actif())
    }
}
