package work.igor.explorer.ecrans

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.GeoException
import work.igor.commun.explorer.guidage.LectureGuidage
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Carburant
import work.igor.commun.explorer.guidage.ModeTrajet
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.explorer.guidage.ProchainDepart
import work.igor.commun.explorer.guidage.TriStations
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.Orientation
import work.igor.explorer.ecrans.carte.PositionCarte
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.LiaisonCarte
import work.igor.explorer.ecrans.etat.Memoire
import work.igor.explorer.ecrans.etat.Navigation
import work.igor.explorer.ecrans.etat.Panneau

/** Un igor-geo factice : un trajet tout droit vers le nord (3 km), un virage à droite à 1 km ; il note les appels. */
private class GeoFacticeGuidage : Geo {
    override val base = "https://exemple.invalid/site/app/geo/"
    val appels = mutableListOf<Pair<String, JsonObject>>()
    var garee: String = """{"ok":false}"""
    /** Ce que le service route répond à la place du trajet tout droit ; ou le refus qu'il lève. */
    var routeRepond: String? = null
    var routeRefus: GeoException? = null

    override suspend fun get(chemin: String, parametres: Map<String, String>): JsonElement {
        appels += chemin to JsonObject(emptyMap())
        return Json.parseToJsonElement(if (chemin == "car/parked") garee else "{}")
    }
    override suspend fun post(chemin: String, corps: JsonElement): JsonElement = JsonObject(emptyMap())
    override suspend fun octets(chemin: String, parametres: Map<String, String>): ByteArray? = null
    override fun entetes(methode: String, url: String): Map<String, String>? = null

    override suspend fun appel(service: String, donnees: JsonObject): JsonObject {
        appels += service to donnees
        if (service == "route") routeRefus?.let { throw it }
        val t = when (service) {
            "route" -> routeRepond ?: route(donnees["route_type"]?.jsonPrimitive?.content == "shortest")
            "route_along" -> """{"ok":true,"cameras":[{"lat":${LAT0 + 20 * PAS},"lon":$LON,"what":"Radar fixe","along_m":2000}],"fuel":[{"lat":${LAT0 + 15 * PAS},"lon":$LON,"brand":"Relais","gazole":1.789,"along_m":1500}]}"""
            "car_limit" -> """{"enabled":true,"ok":true,"limit":50}"""
            "car_nearby" -> """{"ok":true,"places":[{"lat":${LAT0 + 0.002},"lon":$LON,"name":"Station du Port","brand":"Relais"},{"lat":${LAT0 + 0.0005},"lon":$LON,"name":"Station du Pont","brand":"Total"}]}"""
            "car_fuel" -> """{"ok":true,"stations":[{"lat":${LAT0 + 0.002},"lon":$LON,"brand":"Relais","prices":{"gazole":1.719}},{"lat":${LAT0 + 0.0005},"lon":$LON,"brand":"Total","prices":{"gazole":1.799}}]}"""
            else -> """{"ok":false}"""
        }
        return Json.parseToJsonElement(t).jsonObject
    }

    private fun route(court: Boolean): String {
        val pts = (0..30).joinToString(",") { "[$LON,${LAT0 + it * PAS}]" }
        val d = if (court) 2700 else 3000
        val s = if (court) 400 else 300
        return """{"enabled":true,"ok":true,"source":"tomtom","routes":[{"coords":[$pts],"distance":$d,"duration":$s,"mode":"car",
            "steps":[{"at":1000,"loc":[$LON,${LAT0 + 10 * PAS}],"maneuver":"TURN_RIGHT","road":"Rue de Pontoise","refs":["D 14"]},
                     {"at":3000,"loc":[$LON,${LAT0 + 30 * PAS}],"maneuver":"ARRIVE"}],
            "limits":[{"start":0,"end":30,"v":50}]}]}"""
    }

    fun nombre(service: String) = appels.count { it.first == service }

    companion object {
        const val LAT0 = 48.80
        const val LON = 2.30
        const val PAS = 0.0009
    }
}

private class MemoireFactice : Memoire {
    val m = mutableMapOf<String, String>()
    override fun lis(cle: String) = m[cle]
    override fun ecris(cle: String, valeur: String) { m[cle] = valeur }
}

@OptIn(ExperimentalCoroutinesApi::class)
class NavigationTest {
    private val ici = PointGeo(GeoFacticeGuidage.LAT0, GeoFacticeGuidage.LON)

    private class Banc(
        val etat: ExplorerEtat, val geo: GeoFacticeGuidage, val carte: CarteFactice, val dit: MutableList<String>, val memoire: MemoireFactice,
    )

    private fun TestScope.banc(memoire: MemoireFactice = MemoireFactice(), depart: ProchainDepart? = null, garee: String? = null): Banc {
        val etat = ExplorerEtat()
        val geo = GeoFacticeGuidage().also { g -> garee?.let { g.garee = it } }
        val carte = CarteFactice()
        val dit = mutableListOf<String>()
        backgroundScope.launch { LiaisonCarte(etat, carte).suis() }
        backgroundScope.launch {
            Navigation(etat, geo, carte, { dit += it }, memoire, horloge = { testScheduler.currentTime + T0 }, heure = { "12:00" },
                prochainDepart = depart?.let { d -> { d } }).suis()
        }
        runCurrent()
        return Banc(etat, geo, carte, dit, memoire)
    }

    private fun TestScope.va(b: Banc, i: Double, kmh: Double = 50.0) {
        b.carte.recoit(PositionCarte(PointGeo(GeoFacticeGuidage.LAT0 + i * GeoFacticeGuidage.PAS, GeoFacticeGuidage.LON), 0.0, kmh / 3.6, 5.0, T0 + testScheduler.currentTime))
        runCurrent()
    }

    private fun TestScope.versPontoise(b: Banc) {
        va(b, 0.0)
        b.etat.itineraires.allerVers(PointGeo(GeoFacticeGuidage.LAT0 + 30 * GeoFacticeGuidage.PAS, GeoFacticeGuidage.LON), "Pontoise")
        runCurrent()
    }

    @Test fun `going somewhere asks the routes, shows the choices, the chosen in blue`() = runTest {
        val b = banc()
        versPontoise(b)
        val it = b.etat.itineraires
        assertEquals(Panneau.ITINERAIRES, b.etat.panneaux.ouvert.value)
        assertEquals(5, b.geo.nombre("route"))
        assertEquals(listOf("Le plus rapide", "Le plus court"), it.choix.value.map { c -> c.option.libelle })
        assertEquals(1, it.choix.value[0].radars)
        assertEquals(1.789, it.choix.value[0].gazoleMin!!, 1e-9)
        assertEquals("#6CC4F5", b.carte.lignes[Couche.ITINERAIRE]!!.single().couleur)
        assertEquals("#6B665E", b.carte.lignes[Couche.ITINERAIRES_AUTRES]!!.single().couleur)
        assertTrue(b.carte.cadre.isNotEmpty())
        // Le corps de la demande : de, vers, en voiture.
        val corps = b.geo.appels.first { a -> a.first == "route" }.second
        assertEquals("car", corps["mode"]!!.jsonPrimitive.content)
    }

    @Test fun `no route - the real reason is shown (no key in igor-geo, TomTom's word, the site's refusal)`() = runTest {
        // igor-geo sans aucune clé (essayé en local) : {"enabled": false}, sans un mot.
        val b = banc()
        b.geo.routeRepond = """{"enabled": false}"""
        versPontoise(b)
        assertEquals(LectureGuidage.SANS_CLE, b.etat.itineraires.erreur.value)
        assertTrue(b.etat.itineraires.choix.value.isEmpty())
        // Clés là, réseau fermé (essayé en local) : le mot d'igor-geo.
        b.geo.routeRepond = """{"enabled": true, "ok": false, "error": "TomTom injoignable"}"""
        b.etat.itineraires.allerVers(PointGeo(GeoFacticeGuidage.LAT0 + 30 * GeoFacticeGuidage.PAS, GeoFacticeGuidage.LON), "Pontoise"); runCurrent()
        assertEquals("TomTom injoignable", b.etat.itineraires.erreur.value)
        // Le site refuse (igor-geo pas réglé, rôle sans carte…) : son mot, au lieu de « Pas d'itinéraire ».
        b.geo.routeRefus = GeoException(503, "La carte (igor-geo) n'est pas réglée sur le site.")
        b.etat.itineraires.allerVers(PointGeo(GeoFacticeGuidage.LAT0 + 30 * GeoFacticeGuidage.PAS, GeoFacticeGuidage.LON), "Pontoise"); runCurrent()
        assertEquals("La carte (igor-geo) n'est pas réglée sur le site.", b.etat.itineraires.erreur.value)
    }

    @Test fun `on foot, igor-geo has no key - the reason too`() = runTest {
        val b = banc()
        b.geo.routeRepond = """{"enabled": false}"""
        va(b, 0.0)
        b.etat.itineraires.mode.value = ModeTrajet.A_PIED
        b.etat.itineraires.allerVers(PointGeo(GeoFacticeGuidage.LAT0 + 30 * GeoFacticeGuidage.PAS, GeoFacticeGuidage.LON), "Pontoise"); runCurrent()
        assertEquals(LectureGuidage.SANS_CLE, b.etat.itineraires.erreur.value)
        val corps = b.geo.appels.last { a -> a.first == "route" }.second
        assertEquals("pedestrian", corps["mode"]!!.jsonPrimitive.content)
        assertEquals("2", corps["alternatives"]!!.jsonPrimitive.content)
    }

    @Test fun `without a gesture the first choice leaves after 12 s, a gesture keeps the sheet`() = runTest {
        val b = banc()
        versPontoise(b)
        advanceTimeBy(11_000); runCurrent()
        assertFalse(b.etat.guidage.actif.value)
        advanceTimeBy(1_500); runCurrent()
        assertTrue(b.etat.guidage.actif.value)
        assertTrue(b.carte.fleche)
        assertEquals(Orientation.ROUTE, b.etat.carte.orientation.value)
        advanceTimeBy(1_500); runCurrent()
        val ecrit = b.geo.appels.last { a -> a.first == "car_set" }.second
        assertEquals("destination", ecrit["what"]!!.jsonPrimitive.content)
        assertTrue(ecrit["value"]!!.jsonPrimitive.content.endsWith(";Pontoise"))

        val c = banc()
        versPontoise(c)
        c.etat.itineraires.choisis(1)
        advanceTimeBy(20_000); runCurrent()
        assertFalse(c.etat.guidage.actif.value)
        assertEquals("Le plus court", c.etat.itineraires.choix.value[c.etat.itineraires.choisi.value].option.libelle)
    }

    @Test fun `guidance shows the turn, says it, limits, the radar, and stopping clears everything`() = runTest {
        val b = banc()
        versPontoise(b)
        b.etat.itineraires.partir(); runCurrent()
        assertTrue(b.etat.guidage.actif.value)
        assertNull(b.etat.panneaux.ouvert.value)
        advanceTimeBy(1_500); runCurrent()  // route_along et la météo du trajet, par la boucle
        va(b, 5.6)
        val bandeau = b.etat.guidage.bandeau.value!!
        assertEquals("arrow-right-top", bandeau.picto)
        assertEquals("450 m", bandeau.distance)
        assertTrue(b.dit.last(), b.dit.last().contains("droite"))
        assertEquals(50, b.etat.guidage.limitation.value!!.kmh)
        assertEquals(50, b.etat.guidage.vitesseKmh.value)
        // Le radar à 2 km : pas encore (500 m de portée en ville).
        assertNull(b.etat.guidage.radar.value)
        advanceTimeBy(1_000); runCurrent()
        va(b, 16.0, kmh = 70.0)
        assertNotNull(b.etat.guidage.radar.value)
        assertTrue(b.etat.guidage.limitation.value!!.depassee)
        assertTrue(b.etat.guidage.reperes.value.toString(), b.etat.guidage.reperes.value.any { r -> r.sorte == "radar" })

        b.etat.itineraires.arreter(); runCurrent()
        advanceTimeBy(1_500); runCurrent()
        assertFalse(b.etat.guidage.actif.value)
        assertFalse(b.carte.fleche)
        assertTrue(b.carte.lignes[Couche.ITINERAIRE]!!.isEmpty())
        assertEquals("", b.geo.appels.last { a -> a.first == "car_set" }.second["value"]!!.jsonPrimitive.content)
    }

    @Test fun `alerts only - the turns are not said, the radars are`() = runTest {
        val b = banc()
        b.etat.voix.choisis(ModeVoix.ALERTES)
        versPontoise(b)
        b.etat.itineraires.partir(); runCurrent()
        advanceTimeBy(1_500); runCurrent()
        va(b, 5.6)
        assertTrue(b.dit.none { d -> d.contains("droite") })
        advanceTimeBy(1_000); runCurrent()
        va(b, 16.0, kmh = 70.0)
        assertTrue(b.dit.toString(), b.dit.any { d -> d.contains("adar") })
    }

    @Test fun `during guidance the map follows again 15 s after a finger moved it`() = runTest {
        val b = banc()
        versPontoise(b)
        b.etat.itineraires.partir(); runCurrent()
        b.carte.glisse(); runCurrent()
        assertFalse(b.etat.carte.suivi.value)
        advanceTimeBy(10_000); runCurrent()
        assertFalse(b.etat.carte.suivi.value)
        advanceTimeBy(6_000); runCurrent()
        assertTrue(b.etat.carte.suivi.value)
    }

    @Test fun `off the route five times - a new route is asked`() = runTest {
        val b = banc()
        versPontoise(b)
        b.etat.itineraires.partir(); runCurrent()
        val avant = b.geo.nombre("route")
        advanceTimeBy(9_000); runCurrent()
        repeat(6) { k ->
            b.carte.recoit(PositionCarte(PointGeo(GeoFacticeGuidage.LAT0 + 0.001 * k, GeoFacticeGuidage.LON + 0.004), 90.0, 14.0, 5.0, T0 + testScheduler.currentTime))
            advanceTimeBy(1_000); runCurrent()
        }
        assertEquals(avant + 1, b.geo.nombre("route"))
    }

    @Test fun `stations - nearby, with prices, sorted, the cheapest in green`() = runTest {
        val b = banc()
        va(b, 0.0)
        runCurrent()
        b.etat.stations.cherche(); runCurrent()
        val l = b.etat.stations.lignes.value
        assertEquals(listOf("Total", "Relais"), l.map { s -> s.station.marque })
        assertTrue(l[1].moinsChere)
        b.etat.stations.trie(TriStations.PRIX); runCurrent()
        assertEquals("Relais", b.etat.stations.lignes.value.first().station.marque)
        assertEquals("prix du ministère · 2 stations", b.etat.stations.note.value)
        assertEquals(2, b.carte.points[Couche.STATIONS]!!.size)
    }

    @Test fun `the choices are kept - voice, fuel, mode`() = runTest {
        val m = MemoireFactice()
        val b = banc(m)
        b.etat.voix.choisis(ModeVoix.MUET)
        b.etat.stations.carburantSuivant()
        b.etat.itineraires.changeMode(ModeTrajet.VELO)
        runCurrent()
        assertEquals("off", m.m["voix"]); assertEquals("e10", m.m["carburant"]); assertEquals("bicycle", m.m["mode"])
        val c = banc(m)
        assertEquals(ModeVoix.MUET, c.etat.voix.mode.value)
        assertEquals(Carburant.E10, c.etat.stations.carburant.value)
        assertEquals(ModeTrajet.VELO, c.etat.itineraires.mode.value)
    }

    @Test fun `the parked car is on the map, touching it goes there on foot`() = runTest {
        val b = banc(garee = """{"ok":true,"tracker":"device_tracker.voiture","lat":48.81,"lon":2.31,"since":"","age_s":600,"moving":false}""")
        va(b, 0.0); runCurrent()
        advanceTimeBy(61_000); runCurrent()
        assertNotNull(b.etat.guidage.voitureGaree.value)
        assertEquals(1, b.carte.points[Couche.VOITURE]!!.size)
        b.carte.touche(Couche.VOITURE, "voiture"); runCurrent()
        assertEquals(ModeTrajet.A_PIED, b.etat.itineraires.mode.value)
        assertEquals("Votre voiture", b.etat.itineraires.destination.value!!.nom)
    }

    @Test fun `leave on time - the chip shows, closing keeps it closed, going there computes the routes`() = runTest {
        val d = ProchainDepart(T0 + 25 * 60_000, PointGeo(48.9, 2.4), "Dîner chez Paul", "", T0 + 45 * 60_000, 20, false)
        val b = banc(depart = d)
        runCurrent()
        assertEquals(d, b.etat.guidage.depart.value)
        b.etat.itineraires.yAller(); runCurrent()
        assertEquals("Dîner chez Paul", b.etat.itineraires.destination.value!!.nom)
        assertNull(b.etat.guidage.depart.value)

        val c = banc(depart = d)
        c.etat.guidage.fermeDepart()
        advanceTimeBy(31_000); runCurrent()
        assertNull(c.etat.guidage.depart.value)
    }

    private companion object {
        /** Un instant fixe (le 3 décembre 2026, 18 h UTC). */
        const val T0 = 1_796_320_800_000L
    }
}
