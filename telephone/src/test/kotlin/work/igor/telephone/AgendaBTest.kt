package work.igor.telephone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.coeur.OccurrenceAgenda
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Le widget Agenda dans l'habit de B (croquis 100) : l'œil, la ligne de titre, les cases, les ajouts récents. Purs. */
class AgendaBTest {
    private val zone = ZoneId.of("Europe/Paris")
    private fun a(j: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, j, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private fun o(id: String, cal: String, de: Long, fin: Long, journee: Boolean = false) = OccurrenceAgenda(id, id, cal, id, de, fin, journee)
    private val couleurs = mapOf("perso" to 0xFFE2A94AL, "famille" to 0xFF5CC28FL, "travail" to 0xFFA98BF0L)
    private val couleur: (OccurrenceAgenda) -> Long = { couleurs.getValue(it.calendrier) }

    private val jeudi = LocalDate.of(2026, 12, 10)
    private val matin = listOf(
        o("banque", "perso", a(10, 10, 30), a(10, 11, 15)),
        o("dejeuner", "famille", a(10, 12, 30), a(10, 13, 45)),
        o("guitare", "perso", a(10, 18), a(10, 19)),
        o("equipe", "travail", a(11, 9), a(11, 10)),
        o("train", "travail", a(11, 14), a(11, 15)),
    )

    @Test fun `l oeil est rouge au calme, couleur du calendrier pendant un rendez-vous, cyan un jour libre`() {
        assertEquals(AgendaB.ROUGE, AgendaB.oeil(matin, a(10, 7, 42), zone, couleur))
        assertEquals(0xFF5CC28FL, AgendaB.oeil(matin, a(10, 13), zone, couleur))
        assertEquals(AgendaB.CYAN, AgendaB.oeil(matin, a(12, 10, 5), zone, couleur))
        // Fini pour aujourd'hui : plus rien devant, cyan aussi.
        assertEquals(AgendaB.CYAN, AgendaB.oeil(matin, a(10, 20), zone, couleur))
    }

    @Test fun `la ligne de titre dit le jour et ce qui compte`() {
        assertEquals(LigneTitre("Jeudi 10 décembre · ", "3 rendez-vous", ""), AgendaB.titre(matin, a(10, 7, 42), zone))
        assertEquals(LigneTitre("Jeudi 10 décembre · ", "1 rendez-vous", ""), AgendaB.titre(matin, a(10, 16), zone))
        assertEquals(LigneTitre("Jeudi 10 · ", "en cours", " jusqu'à 13:45"), AgendaB.titre(matin, a(10, 13), zone))
        assertEquals(LigneTitre("Samedi 12 décembre · ", "Journée libre", ""), AgendaB.titre(matin, a(12, 10, 5), zone))
        assertEquals(LigneTitre("Jeudi 10 décembre · ", "Fini pour aujourd'hui", ""), AgendaB.titre(matin, a(10, 20), zone))
    }

    @Test fun `ce que dit chaque case - dans, encore, a, ajoute a l instant, journee`() {
        val maintenant = a(10, 7, 42)
        assertEquals("dans 2 h 48", AgendaB.relatif(matin[0], maintenant, nouveau = false, zone = zone))
        assertEquals("dans 4 h 48", AgendaB.relatif(matin[1], maintenant, false, zone))
        assertEquals("à 18:00", AgendaB.relatif(matin[2], maintenant, false, zone))
        assertEquals("demain", AgendaB.relatif(matin[3], maintenant, false, zone))
        assertEquals("encore 40 min", AgendaB.relatif(o("r", "travail", a(10, 14), a(10, 15)), a(10, 14, 20), false, zone))
        assertEquals("encore 1 h 05", AgendaB.relatif(o("r", "travail", a(10, 14), a(10, 15, 25)), a(10, 14, 20), false, zone))
        assertEquals("dans 25 min", AgendaB.relatif(o("r", "travail", a(10, 14, 45), a(10, 15)), a(10, 14, 20), false, zone))
        assertEquals("ajouté à l'instant", AgendaB.relatif(o("g", "perso", a(10, 16, 30), a(10, 17)), a(10, 14, 20), true, zone))
        assertEquals("journée", AgendaB.relatif(o("j", "perso", a(10, 0), a(11, 0), journee = true), maintenant, false, zone))
        assertEquals("lundi 14", AgendaB.relatif(o("l", "perso", a(14, 9), a(14, 10)), maintenant, false, zone))
    }

    @Test fun `l avancement du rendez-vous en cours seulement`() {
        val r = o("r", "travail", a(10, 14), a(10, 15))
        assertEquals(0.333f, AgendaB.avancement(r, a(10, 14, 20))!!, 0.01f)
        assertNull(AgendaB.avancement(r, a(10, 13)))
        assertNull(AgendaB.avancement(r, a(10, 15)))
        assertNull(AgendaB.avancement(o("j", "perso", a(10, 0), a(11, 0), journee = true), a(10, 12)))
    }

    @Test fun `les ajouts recents sont reperes d une lecture a l autre, et oublies apres 10 min`() {
        // Première lecture : rien n'est « ajouté » (on ne sait pas ce qui était là avant).
        assertTrue(AgendaB.nouveaux(emptyMap(), null, setOf("a", "b"), 1_000).isEmpty())
        val n = AgendaB.nouveaux(emptyMap(), setOf("a", "b"), setOf("a", "b", "c"), 1_000)
        assertEquals(mapOf("c" to 1_000L), n)
        // Gardé tant qu'il a moins de 10 min et qu'il est toujours là.
        assertEquals(mapOf("c" to 1_000L), AgendaB.nouveaux(n, setOf("a", "b", "c"), setOf("a", "b", "c"), 1_000 + 9 * 60_000))
        assertTrue(AgendaB.nouveaux(n, setOf("a", "b", "c"), setOf("a", "b", "c"), 1_000 + 10 * 60_000).isEmpty())
        assertTrue(AgendaB.nouveaux(n, setOf("a", "b", "c"), setOf("a", "b"), 2_000).isEmpty())
        assertTrue(AgendaB.recent(n, "c", 1_000 + 60_000))
        assertTrue(!AgendaB.recent(n, "a", 1_000))
    }

    @Test fun `les points du mois - une couleur par calendrier occupe, trois au plus`() {
        val l = matin + o("x", "famille", a(10, 20), a(10, 21)) + o("y", "travail", a(10, 21), a(10, 22))
        assertEquals(listOf(0xFFE2A94AL, 0xFF5CC28FL, 0xFFA98BF0L), AgendaB.couleursDuJour(l, jeudi, zone, couleur))
        assertEquals(listOf(0xFFA98BF0L), AgendaB.couleursDuJour(matin, jeudi.plusDays(1), zone, couleur))
        assertTrue(AgendaB.couleursDuJour(matin, jeudi.plusDays(2), zone, couleur).isEmpty())
    }

    @Test fun `le pied dit le premier rendez-vous de demain et combien d autres`() {
        val (p, autres) = AgendaB.demain(matin, jeudi, zone)
        assertEquals("equipe", p!!.id)
        assertEquals(1, autres)
        assertNull(AgendaB.demain(matin, jeudi.plusDays(1), zone).first)
    }

    @Test fun `avec le verrou d Igor, le nom du calendrier ne s affiche pas`() {
        val agenda = work.igor.commun.coeur.Agenda("Europe/Paris", listOf(
            work.igor.commun.coeur.CalendrierAgenda("perso", "Perso", 0xFFE2A94AL, work.igor.commun.coeur.SorteCalendrier.LOCAL, true, true, true)), null)
        val occ = o("banque", "perso", a(10, 10, 30), a(10, 11, 15))
        assertEquals("Perso", EtatWidgetAgenda.Pret(agenda, listOf(occ), emptySet(), false).nomCalendrier(occ))
        assertEquals("", EtatWidgetAgenda.Pret(agenda, listOf(occ), emptySet(), true).nomCalendrier(occ))
    }
}
