package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** La notification d'appareil gagne `ouvre` (facultatif) : lu strictement, ignoré s'il n'a pas une forme permise. */
class MessageOuvreTest {
    private val id = "3f2b8c1e-5a7d-4e2f-9b1c-0d4e6f8a2b3c"
    private val u = "0a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d"

    private fun lis(ouvre: String?): DeviceMessage {
        val p = SseParser()
        p.feed("event: message")
        val champ = ouvre?.let { ",\"ouvre\":$it" } ?: ""
        p.feed("""data: {"id":"$id","kind":"notification","title":"Rappel","text":"Courses : 7 articles","at":5$champ}""")
        return (p.feed("") as Event.Message).message
    }

    @Test fun `a note or an event to open`() {
        assertEquals(Ouvre.Note(u), lis("\"note/$u\"").ouvre)
        assertEquals(Ouvre.Agenda(u, 1_765_000_000_000L), lis("\"agenda/${u}_1765000000000\"").ouvre)
        assertEquals(Ouvre.Agenda(u, null), lis("\"agenda/$u\"").ouvre)
    }

    @Test fun `without it, or unreadable, the message is shown all the same and opens nothing`() {
        assertNull(lis(null).ouvre)
        for (v in listOf("\"fil/$u\"", "\"note/../x\"", "12", "null", "true", "{\"a\":1}", "[\"note/$u\"]", "\"tableau/maison\"")) {
            val m = lis(v)
            assertNull(v, m.ouvre)
            assertEquals("Courses : 7 articles", m.text)
        }
    }
}
