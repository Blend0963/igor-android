package work.igor.commun

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

/**
 * Une question DITE au micro part avec `"voix": true` (`POST /site/app/igor/ask`) : le cœur répond alors dans le style de
 * la voix de la maison. Une question TAPÉE n'envoie jamais ce champ : son corps reste celui d'avant.
 */
class QuestionDiteTest {
    private class Script(vararg answers: Pair<Int, String>) : Transport {
        val bodies = mutableListOf<String>()
        private val queue = ArrayDeque(answers.toList())
        override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
            bodies += body?.decodeToString() ?: ""
            val (s, t) = queue.removeFirst(); return Answer(s, t)
        }
    }

    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val site = SiteAddress("igor.example", "https://igor.example")
    private fun client(t: Transport) = SiteClient(site, JcaSigner(keys.private, keys.public), t, "0123456789abcdef01234567", clock = { 1_000_000L })

    @Test fun `avec voix - le champ voix vaut vrai`() = runTest {
        val t = Script(200 to """{"answer":"Il fait 21 degrés.","actions":[]}""")
        client(t).ask("Quelle température ?", voix = true)
        val o = Json.parseToJsonElement(t.bodies[0]).jsonObject
        assertTrue(o["voix"]!!.jsonPrimitive.boolean)
        assertEquals("Quelle température ?", o["text"]!!.jsonPrimitive.content)
    }

    @Test fun `sans voix - le corps est celui d'avant, sans le champ`() = runTest {
        val t = Script(200 to """{"answer":"Oui.","actions":[]}""", 200 to """{"answer":"Oui.","actions":[]}""")
        client(t).ask("Ça va ?")
        client(t).ask("Ça va ?", voix = false)
        for (b in t.bodies) {
            assertNull(Json.parseToJsonElement(b).jsonObject["voix"])
            assertEquals("""{"text":"Ça va ?"}""", b)
        }
    }

    @Test fun `la conversation - dite au micro ou dans l'assistant vocal, avec voix, tapee ailleurs, sans`() = runTest {
        val voix = mutableListOf<Boolean>()
        val talk = Talk(
            ask = { voix += false; Reply("Tapée.", emptyList()) },
            transcribe = { _, _ -> "quelle heure est-il" },
            askSpoken = { voix += true; Reply("Dite.", emptyList()) },
        )
        talk.say("Quelle heure est-il ?")
        talk.spoken(ByteArray(10), "audio/mp4")
        // L'assistant vocal (« que du vocal ») : une question tapée y part aussi avec voix.
        talk.say("Et demain ?", voix = true)
        assertEquals(listOf(false, true, true), voix)
        assertEquals(listOf("Quelle heure est-il ?", "Tapée.", "quelle heure est-il", "Dite.", "Et demain ?", "Dite."), talk.lines.value.map { it.text })
    }

    @Test fun `la conversation - sans chemin dit, la question dite passe par le chemin ecrit`() = runTest {
        var demandes = 0
        val talk = Talk(ask = { demandes++; Reply("Ok.", emptyList()) }, transcribe = { _, _ -> "bonsoir" })
        talk.spoken(ByteArray(10), "audio/mp4")
        assertEquals(1, demandes)
        assertFalse(talk.lines.value.last().failed)
    }
}
