package work.igor.commun

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

private class Script(vararg answers: Pair<Int, String>) : Transport {
    val urls = mutableListOf<String>()
    private val q = ArrayDeque(answers.toList())
    override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
        urls += url
        val (s, b) = q.removeFirst()
        return Answer(s, b)
    }
}

class PairingTest {
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val signer = JcaSigner(keys.private, keys.public)
    private val saved = mutableListOf<Saved>()
    private fun flow(t: Transport) = Pairing(signer, { t }, save = { saved += it }, pause = {})

    @Test fun `a bad address or an empty code is refused before anything is sent`() = runTest {
        val t = Script()
        assertEquals(PairingState.Error("Le site s'ouvre en https."), flow(t).start("http://igor.example", "ABCD2EFGH"))
        assertEquals(PairingState.Error("Le code a neuf caractères."), flow(t).start("igor.example", "ab-cd"))
        assertTrue(t.urls.isEmpty())
    }

    @Test fun `claimed, it shows this phone's print and waits, confirmed, it is saved`() = runTest {
        val me = """{"id":"0123456789abcdef01234567","name":"Téléphone","role":"telephone","disarm":true,"talk":true,"locked":false}"""
        val t = Script(200 to """{"deviceId":"0123456789abcdef01234567","fingerprint":"XXXX-XXXX-XXXX"}""", 401 to """{"error":"refused"}""", 401 to """{"error":"refused"}""", 200 to me)
        val f = flow(t)
        val waiting = f.start("igor.example", "abcd-2efgh") as PairingState.Waiting
        assertEquals(Protocol.fingerprint(keys.public.encoded), waiting.fingerprint)
        assertEquals(PairingState.Paired("Téléphone", "telephone"), f.waitForOwner(waiting))
        assertEquals(listOf(Saved("igor.example", "0123456789abcdef01234567")), saved)
        assertEquals(4, t.urls.size)
    }

    @Test fun `the owner not confirming in ten minutes ends the wait, and nothing is saved`() = runTest {
        val answers = arrayOf(200 to """{"deviceId":"0123456789abcdef01234567","fingerprint":"X"}""") + Array(200) { 401 to """{"error":"refused"}""" }
        val f = flow(Script(*answers))
        val waiting = f.start("igor.example", "ABCD2EFGH") as PairingState.Waiting
        assertEquals(PairingState.Error("Pas de confirmation sur le site en dix minutes : recommencez avec un nouveau code."), f.waitForOwner(waiting))
        assertTrue(saved.isEmpty())
    }

    @Test fun `a refusal of the site is said in words`() = runTest {
        assertEquals(PairingState.Error("Code faux ou périmé."), flow(Script(403 to """{"error":"refused"}""")).start("igor.example", "ABCD2EFGH"))
    }

    @Test fun `a site that cannot be reached is said so`() = runTest {
        val down = object : Transport { override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer = throw java.io.IOException("no route") }
        assertEquals(PairingState.Error("Le site ne répond pas. Vérifiez l'adresse et la connexion."), flow(down).start("igor.example", "ABCD2EFGH"))
    }
}

class PairingReviewTest {
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val signer = JcaSigner(keys.private, keys.public)

    @Test fun `the wait goes on through a site that is busy or restarting`() = runTest {
        val me = """{"id":"0123456789abcdef01234567","name":"T","role":"telephone"}"""
        val t = Script(502 to "{}", 429 to "{}", 401 to """{"error":"clock","serverTime":1}""", 401 to """{"error":"clock","serverTime":1}""", 200 to me)
        val saved = mutableListOf<Saved>()
        val f = Pairing(signer, { t }, save = { saved += it }, pause = {})
        val w = PairingState.Waiting(SiteAddress("igor.example", "https://igor.example"), "0123456789abcdef01234567", "X")
        assertEquals(PairingState.Paired("T", "telephone"), f.waitForOwner(w))
        assertEquals(1, saved.size)
    }

    @Test fun `a waiting pairing can be taken up again after the application was closed`() = runTest {
        val f = Pairing(signer, { Script() }, save = {}, pause = {})
        val w = f.resume("igor.example", "0123456789abcdef01234567")
        assertEquals(PairingState.Waiting(SiteAddress("igor.example", "https://igor.example"), "0123456789abcdef01234567", Protocol.fingerprint(keys.public.encoded)), w)
    }
}
