package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo

/** Le retour à la maison sur le mur : le tracé seul, sur la tablette seulement. */
class RetourMurTest {
    private fun o(s: String) = Json.parseToJsonElement(s) as JsonObject

    @Test fun `le message retour devient un message avec son trace`() {
        val e = Inbox.message(o("""{"id":"r1","kind":"retour","at":5,"points":[[45.0,6.0],[45.001,6.002],[45.002,6.001]]}""")) as Event.Message
        assertEquals("r1", e.message.id)
        assertEquals(listOf(PointGeo(45.0, 6.0), PointGeo(45.001, 6.002), PointGeo(45.002, 6.001)), e.message.trace)
        assertEquals(5L, e.message.at)
    }

    @Test fun `un retour illisible est seulement acquitte`() {
        assertEquals(Event.Ignored("r2"), Inbox.message(o("""{"id":"r2","kind":"retour","points":[[45.0,6.0]]}""")))
        assertEquals(Event.Ignored("r3"), Inbox.message(o("""{"id":"r3","kind":"retour"}""")))
        assertEquals(Event.Ignored("r4"), Inbox.message(o("""{"id":"r4","kind":"retour","points":"non"}""")))
        val trop = (0..600).joinToString(",") { "[45.0,6.0]" }
        assertEquals(Event.Ignored("r5"), Inbox.message(o("""{"id":"r5","kind":"retour","points":[$trop]}""")))
    }

    @Test fun `les points faux sont sautes`() {
        val e = Inbox.message(o("""{"id":"r6","kind":"retour","points":[[45.0,6.0],[95.0,6.0],["a",1],[45.1],[45.1,6.1]]}""")) as Event.Message
        assertEquals(listOf(PointGeo(45.0, 6.0), PointGeo(45.1, 6.1)), e.message.trace)
    }

    @Test fun `une notification ordinaire n'a pas de trace`() {
        val e = Inbox.message(o("""{"id":"n1","kind":"notification","title":"Igor","text":"Bonjour"}""")) as Event.Message
        assertNull(e.message.trace)
    }

    @Test fun `la tablette seulement`() {
        assertTrue(DeviceRules.retourMur(DeviceRules.TABLET))
        assertFalse(DeviceRules.retourMur(DeviceRules.PHONE))
        assertFalse(DeviceRules.retourMur(DeviceRules.CAR))
        assertFalse(DeviceRules.retourMur(null))
    }

    @Test fun `frais quinze minutes, ou sans heure`() {
        assertTrue(RetourMur.frais(0, 1_000_000))
        assertTrue(RetourMur.frais(1_000_000, 1_000_000 + 14 * 60_000))
        assertFalse(RetourMur.frais(1_000_000, 1_000_000 + 16 * 60_000))
    }

    @Test fun `le trace tient dans le cadre, centre, sans deformer`() {
        // 1 km vers l'est et 0,5 km vers le nord (à l'équateur, pour des calculs ronds) dans 200 x 200, marge 10.
        val p = RetourMur.projette(listOf(PointGeo(0.0, 0.0), PointGeo(0.0, 0.009), PointGeo(0.0045, 0.009)), 200f, 200f, 10f)
        assertEquals(10f, p[0].first, 0.5f); assertEquals(145f, p[0].second, 0.5f)
        assertEquals(190f, p[1].first, 0.5f); assertEquals(145f, p[1].second, 0.5f)
        assertEquals(190f, p[2].first, 0.5f); assertEquals(55f, p[2].second, 0.5f)
    }

    @Test fun `un trace d'un seul lieu se met au milieu`() {
        val p = RetourMur.projette(listOf(PointGeo(45.0, 6.0), PointGeo(45.0, 6.0)), 100f, 50f, 5f)
        assertEquals(50f, p[0].first, 0.01f); assertEquals(25f, p[0].second, 0.01f)
    }
}
