package work.igor.commun.coeur

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.SiteException

/** Le lien avec Home Assistant (contrat K1) : réponses écrites à la main, codes inventés. */
class ClientLienHaTest {
    private val h = 1_765_000_000_000L

    @Test fun `the link is read, missing dates are null, a bad answer is refused`() = runTest {
        val p = FaussePorte(200 to """{"lie":true,"lieA":$h,"vuA":${h + 60_000}}""", 200 to """{"lie":false}""", 200 to """{"rien":1}""")
        val c = ClientLienHa(p)
        assertEquals(EtatLienHa(true, h, h + 60_000), c.etat())
        assertEquals("GET", p.appels[0].first)
        assertEquals("/site/app/reglages/ha", p.appels[0].second)
        assertEquals(EtatLienHa(false, null, null), c.etat())
        val e = runCatching { c.etat() }.exceptionOrNull() as SiteException
        assertEquals(CoeurWire.ILLISIBLE, e.message)
    }

    @Test fun `a pairing code is asked, read only in its exact form`() = runTest {
        val p = FaussePorte(200 to """{"code":"ABCD-EF23","expire":${h + 600_000}}""", 200 to """{"code":"<script>","expire":1}""")
        val c = ClientLienHa(p)
        val code = c.nouveauCode()
        assertEquals("ABCD-EF23", code.code)
        assertEquals(h + 600_000, code.expire)
        assertEquals("POST", p.appels[0].first)
        assertEquals("/site/app/reglages/ha/code", p.appels[0].second)
        assertFalse(code.toString().contains("ABCD"))
        assertTrue(runCatching { c.nouveauCode() }.exceptionOrNull() is SiteException)
    }

    @Test fun `unlinking deletes`() = runTest {
        val p = FaussePorte(200 to """{"lie":false}""")
        ClientLienHa(p).delie()
        assertEquals("DELETE", p.appels[0].first)
        assertEquals("/site/app/reglages/ha", p.appels[0].second)
    }

    @Test fun `the time left is said in minutes and seconds, then expired`() {
        assertEquals("9 min 05 s", CodeHa("ABCD-EF23", h + 545_000).reste(h))
        assertEquals("42 s", CodeHa("ABCD-EF23", h + 42_000).reste(h))
        assertNull(CodeHa("ABCD-EF23", h).reste(h))
    }
}
