package work.igor.commun

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

/** A site that answers from a script (text and pictures), and remembers what it was sent. */
private class CardSite(vararg answers: Pair<Int, String>) : Transport {
    val sent = mutableListOf<Pair<String, Map<String, String>>>()
    val bodies = mutableListOf<String>()
    private val queue = ArrayDeque(answers.toList())
    var picture: BinaryAnswer = BinaryAnswer(200, "image/jpeg", byteArrayOf(-1, -40, -1, 1, 2, 3))
    override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
        sent += "$method $url" to headers
        bodies += body?.decodeToString() ?: ""
        val (s, t) = queue.removeFirst()
        return Answer(s, t)
    }
    override suspend fun fetch(method: String, url: String, headers: Map<String, String>): BinaryAnswer {
        sent += "$method $url" to headers
        return picture
    }
}

class SiteClientCardsTest {
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val signer = JcaSigner(keys.private, keys.public)
    private val site = SiteAddress("igor.example", "https://igor.example")
    private fun client(t: Transport) = SiteClient(site, signer, t, "0123456789abcdef01234567", clock = { 1_000_000L })

    @Test fun `a reading service is asked by name with its data, signed, and its answer given back`() = runTest {
        val t = CardSite(200 to """{"resultat":{"entries":[{"words":"bonjour"}]}}""")
        val r = client(t).lire("nives.journal", JsonObject(mapOf("limit" to JsonPrimitive(20))))
        assertEquals("POST https://igor.example/site/app/lire", t.sent[0].first)
        assertTrue(t.sent[0].second.containsKey("X-Igor-Signature"))
        val body = Json.parseToJsonElement(t.bodies[0]).jsonObject
        assertEquals("nives.journal", body["service"]!!.jsonPrimitive.content)
        assertEquals(20, body["data"]!!.jsonObject["limit"]!!.jsonPrimitive.content.toInt())
        assertEquals("bonjour", r.jsonObject["entries"].toString().let { Regex("\"words\":\"(\\w+)\"").find(it)!!.groupValues[1] })
    }

    @Test fun `only the closed list of reading services is asked, nothing sent otherwise`() = runTest {
        val t = CardSite()
        for (bad in listOf("nives.trip_map", "homeassistant.restart", "journal", "nives.journal/../x")) {
            try { client(t).lire(bad); fail(bad) } catch (e: SiteException) { assertEquals(0, e.status) }
        }
        assertEquals(0, t.sent.size)
    }

    @Test fun `a refusal is said, an answer without resultat is unreadable`() = runTest {
        try { client(CardSite(403 to """{"error":"forbidden"}""")).lire("nives.dns_log"); fail() } catch (e: SiteException) { assertEquals(403, e.status) }
        try { client(CardSite(200 to """{"autre":1}""")).lire("nives.dns_log"); fail() } catch (e: SiteException) { assertEquals(200, e.status) }
    }

    @Test fun `the history of a few entities, numbers where they are, states otherwise`() = runTest {
        val t = CardSite(200 to """{"series":{"sensor.a":[[1000,21.5],[2000,"22"],[3000,"unavailable"],["x",1],[4000]],"binary_sensor.b":[[1000,"on"]],"../x":[[1,2]]}}""")
        val h = client(t).historique(listOf("sensor.a", "binary_sensor.b"), 24)
        assertEquals("GET https://igor.example/site/app/historique?entites=sensor.a,binary_sensor.b&heures=24", t.sent[0].first)
        assertEquals(listOf(Point(1000, 21.5, "21.5"), Point(2000, 22.0, "22"), Point(3000, null, "unavailable")), h["sensor.a"])
        assertEquals(listOf(Point(1000, null, "on")), h["binary_sensor.b"])
        assertNull(h["../x"])
    }

    @Test fun `the history asks 8 entities at most, 1 to 168 hours, never a bad name`() = runTest {
        val t = CardSite(200 to """{"series":{}}""")
        client(t).historique((1..12).map { "sensor.s$it" } + "pas une entité", 500)
        val url = t.sent[0].first
        assertTrue(url.endsWith("&heures=168"))
        assertEquals(8, url.substringAfter("entites=").substringBefore("&").split(",").size)
    }

    @Test fun `the statistics, by hour or day, mean min max and sum`() = runTest {
        val t = CardSite(200 to """{"series":{"sensor.p":[[0,450.5,100,900,null],[3600000,300,200,400],[7200000,"x"],[3]]}}""")
        val s = client(t).statistiques(listOf("sensor.p"), "hour", 24)
        assertEquals("POST https://igor.example/site/app/statistiques", t.sent[0].first)
        val body = Json.parseToJsonElement(t.bodies[0]).jsonObject
        assertEquals("hour", body["periode"]!!.jsonPrimitive.content)
        assertEquals(24, body["heures"]!!.jsonPrimitive.content.toInt())
        assertEquals(listOf(Stat(0, 450.5, 100.0, 900.0, null), Stat(3_600_000, 300.0, 200.0, 400.0, null), Stat(7_200_000, null, null, null, null)), s["sensor.p"])
    }

    @Test fun `a camera's picture comes as bytes, refused or too big it is none`() = runTest {
        val t = CardSite()
        val img = client(t).image("camera.salon")
        assertEquals("GET https://igor.example/site/app/image?entity=camera.salon", t.sent[0].first)
        assertTrue(t.sent[0].second.containsKey("X-Igor-Signature"))
        assertArrayEquals(byteArrayOf(-1, -40, -1, 1, 2, 3), img)
        t.picture = BinaryAnswer(403, "application/json", "{}".toByteArray())
        assertNull(client(t).image("camera.salon"))
        t.picture = BinaryAnswer(200, "text/html", "<html>".toByteArray())
        assertNull(client(t).image("camera.salon"))
        t.picture = BinaryAnswer(200, "image/png", ByteArray(4 * 1024 * 1024 + 1))
        assertNull(client(t).image("camera.salon"))
        try { client(t).image("light.salon"); fail() } catch (e: SiteException) { assertEquals(0, e.status) }
    }

    @Test fun `the registry, rooms and entities, bad entries left out`() = runTest {
        val t = CardSite(200 to """{"pieces":[{"id":"salon","nom":"Salon"},{"nom":"sans id"}],
            "entites":{"sensor.cpu":{"piece":"salon","nom":"CPU","appareil":"d1","appareil_nom":"QEMU web (101)"},"switch.x_enabled":{"appareil":"d2"},"../x":{"appareil":"d3"},"sensor.y":3}}""")
        val r = client(t).registre()
        assertEquals("GET https://igor.example/site/app/registre", t.sent[0].first)
        assertEquals(mapOf("salon" to "Salon"), r.rooms)
        assertEquals(RegEntry("salon", "CPU", null, "d1", "QEMU web (101)"), r.entities["sensor.cpu"])
        assertEquals(RegEntry(null, null, null, "d2", null), r.entities["switch.x_enabled"])
        assertEquals(2, r.entities.size)
    }
}
