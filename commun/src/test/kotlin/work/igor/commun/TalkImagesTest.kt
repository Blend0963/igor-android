package work.igor.commun

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.coeur.ImageJointe
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

/** Les images dans la conversation (`/site/app/igor/ask` accepte `images` comme K3) et le flux signé d'un envoi (POST). */
class TalkImagesTest {
    private class Script(vararg answers: Pair<Int, String>) : Transport {
        val bodies = mutableListOf<String>()
        val urls = mutableListOf<String>()
        private val queue = ArrayDeque(answers.toList())
        override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
            urls += url; bodies += body?.decodeToString() ?: ""
            val (s, t) = queue.removeFirst(); return Answer(s, t)
        }
    }

    private class Flux(val status: Int, val lines: List<String>) : StreamTransport {
        val opened = mutableListOf<Pair<String, Map<String, String>>>()
        val bodies = mutableListOf<String>()
        override suspend fun open(url: String, headers: Map<String, String>): StreamAnswer = throw IllegalStateException()
        override suspend fun post(url: String, headers: Map<String, String>, body: ByteArray): StreamAnswer {
            opened += url to headers; bodies += body.decodeToString()
            return StreamAnswer(status, if (status == 200) "" else """{"error":"clock","serverTime":5000000}""", kotlinx.coroutines.flow.flowOf(*lines.toTypedArray()))
        }
    }

    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val signer = JcaSigner(keys.private, keys.public)
    private val site = SiteAddress("igor.example", "https://igor.example")

    @Test fun `a question with images sends them as K3 says`() = runTest {
        val t = Script(200 to """{"answer":"Une facture d'électricité.","actions":[]}""")
        val c = SiteClient(site, signer, t, "0123456789abcdef01234567", clock = { 1_000_000L })
        val r = c.ask("Qu'est-ce que c'est ?", listOf(ImageJointe("image/jpeg", byteArrayOf(1, 2, 3))))
        assertEquals("Une facture d'électricité.", r.text)
        val o = Json.parseToJsonElement(t.bodies[0]).jsonObject
        assertEquals("AQID", o["images"]!!.jsonArray[0].jsonObject["donnees"]!!.jsonPrimitive.content)
        // Sans image : le corps d'avant, inchangé.
        val t2 = Script(200 to """{"answer":"Oui.","actions":[]}""")
        SiteClient(site, signer, t2, "0123456789abcdef01234567", clock = { 1_000_000L }).ask("Ça va ?")
        assertFalse(t2.bodies[0].contains("images"))
    }

    @Test fun `the conversation keeps how many images went with a line`() = runTest {
        var vu: List<ImageJointe>? = null
        val talk = Talk(ask = { Reply("non", emptyList()) }, transcribe = { _, _ -> "" }, askWith = { q, imgs -> vu = imgs; Reply("Un chat.", emptyList()) })
        talk.say("", listOf(ImageJointe("image/png", byteArrayOf(9))))
        assertEquals(1, vu!!.size)
        assertEquals(Said(true, "Qu'est-ce que c'est ?", pieces = 1), talk.lines.value[0])
        assertEquals("Un chat.", talk.lines.value[1].text)
    }

    @Test fun `too many images, nothing is asked, the reason is said`() = runTest {
        var asked = false
        val talk = Talk(ask = { asked = true; Reply("", emptyList()) }, transcribe = { _, _ -> "" }, askWith = { _, _ -> asked = true; Reply("", emptyList()) })
        talk.say("x", List(5) { ImageJointe("image/png", byteArrayOf(1)) })
        assertFalse(asked)
        assertTrue(talk.lines.value.last().failed)
        assertEquals("4 images au plus.", talk.lines.value.last().text)
    }

    @Test fun `a signed POST stream learns the site's clock once, then opens`() = runTest {
        val f = Flux(401, emptyList())
        val c = SiteClient(site, signer, Script(), "0123456789abcdef01234567", clock = { 1_000_000L }, stream = f)
        val a = c.porteFlux().flux("POST", "/site/app/fils/f-1/message", """{"texte":"x"}""".toByteArray())
        assertEquals(401, a.status)
        assertEquals(2, f.opened.size)
        assertEquals("https://igor.example/site/app/fils/f-1/message", f.opened[0].first)
        assertTrue(f.opened[1].second["X-Igor-Signature"]!!.isNotBlank())
        assertEquals("""{"texte":"x"}""", f.bodies[1])
        assertEquals(4_000_000L, c.clockOffset)
    }
}
