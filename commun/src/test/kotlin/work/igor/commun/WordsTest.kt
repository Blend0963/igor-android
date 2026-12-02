package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Test

class WordsTest {
    @Test fun `numbers without a useless decimal, with a French comma`() {
        assertEquals("45 %", Words.value("45.0", "%"))
        assertEquals("21,8 °C", Words.value("21.8", "°C"))
        assertEquals("72 %", Words.value("72.04", "%"))
        assertEquals("1 250 W", Words.value("1250", "W"))
        assertEquals("0 km", Words.value("0", "km"))
    }

    @Test fun `a date says its day`() {
        assertEquals("dimanche 6 déc.", Words.value("2026-12-06", null))
        assertEquals("dimanche 6 déc. · 18:30", Words.value("2026-12-06T18:30:00+01:00", null, java.time.ZoneId.of("Europe/Paris")))
    }

    @Test fun `anything else stays as it is`() {
        assertEquals("D", Words.value("D", null))
        assertEquals("en route", Words.value("en route", null))
    }
}
