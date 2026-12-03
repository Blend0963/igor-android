package work.igor.commun.explorer

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.BinaryAnswer
import work.igor.commun.JcaSigner
import work.igor.commun.Protocol
import work.igor.commun.SiteAddress
import work.igor.commun.SiteClient
import work.igor.commun.Transport
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

class GeoTest {
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val site = SiteAddress("igor.example", "https://igor.example")
    private val id = "0123456789abcdef01234567"
    private fun geo(t: Transport) = SiteClient(site, JcaSigner(keys.private, keys.public), t, id, clock = { 1_000L }).geo()

    // --- les chemins, comme geo-relay.ts (geoPath) ---
    @Test fun `plain paths of igor-geo pass`() {
        for (c in listOf("places", "places/info", "spare/14/8299/5632.mvt", "call/route", "trips/0123456789abcdef0123", "spare/fonts/Barlow%20Regular/0-255.pbf"))
            assertTrue(c, GeoChemin.valide(c))
    }

    @Test fun `what geo-relay refuses is refused before leaving the phone`() {
        for (c in listOf("", "/places", "places/", "a//b", "../me", "a/../b", "a/./b", "internal/position", "INTERNAL/x", "%69nternal/x",
                "a%2Fb", "a%2fb", "a\\b", "a b", "a{b}", "é", "a?b", "a#b", "x".repeat(513)))
            assertFalse(c, GeoChemin.valide(c))
    }

    @Test fun `parameters are encoded so the site's query rule holds`() {
        val q = GeoChemin.adresse("places/near", linkedMapOf("p" to "48.85,2.35;48.86,2.36", "s" to "café crème", "r" to "3000"))
        assertEquals("/site/app/geo/places/near?p=48.85%2C2.35%3B48.86%2C2.36&s=caf%C3%A9+cr%C3%A8me&r=3000", q)
        assertTrue(Regex("^[\\x21-\\x22\\x24-\\x7e]*$").matches(q.substringAfter('?')))
        assertEquals("/site/app/geo/health", GeoChemin.adresse("health", emptyMap()))
    }

    @Test fun `a refused path throws, nothing is sent`() = runBlocking {
        val t = Scripted()
        try { geo(t).get("../me"); fail() } catch (e: GeoException) { assertEquals(0, e.status) }
        assertTrue(t.asked.isEmpty())
    }

    // --- les demandes ---
    @Test fun `get signs and reads the JSON`() = runBlocking {
        val t = Scripted(200 to """{"ok":true,"place":{"id":"n1"}}""")
        val o = geo(t).get("places/info", mapOf("id" to "n1")).jsonObject
        assertEquals("n1", o["place"]!!.jsonObject["id"]!!.jsonPrimitive.content)
        assertEquals("GET https://igor.example/site/app/geo/places/info?id=n1", t.asked[0])
        assertEquals(id, t.headers[0]["X-Igor-Device"])
    }

    @Test fun `post sends JSON, signed over its body`() = runBlocking {
        val t = Scripted(200 to """{"ok":true,"z":[1,2],"up":3,"down":4}""")
        geo(t).post("elevation", JsonObject(mapOf("points" to JsonPrimitive("x"))))
        assertEquals("POST https://igor.example/site/app/geo/elevation", t.asked[0])
        assertEquals("application/json", t.headers[0]["Content-Type"])
        assertEquals("""{"points":"x"}""", t.bodies[0]!!.decodeToString())
    }

    @Test fun `a service is called by its name only`() = runBlocking {
        val t = Scripted(200 to """{"enabled":true,"ok":true}""")
        val o = geo(t).appel("route", JsonObject(emptyMap()))
        assertEquals("POST https://igor.example/site/app/geo/call/route", t.asked[0])
        assertEquals(true, o["ok"]!!.jsonPrimitive.content.toBoolean())
        for (bad in listOf("Route", "a/b", "", "x".repeat(41), "../x")) {
            try { geo(Scripted()).appel(bad); fail(bad) } catch (e: GeoException) { assertEquals(0, e.status) }
        }
    }

    @Test fun `refusals are said in French, with igor-geo's own word when it gave one`() = runBlocking {
        val cas = listOf(
            403 to "Ce téléphone n'a pas le droit d'ouvrir la carte.",
            404 to "La carte ne connaît pas cette adresse (mettez Igor à jour ?).",
            429 to "Trop de demandes pour la carte : réessayez plus tard.",
            502 to "La carte (igor-geo) ne répond pas.",
            503 to "La carte (igor-geo) n'est pas réglée sur le site.",
        )
        for ((s, m) in cas) {
            try { geo(Scripted(s to "{}")).get("health"); fail() } catch (e: GeoException) { assertEquals(s, e.status); assertEquals(m, e.message) }
        }
        try { geo(Scripted(400 to """{"error":"zoom 10 à 16"}""")).get("places"); fail() } catch (e: GeoException) {
            assertEquals("La carte a refusé : zoom 10 à 16", e.message)
        }
    }

    @Test fun `bytes come through the binary transport`() = runBlocking {
        val t = Scripted()
        t.binary = BinaryAnswer(200, "image/jpeg", byteArrayOf(1, 2, 3))
        assertArrayEquals(byteArrayOf(1, 2, 3), geo(t).octets("souvenirs/thumb", mapOf("id" to "12", "s" to "256")))
        assertEquals("GET https://igor.example/site/app/geo/souvenirs/thumb?id=12&s=256", t.asked[0])
        t.binary = BinaryAnswer(404, null, ByteArray(0))
        assertNull(geo(t).octets("souvenirs/thumb", mapOf("id" to "13")))
    }

    // --- la signature des requêtes du moteur de carte (fond d'Igor) ---
    @Test fun `the map engine's requests to the site's map door are signed`() {
        val g = geo(Scripted())
        assertEquals("https://igor.example/site/app/geo/", g.base)
        val url = "https://igor.example/site/app/geo/spare/14/8299/5632.mvt"
        val h = g.entetes("GET", url)
        assertNotNull(h)
        val text = Protocol.signingString(id, "GET", "igor.example", "/site/app/geo/spare/14/8299/5632.mvt", h!!["X-Igor-Time"]!!.toLong(), h["X-Igor-Nonce"]!!, Protocol.bodyHash(ByteArray(0)))
        val ok = Signature.getInstance("SHA256withECDSA").run { initVerify(keys.public); update(text.toByteArray()); verify(Base64.getDecoder().decode(h["X-Igor-Signature"])) }
        assertTrue(ok)
        assertNotNull(g.entetes("GET", "https://igor.example/site/app/geo/spare/style.json?t=nuit&b3=1"))
    }

    @Test fun `nothing else is ever signed`() {
        val g = geo(Scripted())
        for (url in listOf(
            "https://api.mapbox.com/styles/v1/x", "http://igor.example/site/app/geo/spare/1/2/3.mvt", "https://igor.example/site/app/me",
            "https://igor.example.evil.com/site/app/geo/spare/1/2/3.mvt", "https://evil.com/?https://igor.example/site/app/geo/x",
            "https://igor.example:8443/site/app/geo/x", "https://user@igor.example/site/app/geo/x", "https://igor.example/site/app/geo/internal/position",
            "https://igor.example/site/app/geo/../me", "https://igor.example/site/app/geo/x#y",
        )) assertNull(url, g.entetes("GET", url))
        assertNull(g.entetes("POST", "https://igor.example/site/app/geo/spare/1/2/3.mvt"))
    }

    @Test fun `only the backgrounds the engine draws are signed - never the person's data`() {
        val g = geo(Scripted())
        val porte = "https://igor.example/site/app/geo/"
        // Ce que les fonds d'Igor, de TomTom et hors ligne font demander au moteur (CarteMapbox, StylesCarte, igor-geo).
        for (c in listOf(
            "basemap/14/8299/5632.png", "spare/14/8299/5632.mvt", "spare/fonts/Noto%20Sans%20Regular/0-255.pbf",
            "spare/fonts/Noto%20Sans%20Regular,Arial/256-511.pbf", "spare/igor-fonts/barlow-500.woff2", "spare/style.json?t=nuit&b3=1",
            "offline/raster/12/2074/1408.png", "offline/style-raster.json",
        )) assertNotNull(c, g.entetes("GET", porte + c))
        // Tout le reste de la porte : les lieux gardés, les trajets, les services, les souvenirs, la voiture…
        for (c in listOf(
            "saved", "saved/12", "trips", "trips/abc", "call/route", "call/car_status", "souvenirs/thumb?id=1", "souvenirs",
            "car/status", "places/info?id=n1", "place/more", "trails?t=1", "elevation", "tomtom/maps/orbis/t/1/0/0.pbf",
            "basemap", "spare", "offline", "Basemap/1/2/3.png", "basemaps/1/2/3.png", "spare%2Fx",
        )) assertNull(c, g.entetes("GET", porte + c))
        assertEquals(setOf("basemap", "spare", "offline"), GeoChemin.FONDS_DU_MOTEUR)
        assertTrue(GeoChemin.duMoteur("spare/1/2/3.mvt"))
        assertFalse(GeoChemin.duMoteur("saved/1"))
        // Fond Mapbox ou IGN : rien ne passe par la porte du site, la signature n'est pas posée.
        assertEquals(setOf(FondCarte.IGOR, FondCarte.TOMTOM, FondCarte.HORS_LIGNE), FondCarte.entries.filter { it.parLeSite }.toSet())
    }

    @Test fun `a single holder - an old one taking itself off does not take off the new one`() {
        val pose = mutableListOf<String?>()
        val u = PoseUnique<String> { pose += it }
        val a = u.pose("A")
        val b = u.pose("B")
        u.retire(a) // l'ancienne Explorer finit après l'ouverture de la nouvelle
        assertEquals(listOf<String?>("A", "B"), pose)
        assertEquals("B", u.posee)
        u.retire(b)
        assertEquals(listOf<String?>("A", "B", null), pose)
        u.retire(b)
        u.retire(null)
        assertEquals(3, pose.size)
        assertNull(u.pose(null))
        assertEquals(3, pose.size)
    }

    @Test fun `the geo source is given to Explorer as the map's was`() {
        SourceGeo.geo = null
        assertNull(SourceGeo.geo)
        val g = geo(Scripted())
        SourceGeo.geo = g
        assertTrue(SourceGeo.geo === g)
        SourceGeo.geo = null
    }
}

private class Scripted(vararg answers: Pair<Int, String>) : Transport {
    private val queue = ArrayDeque(answers.toList())
    val asked = mutableListOf<String>()
    val headers = mutableListOf<Map<String, String>>()
    val bodies = mutableListOf<ByteArray?>()
    var binary: BinaryAnswer? = null
    override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
        asked += "$method $url"; this.headers += headers; bodies += body
        val (s, t) = queue.removeFirst()
        return Answer(s, t)
    }
    override suspend fun fetch(method: String, url: String, headers: Map<String, String>): BinaryAnswer {
        asked += "$method $url"; this.headers += headers
        return binary!!
    }
}
