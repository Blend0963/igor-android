package work.igor.commun

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

/** A site that answers from a script, with the raw bytes sent. */
private class Scripted(vararg answers: Pair<Int, String>) : Transport {
    val urls = mutableListOf<String>()
    val headers = mutableListOf<Map<String, String>>()
    val bodies = mutableListOf<ByteArray?>()
    private val queue = ArrayDeque(answers.toList())
    override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
        urls += "$method $url"; this.headers += headers; bodies += body
        val (s, t) = queue.removeFirst()
        return Answer(s, t)
    }
}

class SiteClientMoreTest {
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val signer = JcaSigner(keys.private, keys.public)
    private val site = SiteAddress("igor.example", "https://igor.example")
    private fun client(t: Transport) = SiteClient(site, signer, t, "0123456789abcdef01234567", clock = { 1_000_000L })

    @Test fun `me tells an administrator its dashboards, home and what it edits`() = runTest {
        val c = client(Scripted(200 to """{"id":"0123456789abcdef01234567","name":"Tél","role":"telephone","disarm":true,"talk":true,"locked":false,
            "admin":true,"views":null,"dashboards":["igor-admin","igor-pc"],"home":"/igor-admin","edit":["igor-admin"]}"""))
        val me = c.me()!!
        assertTrue(me.admin)
        assertEquals(null, me.views)
        assertEquals(listOf("igor-admin", "igor-pc"), me.dashboards)
        assertEquals("/igor-admin", me.home)
        assertEquals(listOf("igor-admin"), me.edit)
    }

    @Test fun `me tells a tablet its views, and nothing it may not have`() = runTest {
        val c = client(Scripted(200 to """{"id":"x","name":"Tablette","role":"tablette","disarm":false,"talk":false,"locked":false,
            "admin":false,"views":["commandes"],"dashboards":["igor-admin"],"home":null,"edit":["igor-admin"]}"""))
        val me = c.me()!!
        assertEquals(listOf("commandes"), me.views)
        assertEquals(false, me.admin)
        // Only an administrator edits, whatever the site says.
        assertEquals(emptyList<String>(), me.edit)
        assertEquals(null, me.home)
    }

    @Test fun `an old site without the new fields reads as a plain phone`() = runTest {
        val me = client(Scripted(200 to """{"id":"x","name":"T","role":"telephone","disarm":false,"talk":true,"locked":false}""")).me()!!
        assertEquals(false, me.admin)
        assertEquals(emptyList<String>(), me.dashboards)
        assertEquals(null, me.views)
    }

    @Test fun `the dashboards list, with bad entries left out`() = runTest {
        val t = Scripted(200 to """[{"url_path":"igor-admin","title":"Admin"},{"url_path":"../x","title":"y"},{"title":"z"},{"url_path":"igor-pc"}]""")
        assertEquals(listOf(BoardRef("igor-admin", "Admin"), BoardRef("igor-pc", "igor-pc")), client(t).tableaux())
        assertEquals("GET https://igor.example/site/app/tableaux", t.urls[0])
    }

    @Test fun `a dashboard comes with its views and icons`() = runTest {
        val t = Scripted(200 to """{"title":"Admin","views":[{"path":"commandes","title":"Commandes","cards":[]}],"icons":{"mdi:lamp":"M1 2Z","mdi:x":3}}""")
        val raw = client(t).tableau("igor-admin")
        assertEquals("Admin", raw.title)
        assertEquals(1, raw.views.size)
        assertEquals(mapOf("mdi:lamp" to "M1 2Z"), raw.icons)
        assertEquals("GET https://igor.example/site/app/tableau/igor-admin", t.urls[0])
    }

    @Test fun `a dashboard name that is not one is never sent`() = runTest {
        val t = Scripted()
        assertTrue(runCatching { client(t).tableau("../states") }.exceptionOrNull() is SiteException)
        assertTrue(t.urls.isEmpty())
    }

    @Test fun `a dashboard the site does not give says so`() = runTest {
        val e = runCatching { client(Scripted(404 to """{"error":"not found"}""")).tableau("igor-pc") }.exceptionOrNull()
        assertEquals("Ce tableau n'est pas ouvert à cet appareil.", e!!.message)
    }

    @Test fun `the voice is sent as it is, signed with its own type`() = runTest {
        val t = Scripted(200 to """{"text":"allume le salon"}""")
        val audio = byteArrayOf(0, 1, 2, 3, -1)
        assertEquals("allume le salon", client(t).transcribe(audio, "audio/mp4"))
        assertEquals("POST https://igor.example/site/app/igor/stt", t.urls[0])
        assertEquals("audio/mp4", t.headers[0]["Content-Type"])
        assertTrue(audio.contentEquals(t.bodies[0]!!))
        assertTrue(t.headers[0]["X-Igor-Signature"]!!.isNotBlank())
    }

    @Test fun `the voice refused or lost says why`() = runTest {
        assertEquals("La transcription ne répond pas.", runCatching { client(Scripted(502 to "{}")).transcribe(byteArrayOf(1), "audio/mp4") }.exceptionOrNull()!!.message)
        assertEquals("L'enregistrement est trop long.", runCatching { client(Scripted(413 to "{}")).transcribe(byteArrayOf(1), "audio/mp4") }.exceptionOrNull()!!.message)
        val t = Scripted()
        assertTrue(runCatching { client(t).transcribe(byteArrayOf(), "audio/mp4") }.exceptionOrNull() is SiteException)
        assertTrue(runCatching { client(t).transcribe(byteArrayOf(1), "text/html") }.exceptionOrNull() is SiteException)
        assertTrue(t.urls.isEmpty())
    }

    @Test fun `Igor's answer brings the cards that answer`() = runTest {
        val t = Scripted(200 to """{"answer":"Voilà.","actions":[],"scene":[{"type":"tile","entity":"light.salon"},3,"x"]}""")
        val r = client(t).ask("le salon")
        assertEquals("Voilà.", r.text)
        assertEquals(1, r.scene.size)
        assertEquals(JsonPrimitive("tile"), r.scene[0]["type"])
    }

    @Test fun `a device turn says which model answered and how long it took (lot 2)`() = runTest {
        val r = client(Scripted(200 to """{"answer":"Voilà.","actions":[],"modele":"local","ms":812}""")).ask("x", voix = true)
        assertEquals("local", r.modele)
        assertEquals(812L, r.ms)
        // Un mot inconnu, une durée fausse : rien.
        val r2 = client(Scripted(200 to """{"answer":"Voilà.","modele":"gpt","ms":"vite"}""")).ask("x")
        assertEquals(null, r2.modele)
        assertEquals(null, r2.ms)
    }

    @Test fun `an answer sent to Mistral says why (aiguille or repli)`() = runTest {
        assertEquals("aiguille", client(Scripted(200 to """{"answer":"Ok.","modele":"en_ligne","aiguille":true}""")).ask("x").modele)
        assertEquals("repli", client(Scripted(200 to """{"answer":"Ok.","modele":"en_ligne","repli":true}""")).ask("x").modele)
        assertEquals("en_ligne", client(Scripted(200 to """{"answer":"Ok.","modele":"en_ligne","repli":"oui"}""")).ask("x").modele)
        // Le local qui a répondu reste local, quoi que disent les autres champs.
        assertEquals("local", client(Scripted(200 to """{"answer":"Ok.","modele":"local","aiguille":true}""")).ask("x").modele)
    }

    @Test fun `Igor busy or away says so`() = runTest {
        assertEquals("Trop de questions : attendez une minute.", runCatching { client(Scripted(429 to "{}")).ask("x") }.exceptionOrNull()!!.message)
        assertEquals("Igor ne répond pas.", runCatching { client(Scripted(502 to "{}")).ask("x") }.exceptionOrNull()!!.message)
    }
}
