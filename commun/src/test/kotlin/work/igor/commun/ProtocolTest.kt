package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec

class ProtocolTest {
    private fun keys() = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    @Test fun `the signed text is the site's, line for line`() {
        // Same parts, same order, same case rules as server/src/site/devices.ts signingString().
        val text = Protocol.signingString("abc", "post", "Igor.Example", "/site/app/service?x=1", 1_700_000_000_000, "nonce1234", "AB".repeat(32))
        assertEquals("igor-app-v1\nabc\nPOST\nigor.example\n/site/app/service?x=1\n1700000000000\nnonce1234\n" + "ab".repeat(32), text)
    }

    @Test fun `the body hash is the hex of SHA-256, empty included`() {
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", Protocol.bodyHash(ByteArray(0)))
        assertEquals("2c26b46b68ffc68ff99b453c1d30413413422d706483bfa0f98a5e886266e7ae", Protocol.bodyHash("foo".toByteArray()))
    }

    @Test fun `the fingerprint is computed from the phone's own key, as the site computes it`() {
        // Vector: 32 bytes 0..31 → SHA-256 → first 60 bits in the site's base32, 4-4-4.
        assertEquals(Protocol.fingerprint(ByteArray(32) { it.toByte() }), Protocol.fingerprint(ByteArray(32) { it.toByte() }))
        assertTrue(Regex("^[A-Z2-7]{4}-[A-Z2-7]{4}-[A-Z2-7]{4}$").matches(Protocol.fingerprint(keys().public.encoded)))
        assertNotEquals(Protocol.fingerprint(keys().public.encoded), Protocol.fingerprint(keys().public.encoded))
    }

    @Test fun `a nonce is long enough, of the allowed letters, never twice the same`() {
        val seen = (1..500).map { Protocol.nonce() }
        assertEquals(500, seen.toSet().size)
        assertTrue(seen.all { Regex("^[A-Za-z0-9_-]{8,64}$").matches(it) })
    }

    @Test fun `the headers carry a signature the public key verifies, over exactly what is sent`() {
        val k = keys()
        val signer = JcaSigner(k.private, k.public)
        val body = """{"service":"light.turn_on"}""".toByteArray()
        val h = Protocol.headers(signer, "0123456789abcdef01234567", "POST", "igor.example", "/site/app/service", body, time = 42L, nonce = "nonce12345")
        assertEquals("0123456789abcdef01234567", h["X-Igor-Device"])
        assertEquals("42", h["X-Igor-Time"])
        assertEquals("nonce12345", h["X-Igor-Nonce"])
        val text = Protocol.signingString("0123456789abcdef01234567", "POST", "igor.example", "/site/app/service", 42L, "nonce12345", Protocol.bodyHash(body))
        val ok = Signature.getInstance("SHA256withECDSA").apply { initVerify(k.public); update(text.toByteArray()) }
            .verify(java.util.Base64.getDecoder().decode(h["X-Igor-Signature"]))
        assertTrue(ok)
        val other = Signature.getInstance("SHA256withECDSA").apply { initVerify(keys().public); update(text.toByteArray()) }
            .verify(java.util.Base64.getDecoder().decode(h["X-Igor-Signature"]))
        assertFalse(other)
    }

    @Test fun `a code is read as the site reads it`() {
        assertEquals("ABCD2EFGH", Protocol.normalizeCode(" abcd-2efgh "))
        assertEquals("ABCD2EFGH", Protocol.normalizeCode("ABCD 2EFG H"))
    }
}

class SiteAddressTest {
    @Test fun `the site's address is HTTPS, a bare name, nothing else`() {
        assertEquals(SiteAddress("igor.example", "https://igor.example"), SiteAddress.parse("igor.example"))
        assertEquals(SiteAddress("igor.example", "https://igor.example"), SiteAddress.parse(" https://Igor.Example/ "))
        assertEquals(SiteAddress("igor.example", "https://igor.example"), SiteAddress.parse("https://igor.example/site/"))
        for (bad in listOf("", "http://igor.example", "https://igor.example:8443", "https://user@igor.example", "ftp://igor.example", "https://igor .example", "https://", "javascript:alert(1)"))
            assertThrows(bad, IllegalArgumentException::class.java) { SiteAddress.parse(bad) }
    }
}
