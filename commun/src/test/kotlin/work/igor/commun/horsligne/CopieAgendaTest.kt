package work.igor.commun.horsligne

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class CopieAgendaTest {
    private val j = LocalDate.of(2026, 12, 7)

    @Test fun `garde une lecture par periode et la rend`() {
        val c = CopieAgenda.vide().garde(j, j.plusDays(6), "{\"cal\":1}", "{\"occ\":1}", 100)
        val l = c.lecture(j, j.plusDays(6))!!
        assertEquals("{\"cal\":1}", l.calendriers)
        assertEquals("{\"occ\":1}", l.evenements)
        assertEquals(100L, l.lu)
        assertNull(c.lecture(j, j.plusDays(7)))
    }

    @Test fun `six periodes au plus, les plus anciennes lues partent`() {
        var c = CopieAgenda.vide()
        for (i in 0 until 8) c = c.garde(j.plusDays(i * 7L), j.plusDays(i * 7L + 6), "c", "e$i", i.toLong())
        assertNull(c.lecture(j, j.plusDays(6)))
        assertNull(c.lecture(j.plusDays(7), j.plusDays(13)))
        assertEquals("e7", c.lecture(j.plusDays(49), j.plusDays(55))!!.evenements)
        assertEquals(6, c.lectures.size)
    }

    @Test fun `aller et retour par le texte, copie abimee ignoree`() {
        val c = CopieAgenda.vide().garde(j, j, "{}", "{\"occurrences\":[]}", 5)
        assertEquals(c, CopieAgenda.lis(c.texte()))
        assertEquals(CopieAgenda.vide(), CopieAgenda.lis("pas du json"))
        assertEquals(CopieAgenda.vide(), CopieAgenda.lis(null))
    }
}
