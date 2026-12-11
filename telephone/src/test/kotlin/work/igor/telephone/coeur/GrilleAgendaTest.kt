package work.igor.telephone.coeur

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Ouvre
import work.igor.commun.coeur.Agenda
import work.igor.commun.coeur.CalendrierAgenda
import work.igor.commun.coeur.OccurrenceAgenda
import work.igor.commun.coeur.SorteCalendrier
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Les quatre vues de l'agenda (chantier « agenda et notes » § 2) : le calcul des grilles, pur. Données inventées. */
class GrilleAgendaTest {
    private val zone = ZoneId.of("Europe/Paris")
    private fun a(mois: Int, j: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, mois, j, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private fun o(id: String, cal: String, titre: String, de: Long, a: Long, journee: Boolean = false) = OccurrenceAgenda(id, id.substringBefore('_'), cal, titre, de, a, journee)

    @Test fun `a week starts on Monday, whatever the day chosen`() {
        for (j in 7..13) assertEquals(LocalDate.of(2026, 12, 7), GrilleAgenda.semaine(LocalDate.of(2026, 12, j)).first())
        val s = GrilleAgenda.semaine(LocalDate.of(2026, 12, 13))
        assertEquals(7, s.size)
        assertEquals(DayOfWeek.SUNDAY, s.last().dayOfWeek)
        // Une semaine à cheval sur deux mois et deux années.
        assertEquals(LocalDate.of(2026, 12, 28) to LocalDate.of(2027, 1, 3), GrilleAgenda.semaine(LocalDate.of(2027, 1, 1)).let { it.first() to it.last() })
    }

    @Test fun `a month is whole weeks, Monday to Sunday, straddling the months around it`() {
        // Décembre 2026 : le 1er est un mardi, le 31 un jeudi : du lundi 30 novembre au dimanche 3 janvier, cinq semaines.
        val m = GrilleAgenda.mois(LocalDate.of(2026, 12, 18))
        assertEquals(5, m.size)
        assertTrue(m.all { it.size == 7 && it.first().dayOfWeek == DayOfWeek.MONDAY })
        assertEquals(LocalDate.of(2026, 11, 30), m.first().first())
        assertEquals(LocalDate.of(2027, 1, 3), m.last().last())
        // Février 2027 commence un lundi et finit un dimanche : quatre semaines pile.
        val f = GrilleAgenda.mois(LocalDate.of(2027, 2, 10))
        assertEquals(4, f.size)
        assertEquals(LocalDate.of(2027, 2, 1), f.first().first())
        assertEquals(LocalDate.of(2027, 2, 28), f.last().last())
        // Mai 2027 : un samedi 1er, un lundi 31 : six semaines.
        assertEquals(6, GrilleAgenda.mois(LocalDate.of(2027, 5, 1)).size)
    }

    @Test fun `what each view asks the site for`() {
        val j = LocalDate.of(2026, 12, 10)
        assertEquals(LocalDate.of(2026, 12, 7) to LocalDate.of(2026, 12, 13), GrilleAgenda.periode(VueAgenda.JOUR, j))
        assertEquals(LocalDate.of(2026, 12, 7) to LocalDate.of(2026, 12, 13), GrilleAgenda.periode(VueAgenda.SEMAINE, j))
        assertEquals(LocalDate.of(2026, 11, 30) to LocalDate.of(2027, 1, 3), GrilleAgenda.periode(VueAgenda.MOIS, j))
        assertEquals(j to j.plusDays(27), GrilleAgenda.periode(VueAgenda.LISTE, j))
    }

    @Test fun `going back and forth moves by a day, a week, a month or four weeks`() {
        val j = LocalDate.of(2026, 1, 31)
        assertEquals(LocalDate.of(2026, 2, 1), GrilleAgenda.avance(VueAgenda.JOUR, j, 1))
        assertEquals(LocalDate.of(2026, 2, 7), GrilleAgenda.avance(VueAgenda.SEMAINE, j, 1))
        // Le 31 janvier plus un mois : le dernier jour de février.
        assertEquals(LocalDate.of(2026, 2, 28), GrilleAgenda.avance(VueAgenda.MOIS, j, 1))
        assertEquals(LocalDate.of(2025, 12, 31), GrilleAgenda.avance(VueAgenda.MOIS, j, -1))
        assertEquals(j.minusDays(28), GrilleAgenda.avance(VueAgenda.LISTE, j, -1))
    }

    @Test fun `the week view places timed events in their day, side by side when they overlap`() {
        val s = GrilleAgenda.semaine(LocalDate.of(2026, 12, 10))
        val l = listOf(
            o("r", "c", "Réunion", a(12, 10, 9), a(12, 10, 11)),
            o("d", "c", "Dentiste", a(12, 10, 10), a(12, 10, 10, 30)),
            o("p", "c", "Piscine", a(12, 10, 11), a(12, 10, 12)), // commence à la fin de la réunion : pas de chevauchement
            o("v", "c", "Vidange", a(12, 12, 8), a(12, 12, 8, 45)),
            o("n", "c", "Réveillon", a(12, 13, 22), a(12, 14, 2)), // passe minuit : coupé au dimanche
            o("s", "c", "Salon", a(12, 9, 0), a(12, 12, 0), journee = true),
        )
        val b = GrilleAgenda.blocs(l, s, zone).associateBy { it.o.id + "@" + it.jour }
        assertEquals(setOf("r@3", "d@3", "p@3", "v@5", "n@6"), b.keys)
        assertEquals(9 * 60, b["r@3"]!!.debutMin)
        assertEquals(11 * 60, b["r@3"]!!.finMin)
        assertEquals(0 to 2, b["r@3"]!!.colonne to b["r@3"]!!.colonnes)
        assertEquals(1 to 2, b["d@3"]!!.colonne to b["d@3"]!!.colonnes)
        assertEquals(0 to 1, b["p@3"]!!.colonne to b["p@3"]!!.colonnes)
        assertEquals(22 * 60 to 24 * 60, b["n@6"]!!.debutMin to b["n@6"]!!.finMin)
        // Les journées entières vont dans le bandeau du haut, du mercredi au vendredi.
        assertEquals(listOf("s" to 2..4), GrilleAgenda.journees(l, s, zone).map { it.first.id to it.second })
    }

    @Test fun `a very short event keeps a height that can be touched`() {
        val s = GrilleAgenda.semaine(LocalDate.of(2026, 12, 10))
        val b = GrilleAgenda.blocs(listOf(o("x", "c", "Appel", a(12, 10, 9), a(12, 10, 9, 5))), s, zone).single()
        assertTrue(b.finMin - b.debutMin >= GrilleAgenda.DUREE_MIN)
    }

    @Test fun `the hours shown run from 8 to 20, wider when an event asks for it`() {
        val s = GrilleAgenda.semaine(LocalDate.of(2026, 12, 10))
        assertEquals(8..20, GrilleAgenda.heures(emptyList()))
        val tot = GrilleAgenda.blocs(listOf(o("t", "c", "Train", a(12, 10, 6, 30), a(12, 10, 7, 30)), o("c", "c", "Concert", a(12, 11, 20), a(12, 11, 23, 15))), s, zone)
        assertEquals(6..24, GrilleAgenda.heures(tot))
    }

    @Test fun `the month view counts each day, a timed event in its day, a long one on each of its days`() {
        val l = listOf(
            o("d", "c", "Dentiste", a(12, 10, 15), a(12, 10, 16)),
            o("s", "c", "Salon", a(12, 9, 0), a(12, 12, 0), journee = true),
        )
        val e = AgendaEtat(occurrences = l, jour = LocalDate.of(2026, 12, 10))
        assertEquals(listOf(1, 2, 1, 0), (9..12).map { e.duJour(LocalDate.of(2026, 12, it), zone).size })
    }

    @Test fun `the calendars can be hidden, and come back`() {
        val cals = listOf(
            CalendrierAgenda("c-m", "Maison", 0xFFB48CE0, SorteCalendrier.LOCAL, true, true, true),
            CalendrierAgenda("c-t", "Travail", 0xFFE2A94A, SorteCalendrier.NEXTCLOUD, true, true, false),
        )
        val l = listOf(o("d", "c-m", "Dentiste", a(12, 10, 15), a(12, 10, 16)), o("r", "c-t", "Réunion", a(12, 10, 9), a(12, 10, 10)))
        val e = AgendaEtat(Agenda("Europe/Paris", cals, null), l, jour = LocalDate.of(2026, 12, 10))
        assertEquals(listOf("Réunion", "Dentiste"), e.duJour(e.jour, zone).map { it.titre })
        val m = e.bascule("c-t")
        assertEquals(setOf("c-t"), m.masques)
        assertEquals(listOf("Dentiste"), m.duJour(e.jour, zone).map { it.titre })
        assertFalse(m.montre("c-t"))
        assertEquals(emptySet<String>(), m.bascule("c-t").masques)
        // Un calendrier masqué qui n'existe plus n'empêche rien.
        assertEquals(listOf("Réunion", "Dentiste"), e.copy(masques = setOf("parti")).duJour(e.jour, zone).map { it.titre })
    }

    @Test fun `the last view and the hidden calendars are kept, read back strictly`() {
        assertEquals(VueAgenda.MOIS, ChoixAgenda.vue("MOIS"))
        assertEquals(VueAgenda.JOUR, ChoixAgenda.vue(null))
        assertEquals(VueAgenda.JOUR, ChoixAgenda.vue("ANNEE"))
        assertEquals("c-m,c-t", ChoixAgenda.masquesTexte(setOf("c-t", "c-m")))
        assertEquals(setOf("c-m", "c-t"), ChoixAgenda.masques("c-m,c-t,,../x"))
        assertEquals(emptySet<String>(), ChoixAgenda.masques(null))
    }

    @Test fun `an event to open from a notification or the widget`() {
        val u = "0a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d"
        val serie = o("${u}_${a(12, 14, 18)}", "c", "Piscine", a(12, 14, 18), a(12, 14, 19))
        val seul = o(u.replace('0', 'f'), "c", "Dentiste", a(12, 10, 15), a(12, 10, 16))
        val l = listOf(seul, serie)
        assertEquals(serie, CibleAgenda.cherche(l, Ouvre.Agenda(u, a(12, 14, 18))))
        // Sans début, une série : sa première occurrence montrée.
        assertEquals(serie, CibleAgenda.cherche(l, Ouvre.Agenda(u, null)))
        assertEquals(seul, CibleAgenda.cherche(l, Ouvre.Agenda(u.replace('0', 'f'), null)))
        assertNull(CibleAgenda.cherche(l, Ouvre.Agenda(u, a(12, 21, 18))))
        // Le jour à montrer : celui du début donné, dans le fuseau de la maison.
        assertEquals(LocalDate.of(2026, 12, 14), CibleAgenda.jour(Ouvre.Agenda(u, a(12, 14, 0, 30)), zone))
        assertNull(CibleAgenda.jour(Ouvre.Agenda(u, null), zone))
    }
}
