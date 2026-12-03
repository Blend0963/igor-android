package work.igor.telephone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.KeyState
import work.igor.commun.ServiceKey

/** L'état de « Réglages d'Igor » : la valeur tapée quitte l'état dès l'envoi et ne se montre nulle part. */
class ReglagesStateTest {
    private val secret = "tk-SECRET-1234567890-abcdef"
    private val keys = listOf(
        ServiceKey("traffic_key", "TomTom", "Carte", false),
        ServiceKey("mapbox_public_token", "Mapbox (jeton public)", "Carte", true),
        ServiceKey("tavily_key", "Tavily", "Recherche", true),
    )
    private val start = ReglagesUi(lockSet = true, keys = keys)

    @Test fun `replace opens an empty field, typing fills it, cancel forgets it`() {
        val typing = start.replace("traffic_key").type(secret)
        assertEquals("traffic_key", typing.editing)
        assertEquals(secret, typing.typed)
        val cancelled = typing.cancel()
        assertNull(cancelled.editing)
        assertEquals("", cancelled.typed)
        // Sans champ ouvert, rien n'est tapé.
        assertEquals("", start.type(secret).typed)
        // Rouvrir : vide.
        assertEquals("", typing.replace("tavily_key").typed)
    }

    @Test fun `sending takes the value out of the state at once`() {
        val (next, s) = start.replace("traffic_key").type(secret).send()
        assertEquals("", next.typed)
        assertNull(next.editing)
        assertEquals("traffic_key", s!!.name)
        assertEquals(secret, s.value)
        assertFalse(next.toString().contains(secret))
    }

    @Test fun `a value the site would refuse stays to be corrected, nothing goes`() {
        val (next, s) = start.replace("mapbox_public_token").type("sk.pas-public").send()
        assertNull(s)
        assertEquals("mapbox_public_token", next.editing)
        assertTrue(next.said!!.contains("pk."))
        assertFalse(next.said!!.contains("sk.pas-public"))
        val (empty, none) = start.replace("tavily_key").send()
        assertNull(none)
        assertTrue(empty.said!!.startsWith("Saisissez"))
    }

    @Test fun `erasing asks first, then sends null`() {
        val asking = start.replace("tavily_key").type(secret).askClear("tavily_key")
        assertEquals("", asking.typed)
        assertEquals("tavily_key", asking.clearing)
        val (next, s) = asking.confirmClear()
        assertNull(next.clearing)
        assertEquals("tavily_key", s!!.name)
        assertNull(s.value)
        // Sans confirmation demandée, rien ne part.
        assertNull(start.confirmClear().second)
    }

    @Test fun `the answer updates the key, never with its value`() {
        val busy = start.sending()
        assertTrue(busy.busy)
        val done = busy.sent(KeyState("traffic_key", true), erased = false)
        assertFalse(done.busy)
        assertTrue(done.keys!!.first { it.name == "traffic_key" }.set)
        assertEquals("TomTom : clé remplacée.", done.said)
        val erased = done.sent(KeyState("tavily_key", false), erased = true)
        assertFalse(erased.keys!!.first { it.name == "tavily_key" }.set)
        assertEquals("Tavily : clé effacée.", erased.said)
        assertEquals("Cet appareil n'est pas administrateur.", busy.failed("Cet appareil n'est pas administrateur.").said)
        assertEquals("Rien n'a été envoyé.", busy.notSent().said)
        assertFalse(busy.notSent().busy)
    }

    @Test fun `no toString shows the value`() {
        val typing = start.replace("traffic_key").type(secret)
        assertFalse(typing.toString().contains(secret))
        assertTrue(typing.toString().contains("masqué"))
        assertFalse(KeySending("traffic_key", secret).toString().contains(secret))
    }
}
