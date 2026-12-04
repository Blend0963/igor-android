package work.igor.commun

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

/** Un site qui répond d'après un script et retient ce qu'on lui a envoyé. */
private class SiteDeLaPorte(vararg reponses: Pair<Int, String>) : Transport {
    val envois = mutableListOf<Triple<String, String, Map<String, String>>>()
    val corps = mutableListOf<String?>()
    private val file = ArrayDeque(reponses.toList())
    override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
        envois += Triple(method, url, headers); corps += body?.decodeToString()
        val (statut, texte) = file.removeFirst()
        return Answer(statut, texte)
    }
}

/** La porte (Porte.kt) : l'accès signé donné aux clients écrits hors de SiteClient (voiture, mises à jour, lieu). */
class PorteTest {
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val signer = JcaSigner(keys.private, keys.public)
    private val site = SiteAddress("igor.example", "https://igor.example")
    private val id = "0123456789abcdef01234567"
    private var now = 1_000_000L
    private fun client(t: Transport, appareil: String? = id) = SiteClient(site, signer, t, deviceId = appareil, clock = { now })
    private val signes = setOf("X-Igor-Device", "X-Igor-Time", "X-Igor-Nonce", "X-Igor-Signature")

    @Test fun `a call through the door is signed like the others`() = runTest {
        val t = SiteDeLaPorte(200 to """{"id":"$id","name":"T","role":"telephone","disarm":false,"talk":true,"locked":false}""", 200 to """{"ok":true}""")
        val c = client(t)
        c.me()
        val a = c.porte().appel("GET", "/site/app/maj", null)
        assertEquals(Answer(200, """{"ok":true}"""), a)
        val (methode, adresse, entetes) = t.envois[1]
        assertEquals("GET", methode)
        assertEquals("https://igor.example/site/app/maj", adresse)
        // Les mêmes en-têtes que pour une route de SiteClient, pour le même appareil, et rien d'autre (aucun corps : pas de type).
        assertEquals(t.envois[0].third.keys, entetes.keys)
        assertTrue(entetes.keys.containsAll(signes))
        assertEquals(id, entetes["X-Igor-Device"])
        assertTrue(entetes["X-Igor-Signature"]!!.isNotBlank())
        assertFalse(entetes.containsKey("Content-Type"))
        // Un nonce par demande : la porte ne rejoue rien.
        assertTrue(entetes["X-Igor-Nonce"] != t.envois[0].third["X-Igor-Nonce"])
    }

    @Test fun `a body goes as it is, as JSON`() = runTest {
        val t = SiteDeLaPorte(202 to """{"ok":true,"id":"0123456789abcdef"}""")
        val a = client(t).porte().appel("POST", "/site/app/voiture/file", """{"v":1}""".toByteArray())
        assertEquals(202, a.status)
        assertEquals("""{"v":1}""", t.corps.single())
        assertEquals("application/json", t.envois.single().third["Content-Type"])
        assertTrue(t.envois.single().third.keys.containsAll(signes))
    }

    @Test fun `the door gives refusals back as they are, the caller reads them`() = runTest {
        for (statut in listOf(400, 403, 404, 409, 429, 502, 503)) {
            val a = client(SiteDeLaPorte(statut to """{"ok":false,"error":"x"}""")).porte().appel("GET", "/site/app/voiture/carnet", null)
            assertEquals(Answer(statut, """{"ok":false,"error":"x"}"""), a)
        }
    }

    @Test fun `the site's clock is learnt once, then the call made again`() = runTest {
        val t = SiteDeLaPorte(401 to """{"error":"clock","serverTime":5000000}""", 200 to """{"ok":true}""")
        val c = client(t)
        assertEquals(200, c.porte().appel("GET", "/site/app/maj", null).status)
        assertEquals(2, t.envois.size)
        assertEquals("5000000", t.envois[1].third["X-Igor-Time"])
        assertEquals(4_000_000L, c.clockOffset)
    }

    @Test fun `not paired, nothing is sent`() = runTest {
        val t = SiteDeLaPorte()
        val e = runCatching { client(t, appareil = null).porte().appel("GET", "/site/app/maj", null) }.exceptionOrNull()
        assertTrue(e is SiteException)
        assertEquals(0, t.envois.size)
    }

    @Test fun `a door is also written by hand, for the tests of each part`() = runTest {
        val fausse = Porte { m, p, _ -> Answer(200, "$m $p") }
        assertEquals("GET /site/app/maj", fausse.appel("GET", "/site/app/maj", null).body)
    }
}
