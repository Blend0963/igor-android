package work.igor.commun

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

private class KeysScripted(vararg answers: Pair<Int, String>) : Transport {
    val calls = mutableListOf<String>()
    val bodies = mutableListOf<String?>()
    val headers = mutableListOf<Map<String, String>>()
    private val queue = ArrayDeque(answers.toList())
    override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
        calls += "$method $url"; bodies += body?.decodeToString(); this.headers += headers
        val (s, t) = queue.removeFirst()
        return Answer(s, t)
    }
}

/** « Réglages d'Igor », clés des services : lire (réglée ou non), remplacer, effacer ; la valeur ne ressort jamais. */
class ReglagesTest {
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val site = SiteAddress("igor.example", "https://igor.example")
    private fun client(t: Transport) = SiteClient(site, JcaSigner(keys.private, keys.public), t, "0123456789abcdef01234567", clock = { 1_000L })
    private fun body(s: String?) = Json.parseToJsonElement(s!!) as JsonObject

    /** Une valeur inventée, assez reconnaissable pour être cherchée partout. */
    private val secret = "tk-SECRET-1234567890-abcdef"

    private val list = """{"ok":true,"keys":[
      {"name":"mapbox_public_token","label":"Mapbox (jeton public)","group":"Carte","set":true},
      {"name":"traffic_key","label":"TomTom","group":"Carte","set":false},
      {"name":"foursquare_key","label":"Foursquare\u0007","group":"Recherche","set":true},
      {"name":"tavily_key","label":"Tavily","group":"Recherche","set":true},
      {"name":"inventee","label":"Intrus","group":"Carte","set":true},
      {"name":"here_key","label":"HERE","group":"Carte","set":"oui"},
      {"name":"nextcloud_password","group":"Nextcloud","set":false},
      {"name":"traffic_key","label":"Doublon","group":"Carte","set":true}
    ]}"""

    @Test fun `the keys, read strictly, never a value`() = runTest {
        val t = KeysScripted(200 to list)
        val l = client(t).reglagesCles()
        assertEquals("GET https://igor.example/site/app/reglages/cles", t.calls.single())
        // Signée comme les autres.
        assertTrue(t.headers[0].containsKey("X-Igor-Signature"))
        assertEquals(listOf(
            ServiceKey("mapbox_public_token", "Mapbox (jeton public)", "Carte", true),
            ServiceKey("traffic_key", "TomTom", "Carte", false),
            ServiceKey("foursquare_key", "Foursquare", "Recherche", true),
            // Tavily est retirée (la recherche web passe par Mistral) : une entrée du site ancien est laissée de côté.
            // Sans libellé : son nom.
            ServiceKey("nextcloud_password", "nextcloud_password", "Nextcloud", false),
        ), l)
        assertEquals(listOf("Carte", "Recherche", "Nextcloud"), ReglagesWire.groups(l).map { it.first })
        assertEquals(listOf("mapbox_public_token", "traffic_key"), ReglagesWire.groups(l)[0].second.map { it.name })
    }

    @Test fun `Tavily is no longer a key the application sends`() = runTest {
        assertFalse("tavily_key" in ReglagesWire.NAMES)
        try { client(KeysScripted()).reglageCle("tavily_key", "x"); fail() } catch (e: SiteException) { assertEquals("Clé inconnue.", e.message) }
    }

    @Test fun `a list that is not one is said, never half read`() = runTest {
        for (b in listOf("pas du json", "[]", """{"keys":[]}""", """{"ok":false,"keys":[]}""", """{"ok":true}""", """{"ok":true,"keys":{}}""")) {
            try { client(KeysScripted(200 to b)).reglagesCles(); fail(b) } catch (e: SiteException) { assertEquals("Réponse du site illisible.", e.message) }
        }
    }

    @Test fun `403 says this device is not an administrator`() = runTest {
        try { client(KeysScripted(403 to """{"ok":false,"error":"not allowed"}""")).reglagesCles(); fail() } catch (e: SiteException) {
            assertEquals(403, e.status)
            assertEquals("Cet appareil n'est pas administrateur.", e.message)
            assertEquals("not allowed", e.error)
        }
    }

    @Test fun `404 says to update Igor, for reading and for sending`() = runTest {
        try { client(KeysScripted(404 to "{}")).reglagesCles(); fail() } catch (e: SiteException) {
            assertEquals(404, e.status); assertTrue(e.message!!.contains("mettez Igor à jour"))
        }
        try { client(KeysScripted(404 to "Not found")).reglageCle("foursquare_key", secret); fail() } catch (e: SiteException) {
            assertEquals(404, e.status); assertTrue(e.message!!.contains("mettez Igor à jour"))
        }
    }

    @Test fun `replacing a key sends its name and value, signed`() = runTest {
        val t = KeysScripted(200 to """{"ok":true,"name":"foursquare_key","set":true}""")
        val s = client(t).reglageCle("foursquare_key", secret)
        assertEquals(KeyState("foursquare_key", true), s)
        assertEquals("POST https://igor.example/site/app/reglages/cles", t.calls.single())
        val b = body(t.bodies[0])
        assertEquals("foursquare_key", b["name"]!!.jsonPrimitive.content)
        assertEquals(secret, b["value"]!!.jsonPrimitive.content)
        assertEquals("application/json", t.headers[0]["Content-Type"])
        assertFalse(s.toString().contains(secret))
    }

    @Test fun `erasing a key sends null`() = runTest {
        val t = KeysScripted(200 to """{"ok":true,"name":"traffic_key","set":false}""")
        assertEquals(KeyState("traffic_key", false), client(t).reglageCle("traffic_key", null))
        assertEquals(JsonNull, body(t.bodies[0])["value"])
    }

    @Test fun `an answer about another key, or unreadable, is refused`() = runTest {
        for (b in listOf("""{"ok":true,"name":"here_key","set":true}""", """{"ok":true,"name":"foursquare_key"}""", """{"ok":false,"name":"foursquare_key","set":true}""", "rien")) {
            try { client(KeysScripted(200 to b)).reglageCle("foursquare_key", secret); fail(b) } catch (e: SiteException) {
                assertEquals("Réponse du site illisible.", e.message)
            }
        }
    }

    @Test fun `nothing is sent for an unknown key or a value the site would refuse`() = runTest {
        val t = KeysScripted()
        val c = client(t)
        val bad = listOf(
            "inventee" to "x", "foursquare_key" to "", "foursquare_key" to "a".repeat(513), "foursquare_key" to "deux\nlignes", "foursquare_key" to "tab\tulation",
            "mapbox_public_token" to "sk.abc", "nextcloud_url" to "http://nuage.example",
        )
        for ((n, v) in bad) {
            try { c.reglageCle(n, v); fail("$n") } catch (e: SiteException) { assertEquals(0, e.status); assertFalse(e.message!!.contains(v.ifEmpty { "\u0000" })) }
        }
        assertEquals(0, t.calls.size)
        assertNull(ReglagesWire.problem("foursquare_key", "a".repeat(512)))
        assertNull(ReglagesWire.problem("mapbox_public_token", "pk.abc"))
        assertNull(ReglagesWire.problem("nextcloud_url", "https://nuage.example"))
    }

    @Test fun `the value is in no exception, even when the site repeats it`() = runTest {
        val echo = """{"ok":false,"error":"bad value $secret"}"""
        for (status in listOf(400, 401, 403, 404, 429, 500, 502, 503)) {
            try { client(KeysScripted(status to echo)).reglageCle("foursquare_key", secret); fail("$status") } catch (e: SiteException) {
                assertEquals(status, e.status)
                val all = listOf(e.message, e.error, e.toString(), e.stackTraceToString()).joinToString(" ")
                assertFalse("$status : $all", all.contains(secret))
            }
        }
        try { client(KeysScripted(200 to """{"ok":true,"name":"x","value":"$secret"}""")).reglageCle("foursquare_key", secret); fail() } catch (e: SiteException) {
            assertFalse(e.stackTraceToString().contains(secret))
        }
    }

    @Test fun `other refusals are said in words`() {
        assertEquals("Valeur refusée par le site.", ReglagesWire.refusal(400))
        assertEquals("Trop de demandes : réessayez dans une minute.", ReglagesWire.refusal(429))
        assertEquals("Le service des clés (igor-geo) ne répond pas.", ReglagesWire.refusal(502))
        assertEquals("Le site a répondu 500.", ReglagesWire.refusal(500))
    }

    @Test fun `only an administrator phone shows the settings, never the tablet nor the car radio`() {
        assertTrue(DeviceRules.siteSettings("telephone", true))
        assertFalse(DeviceRules.siteSettings("telephone", false))
        assertFalse(DeviceRules.siteSettings("tablette", true))
        assertFalse(DeviceRules.siteSettings("autoradio", true))
    }
}
