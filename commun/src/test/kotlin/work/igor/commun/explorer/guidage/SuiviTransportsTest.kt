package work.igor.commun.explorer.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.ArretTrajet
import work.igor.commun.explorer.DetailTransports
import work.igor.commun.explorer.EtapeTransport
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

    @Test fun `without GPS in the metro - coming out much further, the right leg is found on two concordant fixes`() {
        val s = suivi()
        s.avance(p(TrajetExemple.VILLETTE), a("14:06"))
        // Un seul relevé loin devant ne suffit pas (il peut être faux) ; le deuxième, au même endroit, le confirme.
        assertEquals(1, s.avance(entre(TrajetExemple.CHATELET, TrajetExemple.GARE_LYON, 0.5), a("14:36")).first.etape)
        val vu = s.avance(entre(TrajetExemple.CHATELET, TrajetExemple.GARE_LYON, 0.52), a("14:36")).first
        assertEquals(5, vu.etape)
        assertEquals(1, vu.arretsRestants)
    }

    @Test fun `on the RER A - the transfers left go down, the arrival comes`() {
        val s = suivi()
        s.avance(p(TrajetExemple.MAGENTA), a("14:20"))
        s.avance(p(TrajetExemple.MAGENTA), a("14:20"))
        val e = s.avance(entre(TrajetExemple.MAGENTA, TrajetExemple.HAUSSMANN, 0.5), a("14:22")).first
        assertEquals(3, e.etape)
        assertEquals(1, e.correspondancesRestantes)
        s.avance(p(TrajetExemple.AUBER), a("14:31"))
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

    // --- sous terre, sans GPS : les horaires prennent le relais (relecture I1) ---

    /** Une seconde après l'autre de [de] à [a] (inclus) : ce qui est montré à la fin, et tout ce qui a été dit (et quand). */
    private fun SuiviTransports.attends(de: Long, jusqua: Long): Pair<EnRouteTransports?, List<Pair<Long, String>>> {
        var vu: EnRouteTransports? = null
        val dit = mutableListOf<Pair<Long, String>>()
        var t = de
        while (t <= jusqua) { tic(t)?.let { (v, an) -> vu = v; an.forEach { dit += t to it.texte } }; t += 1000 }
        return vu to dit
    }

    @Test fun `underground without GPS - the stops go by on the timetable, each sentence once`() {
        val s = suivi()
        s.avance(p(TrajetExemple.VILLETTE), a("14:06"))
        // Un relevé il y a peu : le GPS fait foi, la minuterie ne montre rien.
        assertNull(s.tic(a("14:06") + 10_000))
        val (v11, d11) = s.attends(a("14:06") + 1000, a("14:11"))
        assertEquals(1, v11!!.etape)
        assertEquals("Descendez à Gare de l'Est", v11.consigne)
        assertEquals(3, v11.arretsRestants)
        assertTrue(d11.toString(), d11.isEmpty())
        val (v16, d16) = s.attends(a("14:11") + 1000, a("14:16") + 30_000)
        assertEquals(1, v16!!.arretsRestants)
        assertEquals(listOf("Descendez à Gare de l'Est dans 2 arrêts.", "Descendez au prochain arrêt : Gare de l'Est."), d16.map { it.second })
        // « Dans 2 arrêts » juste après Stalingrad (14:12), avant Louis Blanc.
        assertTrue(d16.toString(), d16[0].first in a("14:12")..a("14:13"))
        // À l'heure de Gare de l'Est : la correspondance.
        val (v18, d18) = s.attends(a("14:16") + 31_000, a("14:18"))
        assertEquals(2, v18!!.etape)
        assertEquals(listOf("Correspondance : marchez 3 minutes vers le RER E, à Magenta."), d18.map { it.second })
        // Les horaires ne déclarent jamais l'arrivée.
        val (fin, _) = s.attends(a("14:18") + 1000, a("14:50"))
        assertFalse(fin!!.arrive)
    }

    @Test fun `underground without GPS - a good fix takes over again at once`() {
        val s = suivi()
        s.avance(p(TrajetExemple.VILLETTE), a("14:06"))
        s.attends(a("14:06") + 1000, a("14:13"))
        // De retour en surface plus tôt que l'horaire (en avance) : le GPS fait foi, tout de suite.
        val vu = s.avance(entre(TrajetExemple.LOUIS_BLANC, TrajetExemple.GARE_EST, 0.3), a("14:13") + 1000, 8.0).first
        assertEquals(1, vu.arretsRestants)
        assertNull(s.tic(a("14:13") + 2000))
    }

    @Test fun `no GPS at all from the start - the timetable after a while, never before the first departure`() {
        val s = suivi()
        assertNull(s.tic(a("14:02")))
        assertNull(s.tic(a("14:02") + 10_000))
        val vu = s.attends(a("14:02") + 11_000, a("14:07")).first!!
        assertEquals(1, vu.etape)
        assertEquals("Descendez à Gare de l'Est", vu.consigne)
    }

    // --- des relevés imprécis ou trompeurs (relecture I2) ---

    @Test fun `an imprecise fix never changes the leg`() {
        val s = suivi()
        s.avance(p(TrajetExemple.VILLETTE), a("14:06"))
        // Le réseau, sous terre : à 200 m près, posé sur le RER A.
        repeat(3) { assertEquals(1, s.avance(entre(TrajetExemple.CHATELET, TrajetExemple.GARE_LYON, 0.5), a("14:06") + 5000, 200.0).first.etape) }
        // Ni d'arrêts : le décompte reste celui du dernier bon relevé (puis, sans bon relevé, celui des horaires).
        assertEquals(5, s.avance(entre(TrajetExemple.STALINGRAD, TrajetExemple.GARE_EST, 0.9), a("14:06") + 6000, 200.0).first.arretsRestants)
    }

    @Test fun `a single wrong fix far ahead, then back on the line - the leg stays`() {
        val s = suivi()
        s.avance(p(TrajetExemple.VILLETTE), a("14:06"))
        s.avance(entre(TrajetExemple.CHATELET, TrajetExemple.GARE_LYON, 0.5), a("14:09"), 10.0)
        val vu = s.avance(entre(TrajetExemple.CRIMEE, TrajetExemple.RIQUET, 0.5), a("14:09"), 10.0).first
        assertEquals(1, vu.etape)
    }

    @Test fun `walking along a street the metro runs under - still walking until the station`() {
        // À pied vers l'est sur 600 m jusqu'à la station B, puis la ligne 1 repart vers l'ouest, sous la même rue (15 m au nord).
        val a0 = PointGeo(48.85, 2.30)
        val b = PointGeo(48.85, 2.30818)
        val sous = listOf(PointGeo(48.850135, 2.30818), PointGeo(48.850135, 2.29))
        val marche = EtapeTransport("pedestrian", "à pied", "", "", "", "", "", ArretTrajet("", a0, "14:00"), ArretTrajet("B", b, "14:08"),
            emptyList(), 0, 480.0, 600.0, listOf(a0, b))
        val ligne = EtapeTransport("subway", "métro", "1", "M1", "La Défense", "#FFCD00", "#000000", ArretTrajet("B", sous[0], "14:10"),
            ArretTrajet("C", sous[1], "14:14"), emptyList(), 0, 240.0, 1400.0, sous)
        val d = DetailTransports("14:00", "14:14", "", "", null, 0, 480.0, 600.0, 8, emptyList(), listOf(marche, ligne))
        val s = SuiviTransports(d, "Ici")
        val vu = s.avance(PointGeo(48.85, 2.3027), a("14:03"), 6.0).first
        assertEquals(0, vu.etape)
        assertEquals("Marchez jusqu'à B", vu.consigne)
        // À la station : on monte.
        assertEquals("Montez dans la ligne 1", s.avance(b, a("14:08"), 6.0).first.consigne)
    }

    // --- l'arrivée (relecture I3) ---

    @Test fun `a parallel street at the level of the destination is not the arrival`() {
        val s = suivi()
        repeat(2) { s.avance(entre(TrajetExemple.AUBER, TrajetExemple.CHATELET, 0.5), a("14:33")) }
        assertEquals(6, s.avance(p(TrajetExemple.GARE_LYON), a("14:38")).first.etape)
        // 150 m à côté du bout du dernier tracé, perpendiculairement : au niveau de la destination, pas dessus.
        val parallele = PointGeo(TrajetExemple.TRAVAIL.lat!! + 0.00112, TrajetExemple.TRAVAIL.lon!! + 0.00113)
        val (vu, dit) = s.avance(parallele, a("14:43"))
        assertFalse(vu.arrive)
        assertTrue(dit.isEmpty())
        assertTrue(s.avance(p(TrajetExemple.TRAVAIL), a("14:44")).first.arrive)
    }

    // --- les petites choses (relecture, mineurs) ---

    @Test fun `left much later than planned - the arrival comes from what is left, not the old timetable`() {
        val vu = suivi().avance(p(TrajetExemple.MAISON), a("15:10")).first
        assertEquals(d.etapes.sumOf { it.dureeS }, vu.restantS, 30.0)
        assertTrue(vu.arrivee, vu.arrivee != "14:44")
    }

    @Test fun `more stops than detailed - the count follows the trace`() {
        val plus = Lecture.itineraires(TrajetExemple.reponse(TrajetExemple.option().replace("\"stops\":1,", "\"stops\":9,"))).routes[0].transports!!
        assertEquals(10, plus.etapes[5].arrets)
        val s = SuiviTransports(plus, "Travail")
        repeat(2) { s.avance(entre(TrajetExemple.AUBER, TrajetExemple.CHATELET, 0.1), a("14:32")) }
        assertEquals(10, s.avance(entre(TrajetExemple.AUBER, TrajetExemple.CHATELET, 0.05), a("14:32")).first.arretsRestants)
        val vu = s.avance(entre(TrajetExemple.CHATELET, TrajetExemple.GARE_LYON, 0.95), a("14:37")).first
        assertTrue("${vu.arretsRestants}", vu.arretsRestants!! <= 2)
    }

    @Test fun `a stop without a name - no hole in the sentences`() {
        val sans = Lecture.itineraires(TrajetExemple.reponse(TrajetExemple.option().replace("\"name\":\"Gare de l'Est\"", "\"name\":\"\""))).routes[0].transports!!
        val s = SuiviTransports(sans, "Travail")
        s.avance(p(TrajetExemple.VILLETTE), a("14:06"))
        val (vu, dit) = s.avance(entre(TrajetExemple.STALINGRAD, TrajetExemple.LOUIS_BLANC, 0.4), a("14:13"))
        assertEquals("Descendez", vu.consigne)
        assertEquals(listOf("Descendez dans 2 arrêts."), dit.map { it.texte })
        assertEquals(listOf("Descendez au prochain arrêt."), s.avance(entre(TrajetExemple.LOUIS_BLANC, TrajetExemple.GARE_EST, 0.3), a("14:15")).second.map { it.texte })
    }
}
