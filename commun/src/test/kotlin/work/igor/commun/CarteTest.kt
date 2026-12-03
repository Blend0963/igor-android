package work.igor.commun

import kotlinx.coroutines.runBlocking
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CarteTest {
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val site = SiteAddress("igor.example", "https://igor.example")
    private fun client(t: Transport) = SiteClient(site, JcaSigner(keys.private, keys.public), t, "0123456789abcdef01234567", clock = { 1_000L })

    @Test fun `the public token and the style come from the site`() {
        val c = CarteMapbox.lis("""{"token":"pk.abc","style":"mapbox://styles/mapbox/standard"}""")
        assertEquals("pk.abc", c.jeton)
        assertEquals("mapbox://styles/mapbox/standard", c.style)
    }

    @Test fun `without a style, Mapbox Standard`() {
        assertEquals(null, CarteMapbox.lis("""{"token":"pk.abc","style":""}""").style)
        assertEquals(null, CarteMapbox.lis("""{"token":"pk.abc"}""").style)
    }

    @Test fun `a style that is not Mapbox's is ignored`() {
        assertEquals(null, CarteMapbox.lis("""{"token":"pk.abc","style":"https://ailleurs.example/style.json"}""").style)
    }

    @Test fun `a secret token is never taken, an empty one says what to do`() {
        for (corps in listOf("""{"token":"sk.secret"}""", """{"token":""}""", """{}""", "pas du json")) {
            try { CarteMapbox.lis(corps); fail(corps) } catch (e: SiteException) {
                assertTrue(e.message!!.contains("jeton public"))
            }
        }
    }

    @Test fun `the light follows the hour`() {
        assertEquals("night", Lumiere.preset(2))
        assertEquals("dawn", Lumiere.preset(7))
        assertEquals("day", Lumiere.preset(13))
        assertEquals("dusk", Lumiere.preset(19))
        assertEquals("night", Lumiere.preset(22))
    }

    @Test fun `Explorer asks the site at the map's door`() = runBlocking {
        val t = CarteScripted(200 to """{"token":"pk.xyz","style":null}""")
        assertEquals("pk.xyz", client(t).carte().jeton)
        assertEquals("GET https://igor.example/site/app/geo/mapbox", t.urls[0])
    }

    @Test fun `a role without the map says so`() = runBlocking {
        try { client(CarteScripted(403 to "{}")).carte(); fail() } catch (e: SiteException) {
            assertEquals(403, e.status)
            assertEquals("Ce téléphone n'a pas le droit d'ouvrir la carte.", e.message)
        }
    }

    @Test fun `a site without the map's door says to update Igor`() = runBlocking {
        try { client(CarteScripted(404 to "{}")).carte(); fail() } catch (e: SiteException) {
            assertEquals(404, e.status)
            assertEquals("Le site n'a pas encore la carte : mettez Igor à jour (0.63.0 ou plus).", e.message)
        }
    }
}

private class CarteScripted(vararg answers: Pair<Int, String>) : Transport {
    private val queue = ArrayDeque(answers.toList())
    val urls = mutableListOf<String>()
    override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
        urls += "$method $url"
        val (s, t) = queue.removeFirst()
        return Answer(s, t)
    }
}
