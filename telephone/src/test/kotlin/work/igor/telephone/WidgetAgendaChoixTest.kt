package work.igor.telephone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.coeur.OccurrenceAgenda
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Le widget de l'agenda (chantier § 3) : ce qu'il montre selon sa taille, pur. Données inventées. */
class WidgetAgendaChoixTest {
    private val zone = ZoneId.of("Europe/Paris")
    private fun a(j: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, j, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private fun o(id: String, titre: String, de: Long, fin: Long, journee: Boolean = false) = OccurrenceAgenda(id, id, "c", titre, de, fin, journee)
    private val jeudi = LocalDate.of(2026, 12, 10)

    @Test fun `the content follows the size, as far as it is stretched`() {
        assertEquals(FormeWidget.PETIT, WidgetAgendaChoix.forme(110f, 110f))
        assertEquals(FormeWidget.PETIT, WidgetAgendaChoix.forme(320f, 90f))
        assertEquals(FormeWidget.PETIT, WidgetAgendaChoix.forme(120f, 400f))
        assertEquals(FormeWidget.MOYEN, WidgetAgendaChoix.forme(250f, 180f))
        assertEquals(FormeWidget.GRAND, WidgetAgendaChoix.forme(250f, 300f))
        assertEquals(FormeWidget.GRAND, WidgetAgendaChoix.forme(200f, 600f))
        assertEquals(FormeWidget.TRES_GRAND, WidgetAgendaChoix.forme(300f, 420f))
        assertEquals(FormeWidget.TRES_GRAND, WidgetAgendaChoix.forme(400f, 800f))
        // Plus on l'étire, plus il montre de lignes ; jamais moins d'une.
        assertEquals(1, WidgetAgendaChoix.lignes(40f))
        assertTrue(WidgetAgendaChoix.lignes(600f) > WidgetAgendaChoix.lignes(300f))
    }

    @Test fun `the next appointment, the one under way or the next to come, a whole day only if nothing else today`() {
        val l = listOf(
            o("j", "Salon", a(10, 0), a(11, 0), journee = true),
            o("p", "Passé", a(10, 8), a(10, 9)),
            o("e", "En cours", a(10, 9, 30), a(10, 10, 30)),
            o("d", "Dentiste", a(10, 15), a(10, 16)),
        )
        assertEquals("e", WidgetAgendaChoix.prochain(l, a(10, 10), zone)?.id)
        assertEquals("d", WidgetAgendaChoix.prochain(l, a(10, 10, 30), zone)?.id)
        assertEquals("j", WidgetAgendaChoix.prochain(l, a(10, 17), zone)?.id)
        assertNull(WidgetAgendaChoix.prochain(l, a(11, 1), zone))
    }

    @Test fun `the days to come, cut to the lines that fit, empty days left out`() {
        val l = listOf(
            o("a", "A", a(10, 9), a(10, 10)), o("b", "B", a(10, 11), a(10, 12)),
            o("c", "C", a(12, 9), a(12, 10)), o("d", "D", a(13, 9), a(13, 10)),
        )
        val j = WidgetAgendaChoix.aVenir(l, jeudi, zone, lignes = 20)
        assertEquals(listOf(jeudi, jeudi.plusDays(2), jeudi.plusDays(3)), j.map { it.first })
        // Chaque jour prend une ligne de titre : 5 lignes = jeudi (1 + 2) et samedi (1 + 1).
        val c = WidgetAgendaChoix.aVenir(l, jeudi, zone, lignes = 5)
        assertEquals(listOf(listOf("a", "b"), listOf("c")), c.map { d -> d.second.map { it.id } })
        // Ce qui est fini aujourd'hui n'est plus montré.
        assertEquals(listOf("b"), WidgetAgendaChoix.aVenir(l, jeudi, zone, lignes = 20, maintenant = a(10, 10, 30)).first().second.map { it.id })
    }

    @Test fun `the period the widget reads covers the month grid and two weeks ahead`() {
        assertEquals(LocalDate.of(2026, 11, 30) to LocalDate.of(2027, 1, 3), WidgetAgendaChoix.periode(jeudi))
        assertEquals(LocalDate.of(2026, 11, 30) to LocalDate.of(2027, 1, 13), WidgetAgendaChoix.periode(LocalDate.of(2026, 12, 30)))
    }

    @Test fun `a touched event opens the agenda on it, only with a readable id`() {
        val u = "0a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d"
        assertEquals("agenda/$u", WidgetAgendaChoix.ouvre(o(u, "X", 1, 2)))
        assertEquals("agenda/${u}_1765000000000", WidgetAgendaChoix.ouvre(o("${u}_1765000000000", "X", 1, 2)))
        assertNull(WidgetAgendaChoix.ouvre(o("e-1", "X", 1, 2)))
    }
}
