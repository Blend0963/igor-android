package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** L'ordre `enceinte` (la musique partout) : `value: null`, rien à y lire. */
class OrdreEnceinteTest {
    private fun ordre(json: String) = Inbox.order(Json.parseToJsonElement(json).jsonObject)

    @Test fun `allumer l'enceinte`() {
        assertEquals(Event.Order("o-1", 5, DeviceOrder.Enceinte), ordre("""{"id":"o-1","kind":"enceinte","value":null,"at":5}"""))
        assertEquals(Event.Ignored("o-1"), ordre("""{"id":"o-1","kind":"enceinte","value":null}"""))
        assertEquals("Allumer l'enceinte", DeviceOrder.Enceinte.label)
    }
}
