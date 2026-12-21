package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les stations sur la carte : une épingle des transports, pas de bulle ; les seuils de zoom ; les incidents en vue large. */
class StationsCarteTest {
    private val ici = PointGeo(48.89, 2.24)
    private fun station(mode: String, vararg refs: String, lon: Double = ici.lon) =
        Station(PointGeo(ici.lat, lon), mode, "#E2231A", refs.firstOrNull().orEmpty(), refs.joinToString(" · "), refs.map { LigneDeStation(mode, it, "#E2231A") })
    private fun calque(s: String) = Json.parseToJsonElement(s).jsonObject

    @Test fun `the pictogram follows the mode - metro, train for RER and rail, tram, bus`() {
        assertEquals("subway-variant", Gares.picto("subway")); assertEquals("tram", Gares.picto("tram")); assertEquals("bus", Gares.picto("bus"))
        for (m in listOf("rer", "train", "transilien", "rail", "", "funicular")) assertEquals("train", Gares.picto(m))
        // Chacun a son épingle dessinée d'avance.
        for (m in listOf("subway", "rer", "tram", "bus")) assertTrue(Epingles.image(Famille.TRANSPORT, Gares.picto(m)) in Epingles.images())
    }

    @Test fun `21 decembre - trains from 12 like the other places, metro from 12,5, tram from 13,5, bus from 15`() {
        assertEquals(12.0, Gares.zoomMin("rer"), 0.0); assertEquals(12.0, Gares.zoomMin("train"), 0.0); assertEquals(12.0, Gares.zoomMin("transilien"), 0.0)
        assertEquals(12.5, Gares.zoomMin("subway"), 0.0); assertEquals(13.5, Gares.zoomMin("tram"), 0.0); assertEquals(15.0, Gares.zoomMin("bus"), 0.0)
        val toutes = listOf(station("subway", "1"), station("rer", "A"), station("tram", "T2"), station("bus", "141"))
        assertTrue(Gares.aMontrer(toutes, 11.9, null).isEmpty())
        assertEquals(listOf("rer"), Gares.aMontrer(toutes, 12.0, null).map { it.mode })
        assertEquals(listOf("subway", "rer"), Gares.aMontrer(toutes, 12.5, null).map { it.mode })
        assertEquals(listOf("subway", "rer", "tram"), Gares.aMontrer(toutes, 13.5, null).map { it.mode })
        assertEquals(4, Gares.aMontrer(toutes, 15.0, null).size)
        // Les carreaux des stations sont demandés dès 12 ; le calque des lignes garde son seuil.
        assertTrue(Gares.voulu(calque = false, stations = true, zoom = 12.0)); assertFalse(Gares.voulu(calque = false, stations = true, zoom = 11.9))
    }

    @Test fun `21 decembre - no transport point shows before the other places, whatever its mode`() {
        // Demande de l'utilisateur : les points des transports, tous sans exception (TER compris), disparaissent avec le reste.
        for (m in listOf("train", "ter", "rer", "transilien", "rail", "subway", "tram", "bus", "ferry", "funicular", "monorail", "light_rail", ""))
            assertTrue("$m : ${Gares.zoomMin(m)}", Gares.zoomMin(m) >= CoucheLieux.ZOOM_MIN)
        assertTrue(Epingles.ZOOM_ARRETS >= CoucheLieux.ZOOM_MIN)
        assertTrue(PlaquesArrets.ZOOM_LIGNES >= CoucheLieux.ZOOM_MIN)
    }

    @Test fun `croquis 108 - each mode its own pin shape and colour`() {
        val formes = listOf("train", "subway-variant", "tram", "bus").map { Epingles.contourArret(it) }
        assertTrue(formes.all { it != null }); assertEquals(4, formes.toSet().size)
        assertNull(Epingles.contourArret("ferry-boat")); assertNull(Epingles.contourArret(null))
        // Chacune a sa pointe sur l'arrêt (24, 55), comme les autres épingles.
        for (f in formes) assertTrue(f!!.any { it == Trait.Ligne(24.0, 55.0) || it == Trait.Va(24.0, 55.0) || (it is Trait.Courbe3 && it.x == 24.0 && it.y == 55.0) })
        assertEquals(28.0, Epingles.centreArret("bus"), 0.0); assertEquals(24.0, Epingles.centreArret("subway-variant"), 0.0)
        val teintes = listOf("subway", "tram", "bus", "rer").map(Gares::couleurEpingle)
        assertEquals(4, teintes.toSet().size)
        assertEquals(Gares.couleurEpingle("rer"), Gares.couleurEpingle("train"))
    }

    @Test fun `a list read close up does not stay when zooming out - only the view, never more than the cap`() {
        // Lue de près (les bus compris), puis la vue s'éloigne : les bus s'en vont.
        val lues = (0 until 500).map { station("bus", "$it", lon = 2.24 + it * 0.00005) } + station("subway", "1")
        assertEquals(listOf("subway"), Gares.aMontrer(lues, 13.0, null).map { it.mode })
        // Dans la vue (élargie d'une fois sa taille), les plus proches du centre, jamais plus que le plafond.
        val vue = Vue(2.24, 48.88, 2.25, 48.90)
        val vues = Gares.aMontrer(lues, 16.0, vue)
        assertEquals(Gares.MAX_STATIONS, vues.size)
        assertTrue(vues.all { it.position.lon in 2.23..2.26 })
        // Le centre de la vue est à 2,245 (la station 100) : les plus proches sont gardées, celle du bord de la vue élargie non.
        assertTrue(vues.any { it.badge == "50" }); assertTrue(vues.any { it.badge == "100" }); assertFalse(vues.any { it.badge == "399" })
        // Hors de la vue élargie : rien.
        assertTrue(Gares.aMontrer(lues, 16.0, Vue(3.0, 48.88, 3.01, 48.90)).isEmpty())
        assertEquals(7, Gares.aMontrer(lues, 16.0, null, max = 7).size)
    }

    @Test fun `nothing written under a stop pin, whatever the zoom (13 December) - the mode's pin alone`() {
        // Le texte sous l'épingle venait du « titre » des points de la couche des arrêts : le calque n'en écrit plus.
        val e = calque(CalquesPoints.epingles("x-epingle", "x", false, zoomMin = Gares.ZOOM_STATIONS, sansTexte = true))
        assertEquals("\"\"", e["layout"]!!.jsonObject["text-field"].toString())
    }

    /**
     * Une station de métro de petite couronne (13 décembre) : la ligne 4 à Bagneux, à 1,2 km du centre de la vue, au
     * milieu de 900 arrêts de bus (deux poteaux par arrêt, comme OpenStreetMap). Au zoom 15, la vue élargie en contient
     * plus que le plafond : triées par distance seule, les 300 places allaient toutes aux bus, et le métro sortait.
     */
    @Test fun `the cap never drops a metro, a tram or a station for buses - dense inner suburbs`() {
        val centre = PointGeo(48.8000, 2.3100)
        val rnd = java.util.Random(4)
        val bus = (0 until 900).map { i ->
            Station(PointGeo(centre.lat - 0.02 + rnd.nextDouble() * 0.04, centre.lon - 0.012 + rnd.nextDouble() * 0.024), "bus", "#7D8796", "${100 + i % 120}", "${100 + i % 120}", emptyList())
        }
        val metro = Station(PointGeo(centre.lat + 0.0105, centre.lon), "subway", "#C04191", "M", "4", listOf(LigneDeStation("subway", "4", "#C04191")))
        val tram = Station(PointGeo(centre.lat - 0.0070, centre.lon + 0.004), "tram", "#9b59b6", "T6", "T6", listOf(LigneDeStation("tram", "T6", "#9b59b6")))
        val rer = Station(PointGeo(centre.lat - 0.0090, centre.lon - 0.006), "rer", "#5291CE", "B", "B", listOf(LigneDeStation("rer", "B", "#5291CE")))
        // L'ordre d'igor-geo : le ferré d'abord, puis les bus ; ici mélangés, comme deux carreaux mis bout à bout.
        val toutes = bus.take(450) + metro + bus.drop(450) + tram + rer
        val vue = Carreaux.vue(centre, 15.0, 400, 800)
        for (z in listOf(15.0, 15.5, 16.0)) {
            val v = Carreaux.vue(centre, z, 400, 800)
            val vues = Gares.aMontrer(toutes, z, v)
            assertTrue("zoom $z : jamais plus que le plafond", vues.size <= Gares.MAX_STATIONS)
            for (s in listOf(metro, tram, rer)) assertTrue("zoom $z : ${s.mode} gardé", s in vues || !elargie(v).contient(s.position))
        }
        val vues = Gares.aMontrer(toutes, 15.0, vue)
        assertEquals(Gares.MAX_STATIONS, vues.size)
        assertTrue(metro in vues); assertTrue(tram in vues); assertTrue(rer in vues)
        // Les bus gardés sont toujours les plus proches du centre.
        val plusLoinGarde = vues.filter { it.mode == "bus" }.maxOf { d2(it.position, centre) }
        val plusPresLaisse = toutes.filter { it.mode == "bus" && it !in vues && elargie(vue).contient(it.position) }.minOf { d2(it.position, centre) }
        assertTrue(plusLoinGarde <= plusPresLaisse)
        // Même avec plus de gares et de métros que le plafond : eux d'abord, les plus proches, aucun bus.
        val ferres = (0 until 400).map { metro.copy(position = PointGeo(centre.lat + it * 0.00002, centre.lon), badge = "M$it") }
        assertTrue(Gares.aMontrer(ferres + bus, 15.0, vue).none { it.mode == "bus" })
    }

    @Test fun `drawing order - stations, then metro, then tram, then buses (the highest drawn on top)`() {
        val rangs = listOf("rer", "train", "transilien", "subway", "tram", "bus").map(Gares::priorite)
        assertTrue(rangs[0] == rangs[1] && rangs[1] == rangs[2])
        assertTrue(rangs[2] > rangs[3] && rangs[3] > rangs[4] && rangs[4] > rangs[5])
        // Le calque des arrêts trie ses épingles par cette clé (allow-overlap : la plus haute est dessinée par-dessus).
        val e = calque(CalquesPoints.epingles("x-epingle", "x", false, zoomMin = Gares.ZOOM_STATIONS, sansTexte = true, trie = true))
        assertEquals("""["coalesce",["get","priorite"],0]""", e["layout"]!!.jsonObject["symbol-sort-key"].toString())
        assertNull(calque(CalquesPoints.epingles("y", "y", false))["layout"]!!.jsonObject["symbol-sort-key"])
    }

    private fun elargie(v: Vue): Vue { val dx = v.est - v.ouest; val dy = v.nord - v.sud; return Vue(v.ouest - dx, v.sud - dy, v.est + dx, v.nord + dy) }
    private fun d2(a: PointGeo, b: PointGeo) = (a.lon - b.lon) * (a.lon - b.lon) + (a.lat - b.lat) * (a.lat - b.lat)

    @Test fun `the zoom steps - one more each time a threshold is passed`() {
        // Croquis 108 : les gares (12 depuis le 21 décembre) et le tram (13,5) ajoutent leurs paliers.
        assertEquals(listOf(9.5, 10.0, 12.0, 12.5, 13.0, 13.0, 13.5, 15.0, 15.2), Gares.PALIERS)
        assertEquals(0, Gares.palier(9.0)); assertEquals(2, Gares.palier(11.0)); assertEquals(3, Gares.palier(12.0)); assertEquals(4, Gares.palier(12.5))
        assertEquals(7, Gares.palier(14.9)); assertEquals(8, Gares.palier(15.0)); assertEquals(9, Gares.palier(15.2)); assertEquals(9, Gares.palier(20.0))
        // Du zoom 15,5 au zoom 11 : le palier change, les écrans sont prévenus.
        assertTrue(Gares.palier(15.5) != Gares.palier(11.0))
    }

    @Test fun `the pin layer of the stations - minzoom on the layer, each point's own zoom, no text`() {
        val e = calque(CalquesPoints.epingles("x-epingle", "x", false, zoomMin = Gares.ZOOM_STATIONS, sansTexte = true))
        assertEquals(12.5, e["minzoom"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals("""["all",["!=",["get","forme"],""],[">=",["zoom"],["coalesce",["get","zmin"],0]]]""", e["filter"].toString())
        val l = e["layout"]!!.jsonObject
        assertEquals("\"\"", l["text-field"].toString())
        // La taille : celle des autres épingles, en pixels, bornée (36 × 45 dp × 0,7 au plus hors voiture : 25 × 32).
        assertEquals(calque(CalquesPoints.epingles("y", "y", false))["layout"]!!.jsonObject["icon-size"], l["icon-size"])
        assertTrue(l["icon-size"].toString().endsWith(""",18,["case",["==",["get","forme"],"voiture"],1.133,0.7]]"""))
        // Les autres couches : comme avant (ni minzoom, ni zoom dans le filtre).
        val autre = calque(CalquesPoints.epingles("y", "y", false))
        assertNull(autre["minzoom"]); assertEquals("""["!=",["get","forme"],""]""", autre["filter"].toString())
        assertEquals("""["get","titre"]""", autre["layout"]!!.jsonObject["text-field"].toString())
        // Les autres calques de points de la couche portent le même minzoom.
        assertEquals(12.5, calque(CalquesPoints.insignes("i", "x", gras = true, zoomMin = 12.5))["minzoom"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals(12.5, calque(CalquesPoints.etiquettes("t", "x", zoomMin = 12.5))["minzoom"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertNull(calque(CalquesPoints.insignes("i", "x", gras = true))["minzoom"])
        assertEquals("""["all",["==",["get","image"],""],[">=",["zoom"],["coalesce",["get","zmin"],0]]]""", CalquesPoints.filtreAvecZoom("image", ""))
    }

    @Test fun `Mapbox's stop names are never written on the map (12 December), nor anything under Igor's pins`() {
        for (couverts in listOf(emptySet(), setOf("11/1036/704"))) {
            val l = calque(Epingles.calqueArrets(emptySet(), couverts))["layout"]!!.jsonObject
            assertNull(l["text-field"]); assertNull(l["text-offset"])
            assertEquals("false", l["icon-allow-overlap"].toString())
        }
    }

    // --- les incidents ---
    private fun incident(id: String, sorte: String = "closed", routes: List<String> = emptyList(), retard: Int = 0) =
        Incident(id, sorte, "Route fermée", sorte == "closed", "", "", "", routes, retard, listOf(ici))

    @Test fun `incidents - none in a wide view, main roads only up to zoom 13, all of them close up`() {
        val rue = incident("rue"); val a86 = incident("a86", routes = listOf("A86")); val n13 = incident("n13", "works", listOf("N 13"))
        val accident = incident("acc", "accident"); val bouchon = incident("jam", "jam", retard = 420); val d9 = incident("d9", routes = listOf("D9"))
        assertFalse(Alertes.important(rue)); assertFalse(Alertes.important(d9)); assertFalse(Alertes.important(incident("j", "jam", retard = 60)))
        assertTrue(Alertes.important(a86)); assertTrue(Alertes.important(n13)); assertTrue(Alertes.important(accident)); assertTrue(Alertes.important(bouchon))
        val tous = listOf(rue, a86, d9, n13, accident, bouchon)
        assertTrue(Alertes.aDessiner(tous, 9.99).isEmpty())
        assertEquals(listOf("a86", "n13", "acc", "jam"), Alertes.aDessiner(tous, 11.0).map { it.id })
        assertEquals(4, Alertes.aDessiner(tous, 12.99).size)
        assertEquals(listOf("a86", "n13", "acc", "jam", "rue", "d9"), Alertes.aDessiner(tous, 13.0).map { it.id })
        // Sans zoom connu : comme de près. Jamais plus que le plafond, les importants gardés.
        assertEquals(6, Alertes.aDessiner(tous, null).size)
        val foule = (0 until 100).map { incident("r$it") } + a86
        assertEquals(Alertes.MAX_INCIDENTS, Alertes.aDessiner(foule, 16.0).size)
        assertEquals("a86", Alertes.aDessiner(foule, 16.0).first().id)
    }

    /** 21 décembre 2026 : un carré qu'igor-geo relit (gardé par une version d'avant, bus seuls) ne cache rien de Mapbox. */
    @Test fun `only complete squares with stations cover the Mapbox stops`() {
        val s = listOf(station("bus", "73"))
        val couverts = Gares.couverts(mapOf(
            "11/1/1" to LignesTransport(false, emptyList(), s),
            "11/1/2" to LignesTransport(true, emptyList(), s),
            "11/1/3" to LignesTransport(false, emptyList(), emptyList()),
            "11/1/4" to null,
        ))
        assertEquals(setOf("11/1/1"), couverts)
    }
}
