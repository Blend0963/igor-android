package work.igor.commun.explorer.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Lecture
import work.igor.commun.explorer.PointGeo
import java.time.OffsetDateTime

/** En route en transports (croquis 122, écran 5) : l'étape en cours, les arrêts qui restent, ce qu'Igor dit et montre. */
class SuiviTransportsTest {
    private val d = Lecture.itineraires(TrajetExemple.reponse()).routes[0].transports!!

    /** 14 h 02 à Paris, le 12 décembre 2026. */
    private fun a(hhmm: String): Long = OffsetDateTime.parse("2026-12-12T$hhmm:00+01:00").toInstant().toEpochMilli()

    private fun p(x: TrajetExemple.A) = PointGeo(x.lat!!, x.lon!!)

    /** Entre deux arrêts, à [t] du premier vers le second. */
    private fun entre(x: TrajetExemple.A, y: TrajetExemple.A, t: Double) = PointGeo(x.lat!! + (y.lat!! - x.lat) * t, x.lon!! + (y.lon!! - x.lon) * t)

    private fun suivi() = SuiviTransports(d, "Travail")

    @Test fun `at home - walk to the station, said once`() {
        val s = suivi()
        val (vu, dit) = s.avance(p(TrajetExemple.MAISON), a("14:02"))
        assertEquals(0, vu.etape)
        assertEquals("Marchez jusqu'à Porte de la Villette", vu.consigne)
        assertTrue(vu.detail, vu.detail.startsWith("4 min · "))
        assertEquals("Ensuite : la ligne 7 direction Mairie d'Ivry", vu.ensuite)
        assertEquals(listOf("Marchez jusqu'à Porte de la Villette, 4 minutes."), dit.map { it.texte })
        assertTrue(s.avance(p(TrajetExemple.MAISON), a("14:02")).second.isEmpty())
        assertEquals(2, vu.correspondancesRestantes)
        assertEquals("14:44", vu.arrivee)
        assertEquals(42 * 60.0, vu.restantS, 1.0)
    }

    @Test fun `at the station - board line 7 towards Mairie d'Ivry, platform 1`() {
        val s = suivi()
        val (vu, dit) = s.avance(p(TrajetExemple.VILLETTE), a("14:06"))
        assertEquals(1, vu.etape)
        assertEquals("Montez dans la ligne 7", vu.consigne)
        assertEquals("direction Mairie d'Ivry · quai 1", vu.detail)
        assertEquals("7", vu.pastille!!.texte)
        assertEquals(5, vu.arretsRestants)
        assertEquals("Ensuite : 3 min à pied vers le RER E (Magenta)", vu.ensuite)
        assertEquals(listOf("Montez dans la ligne 7, direction Mairie d'Ivry."), dit.map { it.texte })
        assertEquals(2, vu.correspondancesRestantes)
    }

    @Test fun `on the metro - get off in N stops, then at the next stop`() {
        val s = suivi()
        s.avance(p(TrajetExemple.VILLETTE), a("14:06"))
        // Entre Riquet et Stalingrad : Crimée et Riquet passés, encore Stalingrad, Louis Blanc, Gare de l'Est.
        val (v3, d3) = s.avance(entre(TrajetExemple.RIQUET, TrajetExemple.STALINGRAD, 0.5), a("14:11"))
        assertEquals("Descendez à Gare de l'Est", v3.consigne)
        assertEquals(3, v3.arretsRestants)
        assertTrue(v3.detail, v3.detail.startsWith("dans 3 arrêts · "))
        assertTrue(d3.isEmpty())
        val (v2, d2) = s.avance(entre(TrajetExemple.STALINGRAD, TrajetExemple.LOUIS_BLANC, 0.4), a("14:13"))
        assertEquals(2, v2.arretsRestants)
        assertEquals(listOf("Descendez à Gare de l'Est dans 2 arrêts."), d2.map { it.texte })
        assertTrue(v2.progression in 0.5..0.95)
        val (v1, d1) = s.avance(entre(TrajetExemple.LOUIS_BLANC, TrajetExemple.GARE_EST, 0.3), a("14:15"))
        assertEquals(1, v1.arretsRestants)
        assertTrue(v1.detail, v1.detail.startsWith("au prochain arrêt"))
        assertEquals(listOf("Descendez au prochain arrêt : Gare de l'Est."), d1.map { it.texte })
    }

    @Test fun `at Gare de l'Est - the transfer on foot, and no going back`() {
        val s = suivi()
        s.avance(p(TrajetExemple.VILLETTE), a("14:06"))
        val (vu, dit) = s.avance(p(TrajetExemple.GARE_EST), a("14:17"))
        assertEquals(2, vu.etape)
        assertEquals("Correspondance : marchez 3 min vers le RER E", vu.consigne)
        assertEquals("jusqu'à Magenta", vu.detail)
        assertEquals(listOf("Correspondance : marchez 3 minutes vers le RER E, à Magenta."), dit.map { it.texte })
        assertEquals(2, vu.correspondancesRestantes)
        // Un relevé faux, en arrière sur le métro : l'étape reste celle de la correspondance.
        assertEquals(2, s.avance(p(TrajetExemple.STALINGRAD), a("14:18")).first.etape)
    }

    @Test fun `without GPS in the metro - coming out much further, the right leg is found`() {
        val s = suivi()
        s.avance(p(TrajetExemple.VILLETTE), a("14:06"))
        val vu = s.avance(entre(TrajetExemple.CHATELET, TrajetExemple.GARE_LYON, 0.5), a("14:36")).first
        assertEquals(5, vu.etape)
        assertEquals(1, vu.arretsRestants)
    }

    @Test fun `on the RER A - the transfers left go down, the arrival comes`() {
        val s = suivi()
        s.avance(p(TrajetExemple.MAGENTA), a("14:20"))
        val e = s.avance(entre(TrajetExemple.MAGENTA, TrajetExemple.HAUSSMANN, 0.5), a("14:22")).first
        assertEquals(3, e.etape)
        assertEquals(1, e.correspondancesRestantes)
        s.avance(p(TrajetExemple.AUBER), a("14:31"))
        val ra = s.avance(entre(TrajetExemple.AUBER, TrajetExemple.CHATELET, 0.5), a("14:33")).first
        assertEquals(5, ra.etape)
        assertEquals(0, ra.correspondancesRestantes)
        assertEquals("Descendez à Gare de Lyon", ra.consigne)
        val (fin, dit) = s.avance(p(TrajetExemple.TRAVAIL), a("14:44"))
        assertTrue(fin.arrive)
        assertEquals("Vous êtes arrivé", fin.consigne)
        assertEquals(listOf("Vous êtes arrivé, Travail."), dit.map { it.texte })
    }

    @Test fun `a stop without position - placed between its neighbours, the count stays right`() {
        val sans = Lecture.itineraires(TrajetExemple.reponse(TrajetExemple.option().replace("\"lat\":48.8813,\"lon\":2.3646", "\"lat\":null,\"lon\":null"))).routes[0].transports!!
        val s = SuiviTransports(sans, "Travail")
        s.avance(p(TrajetExemple.VILLETTE), a("14:06"))
        assertEquals(3, s.avance(entre(TrajetExemple.RIQUET, TrajetExemple.STALINGRAD, 0.5), a("14:11")).first.arretsRestants)
        assertEquals(1, s.avance(entre(TrajetExemple.LOUIS_BLANC, TrajetExemple.GARE_EST, 0.5), a("14:15")).first.arretsRestants)
    }

    @Test fun `without the arrival time - what is left is the sum of the legs`() {
        val sansHeure = Lecture.itineraires(TrajetExemple.reponse(TrajetExemple.option().replace("\"arr_time\":\"2026-12-12T14:44:00+01:00\"", "\"arr_time\":\"\""))).routes[0].transports!!
        val vu = SuiviTransports(sansHeure, "Travail").avance(p(TrajetExemple.MAISON), a("14:02")).first
        assertEquals(d.etapes.sumOf { it.dureeS }, vu.restantS, 30.0)
        assertFalse(vu.arrive)
    }
}
