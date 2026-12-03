package work.igor.commun

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

class CardSourceTest {
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private fun client(vararg answers: Pair<Int, String>): SiteClient {
        val q = ArrayDeque(answers.toList())
        val t = object : Transport {
            override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
                val (s, b) = q.removeFirst(); return Answer(s, b)
            }
        }
        return SiteClient(SiteAddress("igor.example", "https://igor.example"), JcaSigner(keys.private, keys.public), t, "0123456789abcdef01234567", clock = { 1L })
    }

    @Test fun `a refusal or a site gone reads as nothing, never a crash`() = runTest {
        assertNull(SiteCardSource { client(403 to "{}") }.read("nives.journal"))
        assertNull(SiteCardSource { client(200 to "pas du json") }.registry())
        assertNull(SiteCardSource { client(200 to """{"resultat":null}""") }.read("nives.journal"))
        assertNull(SiteCardSource { null }.history(listOf("sensor.a"), 1))
        // No picture on a transport without bytes.
        assertNull(SiteCardSource { client() }.image("camera.a"))
    }

    @Test fun `the last answers are kept, 64 at most`() {
        val s = SiteCardSource { null }
        repeat(70) { s.keep("k$it", it) }
        assertNull(s.kept("k0"))
        assertEquals(69, s.kept("k69"))
    }
}
