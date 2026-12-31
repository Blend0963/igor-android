package work.igor.commun.explorer.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Destination
import work.igor.commun.explorer.Etape
import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.TronconEtape
import work.igor.commun.explorer.Troncon

/**
 * Une étape au bout d'une route que l'on reprend dans l'autre sens pour finir (retour du 31 décembre 2026) : la même
 * route deux fois sur le tracé, la destination passée une première fois avant l'étape. L'étape disparaissait, le trajet
 * se terminait trop tôt et se recalculait sans fin.
 */
class RouteSuperposeeTest {
    /** L'aller vers le nord (31 points tous les 100 m), puis le retour jusqu'au point 10, 4 m à l'ouest (l'autre voie). */
    private val aller = (0..30).map { PointGeo(48.80 + it * 0.0009, 2.30) }
    private val retour = (29 downTo 10).map { PointGeo(48.80 + it * 0.0009, 2.299945) }
    private val trace = aller + retour

    private fun route(virages: List<Etape> = emptyList(), troncons: List<TronconEtape> = emptyList(), bouchons: List<Troncon> = emptyList()) =
        Itineraire(trace, 5000.0, 500.0, 0.0, null, "car", "tomtom", virages, bouchons, troncons = troncons)

    private fun lieu(i: Int, nom: String, vararg etapes: Destination) = Destination(aller[i], nom, etapes.toList(), emptyList())
    private val etape = lieu(30, "Le Moulin")
    private val dest = lieu(10, "La Halle", etape)

    /** Un relevé au point [i] de la route, tourné vers le nord (l'aller) ou vers le sud ; [ouest] : le décalage du GPS. */
    private fun releve(i: Double, t: Long, nord: Boolean = true, ouest: Double = 0.0, v: Double = 14.0) =
        Releve(PointGeo(48.80 + i * 0.0009, 2.30 - ouest), if (nord) 0.0 else 180.0, v, 6.0, t)

    @Test fun `la destination passee avant l'etape ne termine pas le trajet`() {
        val g = Guide(Parcours(route()), dest, 0)
        for (i in 0..28) {
            val t = g.avance(releve(i.toDouble(), 10_000L + i * 1000))
            assertFalse("au point $i", Evenement.ARRIVEE in t.evenements)
        }
        assertTrue(Evenement.ETAPE_ATTEINTE in g.avance(releve(30.0, 40_000)).evenements)
        for (i in 29 downTo 11) assertFalse(Evenement.ARRIVEE in g.avance(releve(i.toDouble(), 80_000L - i * 1000, nord = false)).evenements)
        assertTrue(Evenement.ARRIVEE in g.avance(releve(10.0, 90_000, nord = false)).evenements)
    }

    /** Le GPS penche vers l'autre voie : la position reste sur l'aller, elle n'avance pas de deux kilomètres d'un coup. */
    @Test fun `la position ne saute pas d'un passage a l'autre`() {
        val g = Guide(Parcours(route()), dest, 0)
        for (i in 0..25) {
            val t = g.avance(releve(i.toDouble(), 10_000L + i * 1000, ouest = 0.00006))
            assertEquals("au point $i", i * 100.0, t.place!!.a, 15.0)
        }
        // Le retour, dit par le cap après une coupure du GPS : la même route, dans l'autre sens.
        assertEquals(3500.0, g.avance(releve(25.0, 60_000, nord = false)).place!!.a, 20.0)
    }

    /** L'étape sur la route à deux sens : au premier passage, sauf si les tronçons du calculateur disent le second. */
    @Test fun `l'etape est placee dans l'ordre du trajet`() {
        val milieu = Destination(retour[29 - 20], "Le Moulin", emptyList(), emptyList())
        assertEquals(2000.0, Parcours(route()).etapesALong(listOf(milieu.position))[0], 20.0)
        val legs = route(troncons = listOf(TronconEtape(4000.0, 400.0), TronconEtape(1000.0, 100.0)))
        assertEquals(4000.0, Parcours(legs).etapesALong(listOf(milieu.position))[0], 20.0)
        val g = Guide(Parcours(route()), lieu(10, "La Halle", milieu), 0)
        assertEquals("Le Moulin", g.reperes(500.0, emptyList(), emptyList()).single { it.sorte == "etape" }.nom)
        // Deux étapes : la seconde n'est jamais avant la première.
        val deux = Parcours(route()).etapesALong(listOf(aller[30], aller[20]))
        assertEquals(3000.0, deux[0], 20.0); assertEquals(4000.0, deux[1], 20.0)
    }

    @Test fun `la manoeuvre du retour reste au retour`() {
        val v = Etape(4000.0, aller[20], "TURN_LEFT", "Tournez à gauche", "", emptyList(), "", "")
        assertEquals(4000.0, Parcours(route(virages = listOf(v))).virages.single().a, 20.0)
    }

    /** Un radar sur la route reprise : vu à l'aller, et de nouveau au retour. */
    @Test fun `le radar est devant a chaque passage`() {
        val p = Parcours(route())
        val r = Radar("r", aller[20], "Radar fixe", false)
        assertEquals(300.0, Radars.devant(p, 1700.0, listOf(r), 20.0)!!.distance, 20.0)
        assertEquals(300.0, Radars.devant(p, 3700.0, listOf(r), 20.0)!!.distance, 20.0)
        assertNull(Radars.devant(p, 4100.0, listOf(r), 20.0))
    }

    /** Calée sur « une autre route » alors qu'elle est sur l'itinéraire, la voiture demandait un recalcul tous les 3 relevés. */
    @Test fun `la voie voisine de l'autre sens ne fait pas quitter l'itineraire`() {
        val rue = RouteProche("rue", aller)
        val c = CalageRoute.cale(releve(15.0, 0, ouest = 0.00006), trace, 25.0, listOf(rue))
        assertEquals(CalageRoute.ITINERAIRE, c.route)
        assertEquals(0.0, c.cap!!, 1.0)
        // À contresens de l'aller, c'est le retour.
        assertEquals(180.0, CalageRoute.cale(releve(15.0, 0, nord = false), trace, 25.0, listOf(rue)).cap!!, 1.0)
    }

    /** L'étape atteinte ne se redit pas, et ne fait pas tomber la suivante, en attendant le nouvel itinéraire. */
    @Test fun `une etape atteinte ne l'est qu'une fois`() {
        val d = lieu(10, "La Halle", lieu(20, "Le Moulin"), etape)
        val g = Guide(Parcours(route()), d, 0)
        assertTrue(Evenement.ETAPE_ATTEINTE in g.avance(releve(19.7, 1000)).evenements)
        for (k in 0..5) assertFalse(Evenement.ETAPE_ATTEINTE in g.avance(releve(19.7 + k * 0.1, 2000L + k * 1000)).evenements)
        assertEquals("Le Moulin suivant", "Le Moulin", d.etapes[0].nom)
        assertTrue(Evenement.ETAPE_ATTEINTE in g.avance(releve(30.0, 20_000)).evenements)
    }

    /** L'étape au même endroit que la destination : les deux, l'une après l'autre. */
    @Test fun `etape et destination au meme endroit`() {
        val g = Guide(Parcours(route()), lieu(30, "La Halle", etape), 0)
        g.avance(releve(28.0, 1000))
        assertTrue(Evenement.ETAPE_ATTEINTE in g.avance(releve(29.7, 2000)).evenements)
        assertTrue(Evenement.ARRIVEE in g.avance(releve(29.9, 3000)).evenements)
    }

    /** Une étape en retrait de la route (un parking, un bâtiment à 150 m) : passer devant la valide. */
    @Test fun `une etape loin de la route est validee en passant`() {
        val g = Guide(Parcours(route()), lieu(10, "La Halle", Destination(PointGeo(aller[20].lat, 2.302), "Le Moulin", emptyList(), emptyList())), 0)
        for (i in 0..19) assertFalse(Evenement.ETAPE_ATTEINTE in g.avance(releve(i.toDouble(), 1000L * i)).evenements)
        assertTrue((20..21).any { Evenement.ETAPE_ATTEINTE in g.avance(releve(it.toDouble(), 1000L * it)).evenements })
    }

    /** Sur la carte, le tracé vers l'étape passe par-dessus la suite quand les deux se superposent. */
    @Test fun `le trace vers l'etape se separe de la suite superposee`() {
        val s = TraceSuperpose.coupe(route(bouchons = listOf(Troncon(5, 8, 2, 60, ""), Troncon(28, 34, 1, 60, ""), Troncon(40, 44, 1, 60, ""))), Geodesie.cumuls(aller).last())
        assertNotNull(s)
        assertEquals(3000.0, Geodesie.cumuls(s!!.versEtape.trace).last(), 20.0)
        assertEquals(2000.0, Geodesie.cumuls(s.suite.trace).last(), 20.0)
        assertEquals(listOf(5 to 8, 28 to 30), s.versEtape.bouchons.map { it.debut to it.fin })
        assertEquals(listOf(0 to 4, 10 to 14), s.suite.bouchons.map { it.debut to it.fin })
        // Une route parcourue une seule fois : rien ne se sépare.
        val droite = route().copy(trace = aller)
        assertNull(TraceSuperpose.coupe(droite, 2000.0))
    }
}
