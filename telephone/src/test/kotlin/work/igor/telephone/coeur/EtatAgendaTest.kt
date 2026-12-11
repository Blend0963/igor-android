package work.igor.telephone.coeur

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.commun.coeur.Agenda
import work.igor.commun.coeur.CalendrierAgenda
import work.igor.commun.coeur.FrequenceAgenda
import work.igor.commun.coeur.OccurrenceAgenda
import work.igor.commun.coeur.Portee
import work.igor.commun.coeur.SorteCalendrier
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** L'agenda dans l'application (croquis 91) : l'état pur. Données inventées. */
class EtatAgendaTest {
    private val zone = ZoneId.of("Europe/Paris")
    private fun a(j: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, j, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private val jeudi = LocalDate.of(2026, 12, 10)
    private val cals = listOf(
        CalendrierAgenda("c-m", "Maison", 0xFFB48CE0, SorteCalendrier.LOCAL, true, true, true),
        CalendrierAgenda("c-a", "Anniversaires", 0xFFE2A94A, SorteCalendrier.NEXTCLOUD, false, true, false),
    )
    private val occ = listOf(
        OccurrenceAgenda("o1", "o1", "c-m", "Dentiste", a(10, 15), a(10, 16), false, lieu = "Cabinet"),
        OccurrenceAgenda("o2", "o2", "c-a", "Anniversaire de Léa", a(11, 0), a(12, 0), true, lectureSeule = true),
        OccurrenceAgenda("o3_1", "o3", "c-m", "Salon", a(9, 0), a(12, 0), true, recurrent = true),
        OccurrenceAgenda("o4", "o4", "c-m", "Réveillon", a(10, 22), a(11, 2), false),
    )
    private val e = AgendaEtat(Agenda("Europe/Paris", cals, null), occ, jour = jeudi)

    @Test fun `the week runs from Monday, the list four weeks from the chosen day`() {
        assertEquals(LocalDate.of(2026, 12, 7), e.semaine().first())
        assertEquals(LocalDate.of(2026, 12, 13), e.semaine().last())
        assertEquals(LocalDate.of(2026, 12, 7) to LocalDate.of(2026, 12, 13), e.periode())
        assertEquals(jeudi to jeudi.plusDays(27), e.copy(vue = VueAgenda.LISTE).periode())
    }

    @Test fun `a day shows whole days first, then by hour, including what spans midnight`() {
        assertEquals(listOf("Salon", "Dentiste", "Réveillon"), e.duJour(jeudi, zone).map { it.titre })
        assertEquals(listOf("Salon", "Anniversaire de Léa", "Réveillon"), e.duJour(jeudi.plusDays(1), zone).map { it.titre })
        assertEquals(emptyList<String>(), e.duJour(jeudi.plusDays(3), zone).map { it.titre })
    }

    @Test fun `the list groups by day, from the first day shown`() {
        val l = e.copy(vue = VueAgenda.LISTE).parJour(zone)
        assertEquals(listOf(jeudi, jeudi.plusDays(1)), l.map { it.first })
        assertEquals(listOf("Salon", "Dentiste", "Réveillon"), l[0].second.map { it.titre })
    }

    @Test fun `hours in words`() {
        assertEquals("15:00 – 16:00", HeuresAgenda.plage(occ[0], zone))
        assertEquals("journée", HeuresAgenda.plage(occ[1], zone))
        assertEquals("du 9 au 11 déc.", HeuresAgenda.plage(occ[2], zone))
        assertEquals("22:00 – 02:00", HeuresAgenda.plage(occ[3], zone))
    }

    @Test fun `a new event uses the default calendar and house-time strings`() {
        val f = FeuilleAgenda.Edition.nouveau(jeudi, "c-m").copy(titre = "Garage", debut = "8:00", fin = "08:45", repetition = FrequenceAgenda.MOIS, alerteMin = 30)
        assertNull(f.probleme())
        val n = f.nouvel()!!
        assertEquals("2026-12-10T08:00", n.debut)
        assertEquals("2026-12-10T08:45", n.fin)
        assertEquals("c-m", n.calendrier)
        assertEquals(FrequenceAgenda.MOIS, n.repetition)
        assertEquals(30, n.alerteMin)
        val j = f.copy(journee = true, jourFin = jeudi.plusDays(2)).nouvel()!!
        assertEquals("2026-12-10" to "2026-12-12", j.debut to j.fin)
    }

    @Test fun `a sheet says what is wrong before anything leaves`() {
        val f = FeuilleAgenda.Edition.nouveau(jeudi, "c-m")
        assertEquals("Écrivez un titre.", f.probleme())
        assertEquals("L'heure s'écrit 10:00.", f.copy(titre = "x", debut = "25:00").probleme())
        assertEquals("La fin doit venir après le début.", f.copy(titre = "x", debut = "10:00", fin = "09:00").probleme())
        assertNull(f.copy(titre = "x", debut = "22:00", fin = "01:00", jourFin = jeudi.plusDays(1)).probleme())
        assertEquals("La fin doit venir après le début.", f.copy(titre = "x", journee = true, jourFin = jeudi.minusDays(1)).probleme())
        assertNull(f.copy(titre = "x").nouvel()?.takeIf { false })
    }

    @Test fun `editing an occurrence starts from it, and keeps which dates`() {
        val f = FeuilleAgenda.Edition.de(occ[3], zone)
        assertEquals("Réveillon", f.titre)
        assertEquals(jeudi, f.jour)
        assertEquals("22:00" to "02:00", f.debut to f.fin)
        assertEquals(jeudi.plusDays(1), f.jourFin)
        val c = f.copy(titre = "Réveillon chez Léa").changement()!!
        assertEquals("Réveillon chez Léa", c.titre)
        assertEquals("2026-12-10T22:00" to "2026-12-11T02:00", c.debut to c.fin)
        assertEquals(true, c.sansAlerte)
        val s = FeuilleAgenda.Edition.de(occ[2], zone)
        assertEquals(true, s.journee)
        assertEquals(LocalDate.of(2026, 12, 11), s.jourFin)
        assertEquals(Portee.CELLE_CI, s.portee)
        assertNotNull(s.changement())
    }

    @Test fun `colours and calendars`() {
        assertEquals(0xFFE2A94A, e.couleur(occ[1]))
        assertEquals(0xFF9A948AL, e.couleur(occ[0].copy(calendrier = "inconnu")))
        assertEquals(listOf("c-m"), e.modifiables().map { it.id })
    }
}
