package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test
import work.igor.commun.montre.ModeRentrer

/** L'ordre `rentrer` (conception « Finir la montre », § 3) : valeur `pied` ou `velo`, rien d'autre. */
class OrdreRentrerTest {
    private val id = "ordre-2"
    private fun ordre(json: String) = Inbox.order(Json.parseToJsonElement(json).jsonObject)

    @Test fun `rentrer, on foot or by bike`() {
        assertEquals(Event.Order(id, 5, DeviceOrder.Rentrer(ModeRentrer.PIED)), ordre("""{"id":"$id","kind":"rentrer","at":5,"value":"pied"}"""))
        assertEquals(Event.Order(id, 5, DeviceOrder.Rentrer(ModeRentrer.VELO)), ordre("""{"id":"$id","kind":"rentrer","at":5,"value":"velo"}"""))
        // La forme exacte du site : {"id","kind","value","at"}, rien d'autre.
        assertEquals(Event.Order(id, 5, DeviceOrder.Rentrer(ModeRentrer.VELO)), ordre("""{"id":"$id","kind":"rentrer","value":"velo","at":5}"""))
    }

    @Test fun `anything else is only acknowledged`() {
        for (v in listOf("\"voiture\"", "\"Pied\"", "\"vélo\"", "\"\"", "null", "1", "true")) {
            assertEquals(v, Event.Ignored(id), ordre("""{"id":"$id","kind":"rentrer","at":5,"value":$v}"""))
        }
        assertEquals(Event.Ignored(id), ordre("""{"id":"$id","kind":"rentrer","at":5}"""))
        assertEquals(Event.Ignored(id), ordre("""{"id":"$id","kind":"Rentrer","at":5,"value":"pied"}"""))
        assertEquals(Event.Ignored(id), ordre("""{"id":"$id","kind":"rentrer","value":"pied"}"""))
    }

    @Test fun `rentrer is said in words`() {
        assertEquals("Rentrer à la maison (à pied)", DeviceOrder.Rentrer(ModeRentrer.PIED).label)
        assertEquals("Rentrer à la maison (à vélo)", DeviceOrder.Rentrer(ModeRentrer.VELO).label)
    }
}
