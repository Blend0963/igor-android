package work.igor.commun

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import work.igor.commun.explorer.guidage.RefusVoix
import work.igor.commun.explorer.guidage.Synthese
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

/** Un site qui rend un son (ou un refus) d'après un script, et retient ce qu'on lui a envoyé. */
private class SiteQuiParle(vararg reponses: BinaryAnswer) : Transport {
    val envois = mutableListOf<Triple<String, Map<String, String>, String>>()
    val types = mutableListOf<String>()
    private val file = ArrayDeque(reponses.toList())
    override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer = error("pas de texte ici")
    override suspend fun exchange(method: String, url: String, headers: Map<String, String>, body: ByteArray, contentType: String): BinaryAnswer {
        envois += Triple("$method $url", headers, body.decodeToString()); types += contentType
        return file.removeFirst()
    }
}

class SiteClientVoixTest {
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val signer = JcaSigner(keys.private, keys.public)
    private val site = SiteAddress("igor.example", "https://igor.example")
    private fun client(t: Transport, id: String? = "0123456789abcdef01234567") = SiteClient(site, signer, t, id, clock = { 1_000_000L })
    private val mp3 = byteArrayOf(0x49, 0x44, 0x33, 4, 0, 0, 1, 2, 3)
    private fun son(octets: ByteArray = mp3, type: String = "audio/mpeg") = BinaryAnswer(200, type, octets)
    private fun refus(statut: Int, erreur: String) = BinaryAnswer(statut, "application/json", """{"error":"$erreur"}""".toByteArray())
    private fun raison(s: Synthese) = (s as Synthese.Refus).raison

    @Test fun `a phrase is asked signed, as JSON, and comes back as an MP3`() = runTest {
        val t = SiteQuiParle(son())
        val r = client(t).tts("  Dans 300 mètres, tournez à droite.  ")
        assertArrayEquals(mp3, (r as Synthese.Audio).mp3)
        val (quoi, entetes, corps) = t.envois.single()
        assertEquals("POST https://igor.example/site/app/igor/tts", quoi)
        assertTrue(entetes.containsKey("X-Igor-Signature"))
        assertEquals("application/json", t.types.single())
        val o = Json.parseToJsonElement(corps).jsonObject
        assertEquals(setOf("text"), o.keys)
        assertEquals("Dans 300 mètres, tournez à droite.", o["text"]!!.jsonPrimitive.content)
    }

    @Test fun `each refusal of the site has its reason, never an exception`() = runTest {
        val cas = listOf(
            404 to RefusVoix.SITE_ANCIEN, 503 to RefusVoix.SANS_VOIX, 403 to RefusVoix.INTERDIT, 429 to RefusVoix.TROP,
            400 to RefusVoix.PHRASE, 502 to RefusVoix.PANNE, 500 to RefusVoix.PANNE,
        )
        for ((statut, attendu) in cas) assertEquals("$statut", attendu, raison(client(SiteQuiParle(refus(statut, "x"))).tts("Tournez à droite")))
        // Un appareil que le site ne reconnaît plus (401 sans histoire d'horloge) : pas le droit.
        assertEquals(RefusVoix.INTERDIT, raison(client(SiteQuiParle(refus(401, "unknown device"))).tts("Tournez à droite")))
    }

    @Test fun `what is not a small MP3 is a breakdown, not played`() = runTest {
        assertEquals(RefusVoix.PANNE, raison(client(SiteQuiParle(son(type = "text/html"))).tts("Tournez à droite")))
        assertEquals(RefusVoix.PANNE, raison(client(SiteQuiParle(son(ByteArray(0)))).tts("Tournez à droite")))
        assertEquals(RefusVoix.PANNE, raison(client(SiteQuiParle(son(ByteArray(2 * 1024 * 1024 + 1)))).tts("Tournez à droite")))
        assertTrue(client(SiteQuiParle(son(type = "audio/mpeg; charset=binary"))).tts("Tournez à droite") is Synthese.Audio)
    }

    @Test fun `nothing is sent for an empty phrase or one over 600 characters`() = runTest {
        val t = SiteQuiParle()
        assertEquals(RefusVoix.PHRASE, raison(client(t).tts("   ")))
        assertEquals(RefusVoix.PHRASE, raison(client(t).tts("a".repeat(601))))
        assertEquals(0, t.envois.size)
        val juste = SiteQuiParle(son())
        assertTrue(client(juste).tts("a".repeat(600)) is Synthese.Audio)
    }

    @Test fun `the site's clock is learnt once, then the phrase asked again`() = runTest {
        val t = SiteQuiParle(BinaryAnswer(401, "application/json", """{"error":"clock","serverTime":5000000}""".toByteArray()), son())
        val c = client(t)
        assertTrue(c.tts("Tournez à droite") is Synthese.Audio)
        assertEquals(2, t.envois.size)
        assertEquals(4_000_000L, c.clockOffset)
        // Deux fois l'horloge : on n'insiste pas.
        val deux = SiteQuiParle(
            BinaryAnswer(401, "application/json", """{"error":"clock","serverTime":5000000}""".toByteArray()),
            BinaryAnswer(401, "application/json", """{"error":"clock","serverTime":6000000}""".toByteArray()),
        )
        assertEquals(RefusVoix.INTERDIT, raison(client(deux).tts("Tournez à droite")))
        assertEquals(2, deux.envois.size)
    }

    @Test fun `an unpaired phone asks nothing`() = runTest {
        val t = SiteQuiParle()
        try { client(t, id = null).tts("Tournez à droite"); fail() } catch (e: SiteException) { assertEquals(0, e.status) }
        assertEquals(0, t.envois.size)
    }

    @Test fun `a transport without sound says so`() = runTest {
        val muet = object : Transport {
            override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?) = Answer(200, "{}")
        }
        try { client(muet).tts("Tournez à droite"); fail() } catch (e: SiteException) { assertEquals(0, e.status) }
    }
}
