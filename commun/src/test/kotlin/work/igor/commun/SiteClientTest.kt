package work.igor.commun

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

/** A site that answers from a script, and remembers what it was sent. */
private class ScriptedTransport(vararg answers: Pair<Int, String>) : Transport {
    val sent = mutableListOf<Triple<String, String, Map<String, String>>>()
    val bodies = mutableListOf<String>()
    private val queue = ArrayDeque(answers.toList())
    override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
        sent += Triple(method, url, headers)
        bodies += body?.decodeToString() ?: ""
        val (status, text) = queue.removeFirst()
        return Answer(status, text)
    }
}

class SiteClientTest {
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val signer = JcaSigner(keys.private, keys.public)
    private val site = SiteAddress("igor.example", "https://igor.example")
    private var now = 1_000_000L
    private fun client(t: Transport, id: String? = "0123456789abcdef01234567") = SiteClient(site, signer, t, deviceId = id, clock = { now })

    @Test fun `pairing sends the code and the public key, unsigned, and keeps the device id`() = runTest {
        val t = ScriptedTransport(200 to """{"deviceId":"0123456789abcdef01234567","fingerprint":"AAAA-BBBB-CCCC"}""")
        val c = client(t, id = null)
        val paired = c.pair(" abcd-2efgh ")
        assertEquals(Paired.Waiting("0123456789abcdef01234567", Protocol.fingerprint(keys.public.encoded)), paired)
        assertEquals("https://igor.example/site/app/pair", t.sent[0].second)
        assertTrue(t.sent[0].third.keys.none { it.startsWith("X-Igor") })
        val body = Json.parseToJsonElement(t.bodies[0]) as JsonObject
        assertEquals("ABCD2EFGH", body["code"]!!.jsonPrimitive.content)
        assertEquals(java.util.Base64.getEncoder().encodeToString(keys.public.encoded), body["publicKey"]!!.jsonPrimitive.content)
        assertEquals("0123456789abcdef01234567", c.deviceId)
    }

    @Test fun `pairing refused says why, in words for the person`() = runTest {
        assertEquals(Paired.Refused("Code faux ou périmé."), client(ScriptedTransport(403 to """{"error":"refused"}"""), null).pair("X"))
        assertEquals(Paired.Refused("Trop d'essais : réessayez dans dix minutes."), client(ScriptedTransport(429 to """{"error":"too many attempts"}"""), null).pair("X"))
    }

    @Test fun `waiting for the owner, then confirmed`() = runTest {
        val t = ScriptedTransport(401 to """{"error":"refused"}""", 200 to """{"id":"0123456789abcdef01234567","name":"Téléphone","role":"telephone","disarm":true,"talk":true,"locked":false,"serverTime":1000000}""")
        val c = client(t)
        assertEquals(null, c.me())
        val me = c.me()!!
        assertEquals("Téléphone", me.name)
        assertTrue(me.talk && me.disarm)
        assertEquals("GET", t.sent[1].first)
        assertEquals("https://igor.example/site/app/me", t.sent[1].second)
        assertTrue(t.sent[1].third["X-Igor-Signature"]!!.isNotBlank())
    }

    @Test fun `le son de l'enceinte est signe pour cette adresse-la, et l'heure du site s'apprend d'un refus`() = runTest {
        val c = SiteClient(site, signer, ScriptedTransport(), deviceId = "0123456789abcdef01234567", clock = { now })
        val chemin = "/site/app/musique/enceinte/flux/0123/4096"
        val avant = c.lectureSignee(chemin)!!
        assertEquals("https://igor.example$chemin", avant.url)
        assertEquals("1000000", avant.entetes["X-Igor-Time"])
        assertFalse(c.apprendHeure("""{"error":"refused"}"""))
        assertTrue(c.apprendHeure("""{"error":"clock","serverTime":5000000}"""))
        assertEquals("5000000", c.lectureSignee(chemin)!!.entetes["X-Igor-Time"])
        assertEquals(null, SiteClient(site, signer, ScriptedTransport(), deviceId = null, clock = { now }).lectureSignee(chemin))
    }

    @Test fun `a phone whose clock is wrong takes the site's time and asks once more`() = runTest {
        val t = ScriptedTransport(401 to """{"error":"clock","serverTime":5000000}""", 200 to """[]""")
        val c = client(t)
        assertEquals(emptyList<EntityState>(), c.states())
        assertEquals("1000000", t.sent[0].third["X-Igor-Time"])
        assertEquals("5000000", t.sent[1].third["X-Igor-Time"])
        // The offset is kept for the next requests, not asked each time.
        val t2 = ScriptedTransport(200 to "[]")
        val c2 = SiteClient(site, signer, t2, "0123456789abcdef01234567", clock = { now }, clockOffset = c.clockOffset)
        c2.states()
        assertEquals("5000000", t2.sent[0].third["X-Igor-Time"])
    }

    @Test fun `the states are read with their names and attributes`() = runTest {
        val c = client(ScriptedTransport(200 to """[{"entity_id":"light.salon","state":"on","attributes":{"friendly_name":"Salon","brightness":128}},{"entity_id":"sensor.t","state":"21.4","attributes":{"unit_of_measurement":"°C"}}]"""))
        val states = c.states()
        assertEquals(listOf("light.salon", "sensor.t"), states.map { it.entityId })
        assertEquals("Salon", states[0].name)
        assertEquals("sensor.t", states[1].name)
        assertEquals("°C", states[1].unit)
    }

    @Test fun `a command, the alarm and a question are sent as the site expects`() = runTest {
        val t = ScriptedTransport(
            200 to """{"ok":true}""",
            403 to """{"error":"wrong code","left":2}""",
            423 to """{"error":"locked"}""",
            200 to """{"ok":true}""",
            200 to """{"answer":"C'est fait.","actions":[{"kind":"light","label":"Salon · 30 %"}]}""",
        )
        val c = client(t)
        assertEquals(Outcome.Done, c.service("light.turn_on", listOf("light.salon"), mapOf("brightness_pct" to 30)))
        assertEquals("""{"service":"light.turn_on","entity_id":["light.salon"],"data":{"brightness_pct":30}}""", t.bodies[0])
        assertEquals(Disarm.Wrong(2), c.disarm("0000"))
        assertEquals(Disarm.Locked, c.disarm("0000"))
        assertEquals(Disarm.Done, c.disarm("4321"))
        assertEquals("""{"code":"4321"}""", t.bodies[3])
        assertEquals(Reply("C'est fait.", listOf("Salon · 30 %")), c.ask("Baisse la lumière du salon"))
    }

    @Test fun `a code that is not digits never leaves the phone`() = runTest {
        val t = ScriptedTransport()
        val c = client(t)
        assertEquals(Disarm.Invalid, c.disarm("12a4"))
        assertEquals(Disarm.Invalid, c.disarm("12"))
        assertTrue(t.sent.isEmpty())
    }
}

class SiteClientReviewTest {
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val signer = JcaSigner(keys.private, keys.public)
    private val site = SiteAddress("igor.example", "https://igor.example")
    private fun client(vararg a: Pair<Int, String>) = SiteClient(site, signer, ScriptedTransport(*a), "0123456789abcdef01234567", clock = { 1_000_000L })

    @Test fun `a site just restarted refuses the clock twice, said so, not taken for a removal`() = runTest {
        val c = client(401 to """{"error":"clock","serverTime":1000500}""", 401 to """{"error":"clock","serverTime":1000600}""")
        val e = runCatching { c.me() }.exceptionOrNull()
        assertTrue(e is SiteException)
        assertEquals("Le site vient de redémarrer : réessayez dans deux minutes.", e!!.message)
    }

    @Test fun `only a plain refusal means not yet confirmed`() = runTest {
        assertEquals(null, client(401 to """{"error":"refused"}""").me())
        assertTrue(runCatching { client(403 to """{"error":"no role"}""").me() }.exceptionOrNull() is SiteException)
    }

    @Test fun `a site that answers nonsense is an error, not a crash`() = runTest {
        assertEquals(Paired.Refused("Réponse du site illisible."), SiteClient(site, signer, ScriptedTransport(200 to """{"deviceId":"../x"}"""), null).pair("ABCD2EFGH"))
        assertTrue(runCatching { client(200 to """{"not":"a list"}""").states() }.exceptionOrNull() is SiteException)
        assertEquals(Reply("ok", emptyList()), client(200 to """{"answer":"ok","actions":[{"label":{"x":1}},3]}""").ask("x"))
    }

    @Test fun `une reponse qui porte la puce musique demande l'ecoute`() = runTest {
        val r = client(200 to """{"answer":"J'écoute.","actions":[{"kind":"musique","label":"Musique · écoute"}]}""").ask("écoute cette musique")
        assertEquals(Reply("J'écoute.", listOf("Musique · écoute"), ecouteMusique = true), r)
        assertFalse(client(200 to """{"answer":"ok","actions":[{"kind":"on","label":"Salon · allumé"}]}""").ask("x").ecouteMusique)
    }

    @Test fun `a disarm whose answer is uncertain says to check, never that it failed`() = runTest {
        assertEquals(Disarm.Failed("Réponse incertaine du site : vérifiez l'état de l'alarme avant de réessayer."), client(401 to """{"error":"replayed"}""").disarm("4321"))
    }
}
