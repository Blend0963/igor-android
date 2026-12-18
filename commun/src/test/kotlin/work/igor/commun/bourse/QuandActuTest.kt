package work.igor.commun.bourse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** La date d'une actualité, lisible (16 décembre : « 2026-12-16T09:30:03.000Z » était écrit tel quel). Pur. */
class QuandActuTest {
    private val paris = ZoneId.of("Europe/Paris")
    private val maintenant = ZonedDateTime.of(2026, 12, 16, 11, 0, 0, 0, paris).toInstant().toEpochMilli()

    @Test fun `aujourd hui avec l heure de la maison`() {
        assertEquals("aujourd'hui 10:30", QuandActu.texte("2026-12-16T09:30:03.000Z", maintenant, paris))
    }

    @Test fun `hier, puis le jour de la semaine et la date`() {
        assertEquals("hier 18:05", QuandActu.texte("2026-12-15T17:05:00Z", maintenant, paris))
        assertEquals("lun. 14 déc.", QuandActu.texte("2026-12-14T08:00:00Z", maintenant, paris))
        assertEquals("mer. 2 déc.", QuandActu.texte("2026-12-02T08:00:00+01:00", maintenant, paris))
    }

    @Test fun `une autre annee porte l annee`() {
        assertEquals("ven. 12 déc. 2025", QuandActu.texte("2025-12-12T08:00:00Z", maintenant, paris))
    }

    @Test fun `une date deja lisible ou illisible reste telle quelle, rien reste rien`() {
        assertEquals("il y a 2 h", QuandActu.texte("il y a 2 h", maintenant, paris))
        assertNull(QuandActu.texte(null, maintenant, paris))
        assertNull(QuandActu.texte("  ", maintenant, paris))
    }

    @Test fun `une date du format des flux RSS est lue aussi`() {
        assertEquals("aujourd'hui 10:30", QuandActu.texte("Wed, 16 Dec 2026 09:30:00 GMT", maintenant, paris))
    }
}
