package work.igor.telephone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.LockMode
import work.igor.commun.coeur.ClientAgenda
import work.igor.commun.coeur.OccurrenceAgenda
import org.junit.Assert.assertFalse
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
        assertEquals(FormeWidget.PETIT, WidgetAgendaChoix.forme(166f, 166f))
        assertEquals(FormeWidget.PETIT, WidgetAgendaChoix.forme(120f, 400f))
        // Croquis 186, planche B : 4 × 2, 4 × 3, 4 × 4, 4 × 5 et plus.
        assertEquals(FormeWidget.MOYEN, WidgetAgendaChoix.forme(346f, 176f))
        assertEquals(FormeWidget.SEMAINE, WidgetAgendaChoix.forme(346f, 276f))
        assertEquals(FormeWidget.GRAND, WidgetAgendaChoix.forme(346f, 428f))
        assertEquals(FormeWidget.GRAND, WidgetAgendaChoix.forme(250f, 600f))
        assertEquals(FormeWidget.TRES_GRAND, WidgetAgendaChoix.forme(346f, 540f))
        assertEquals(FormeWidget.TRES_GRAND, WidgetAgendaChoix.forme(400f, 800f))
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

    @Test fun `the cards that fit, the day first, then the next days under their title`() {
        val l = listOf(
            o("a", "A", a(10, 9), a(10, 10)), o("b", "B", a(10, 11), a(10, 12)),
            o("c", "C", a(12, 9), a(12, 10)), o("d", "D", a(13, 9), a(13, 10)),
        )
        fun c(place: Float, t: Long = a(10, 8), choisi: LocalDate? = null) = WidgetAgendaChoix.cartes(l, t, zone, place, choisi).map { k -> k.jour?.dayOfMonth to k.rdv.map { it.id } }
        assertEquals(listOf(null to listOf("a", "b"), 12 to listOf("c"), 13 to listOf("d")), c(400f))
        assertEquals(listOf(null to listOf("a")), c(60f))
        // Une seule ligne de libre : elle va dans la carte du jour, sans titre.
        assertEquals(listOf(null to listOf("a", "b", "c")), c(150f))
        // Ce qui est fini ne se montre plus ; une journée vide garde sa ligne pour le dire.
        assertEquals(listOf(null to listOf("b"), 12 to listOf("c")), c(140f, a(10, 10, 30)))
        assertEquals(null to emptyList<String>(), c(400f, a(10, 13)).first())
        // Un jour touché : lui seul.
        assertEquals(listOf(null to listOf("d")), c(400f, choisi = jeudi.plusDays(3)))
        // Rien ne dépasse jamais la place.
        for (p in 50..700 step 7) { val k = WidgetAgendaChoix.cartes(l, a(10, 8), zone, p.toFloat())
            assertTrue("$p", k.sumOf { it.rdv.size.coerceAtLeast(1) } * WidgetAgendaChoix.LIGNE_MIN + k.size * WidgetAgendaChoix.BORDS + k.count { it.jour != null } * WidgetAgendaChoix.TITRE <= p + 0.1f) }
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

    @Test fun `the agenda shows only on the phone, hidden when Igor's lock is on`() {
        // Même règle que les pages du tableau : l'agenda est réservé au téléphone.
        assertEquals(AccesWidgetAgenda.COMPLET, WidgetAgendaChoix.acces("telephone", LockMode.None))
        assertEquals(AccesWidgetAgenda.RIEN, WidgetAgendaChoix.acces("tablette", LockMode.None))
        assertEquals(AccesWidgetAgenda.RIEN, WidgetAgendaChoix.acces("autoradio", LockMode.Code))
        assertEquals(AccesWidgetAgenda.RIEN, WidgetAgendaChoix.acces(null, LockMode.None))
        assertEquals(AccesWidgetAgenda.MASQUE, WidgetAgendaChoix.acces("telephone", LockMode.Code))
        assertEquals(AccesWidgetAgenda.MASQUE, WidgetAgendaChoix.acces("telephone", LockMode.Biometric))
    }

    @Test fun `hidden, an appointment keeps its hours, never its title, place or notes`() {
        val u = "0a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d"
        val vrai = OccurrenceAgenda(u, u, "c", "Cardiologue Dr Martin", a(10, 9), a(10, 10), false, lieu = "12 rue des Lilas", notes = "résultats")
        val m = WidgetAgendaChoix.masque(listOf(vrai)).single()
        assertEquals(vrai.debut to vrai.fin, m.debut to m.fin)
        assertEquals(vrai.calendrier, m.calendrier)
        assertEquals("Rendez-vous", m.titre)
        assertNull(m.lieu); assertNull(m.notes)
        assertFalse(m.toString().contains("Martin") || m.toString().contains("Lilas"))
    }

    @Test fun `the widget's cache keeps only what it shows`() {
        val cal = """{"fuseau":"Europe/Paris","synchro":{"etat":"erreur","erreur":"identifiants refusés par https://nuage.exemple"},
            "calendriers":[{"id":"perso","nom":"Perso","couleur":"#C0392B","sorte":"nextcloud","ecriture":true,"montre":true,"defaut":true,"url":"https://nuage.exemple/x"}]}"""
        val ev = """{"occurrences":[{"id":"o-1","evenement":"e-1","calendrier":"perso","titre":"Dentiste","debut":1,"fin":2,"journee":false,
            "lieu":"12 rue des Lilas","notes":"code 4521","alerteMin":30,"recurrent":true}]}"""
        val c = WidgetAgendaChoix.cacheCalendriers(cal)
        val e = WidgetAgendaChoix.cacheOccurrences(ev)
        listOf("nuage", "identifiants", "url", "synchro", "Lilas", "4521", "lieu", "notes", "alerte").forEach {
            assertFalse(it, c.contains(it) || e.contains(it))
        }
        // Relu comme avant, ce qui est affiché est intact.
        val ag = ClientAgenda.lisAgenda(c)
        assertEquals("Europe/Paris", ag.fuseau)
        assertEquals(listOf("perso"), ag.calendriers.map { it.id })
        assertEquals(0xFFC0392BL, ag.calendriers.single().couleur)
        assertEquals(listOf(OccurrenceAgenda("o-1", "o-1", "perso", "Dentiste", 1, 2, false)), ClientAgenda.lisOccurrences(e))
        // Une réponse illisible ne laisse rien.
        assertEquals("""{"occurrences":[]}""", WidgetAgendaChoix.cacheOccurrences("pas du json"))
    }

    @Test fun `the week starts on monday and marks the busy days`() {
        val l = listOf(o("a", "Dentiste", a(10, 17), a(10, 18)), o("b", "Dîner", a(13, 20), a(13, 22)))
        val s = WidgetAgendaChoix.semaine(l, jeudi, zone)
        assertEquals(LocalDate.of(2026, 12, 7), s.first().first)
        assertEquals(7, s.size)
        assertEquals(listOf(false, false, false, true, false, false, true), s.map { it.second })
    }

    @Test fun `un jour touche reste choisi 5 min, puis le widget revient a aujourd hui`() {
        val a = 1_000_000L
        assertTrue(WidgetAgendaChoix.choixValide(a, a))
        assertTrue(WidgetAgendaChoix.choixValide(a, a + 5 * 60_000L - 1))
        assertFalse(WidgetAgendaChoix.choixValide(a, a + 5 * 60_000L))
        // Pas d'heure de choix (un choix d'avant cette version) : aujourd'hui. Une horloge reculée : aujourd'hui aussi.
        assertFalse(WidgetAgendaChoix.choixValide(null, a))
        assertFalse(WidgetAgendaChoix.choixValide(a, a - 60_000L))
    }
}
