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
import work.igor.explorer.ecrans.etat.choisisBout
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
import work.igor.explorer.ecrans.carte.CameraCarte
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.Orientation
import work.igor.explorer.ecrans.carte.PositionCarte
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.LiaisonCarte
import work.igor.explorer.ecrans.etat.Memoire
import work.igor.explorer.ecrans.etat.Navigation
import work.igor.explorer.ecrans.etat.PublicationGuidage
import work.igor.commun.explorer.RaisonGeo
import work.igor.explorer.ecrans.etat.EssaiVoix
import work.igor.explorer.ecrans.etat.EtatVoix
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.etat.Parleur

/** Un igor-geo factice : un trajet tout droit vers le nord (3 km), un virage à droite à 1 km ; il note les appels. */
private class GeoFacticeGuidage : Geo {
    override val base = "https://exemple.invalid/site/app/geo/"
    val appels = mutableListOf<Pair<String, JsonObject>>()
    var garee: String = """{"ok":false}"""
    /** Ce que le service route répond à la place du trajet tout droit ; ou le refus qu'il lève. */
    var routeRepond: String? = null
    var routeRefus: GeoException? = null
    /** Ce qu'un service répond à la place de sa réponse habituelle, ou ce qu'il lève. */
    val repond = mutableMapOf<String, String>()
    val refus = mutableMapOf<String, Exception>()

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
        refus[service]?.let { throw it }
        val t = repond[service] ?: when (service) {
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
        val publication: PublicationGuidage,
    )

    private fun TestScope.banc(memoire: MemoireFactice = MemoireFactice(), depart: ProchainDepart? = null, garee: String? = null, parleur: Parleur? = null, obd: () -> Double? = { null }, voiture: () -> Boolean = { false }): Banc {
        val etat = ExplorerEtat()
        val geo = GeoFacticeGuidage().also { g -> garee?.let { g.garee = it } }
        val carte = CarteFactice()
        val dit = mutableListOf<String>()
        // De nuit (2 h sans position, et le soleil d'une nuit de janvier une fois la position connue) : les teintes du
        // tracé ne dépendent pas de l'heure de la machine d'essai (sans l'horloge, elles viraient au jour vers midi).
        backgroundScope.launch { LiaisonCarte(etat, carte, horloge = { NUIT }, heureLocale = { 2 }).suis() }
        val publication = PublicationGuidage(etat, horloge = { testScheduler.currentTime + T0 })
        backgroundScope.launch {
            Navigation(etat, geo, carte, parleur ?: Parleur { dit += it }, memoire, horloge = { testScheduler.currentTime + T0 }, heure = { "12:00" },
                prochainDepart = depart?.let { d -> { d } }, vitesseReelle = obd, enVoiture = voiture, ouvreCarte = {}, publication = publication).suis()
        }
        runCurrent()
        return Banc(etat, geo, carte, dit, memoire, publication)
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

    @Test fun `going somewhere asks the routes, shows the choices, the chosen in turquoise`() = runTest {
        val b = banc()
        versPontoise(b)
        val it = b.etat.itineraires
        assertEquals(Panneau.ITINERAIRES, b.etat.panneaux.ouvert.value)
        assertEquals(5, b.geo.nombre("route"))
        assertEquals(listOf("Le plus rapide", "Le plus court"), it.choix.value.map { c -> c.option.libelle })
        assertEquals(1, it.choix.value[0].radars)
        assertEquals(1.789, it.choix.value[0].gazoleMin!!, 1e-9)
        assertEquals("#8BEBFA", b.carte.lignes[Couche.ITINERAIRE]!!.single().couleur)
        assertEquals("#6B665E", b.carte.lignes[Couche.ITINERAIRES_AUTRES]!!.single().couleur)
        assertTrue(b.carte.cadre.isNotEmpty())
        // Le corps de la demande : de, vers, en voiture.
        val corps = b.geo.appels.first { a -> a.first == "route" }.second
        assertEquals("car", corps["mode"]!!.jsonPrimitive.content)
    }

    private fun point(i: Double) = PointGeo(GeoFacticeGuidage.LAT0 + i * GeoFacticeGuidage.PAS, GeoFacticeGuidage.LON)
    private fun de(b: Banc) = b.geo.appels.last { it.first == "route" }.second.getValue("from").toString()

    @Test fun `un trajet part d'ailleurs, il se regarde, aucun guidage ni compte a rebours, jusqu'a ce qu'on y soit`() = runTest {
        val b = banc()
        versPontoise(b)
        val i = b.etat.itineraires
        assertNotNull(i.departDans.value)
        i.changeDepart(point(-20.0), "Gare centrale"); runCurrent()
        assertTrue(de(b), de(b).contains("${point(-20.0).lat}"))
        assertTrue(i.choix.value.isNotEmpty())
        assertNull(i.departDans.value)
        assertEquals("Gare centrale", b.carte.points[Couche.DESTINATION]!!.first { it.id == "depart" }.titre)
        // Ni le doigt, ni l'autoradio, ni le temps qui passe ne lancent le GPS.
        i.partir(); runCurrent(); i.choisis(1); advanceTimeBy(30_000); runCurrent()
        assertFalse(b.etat.guidage.actif.value); assertNull(i.departDans.value)
        i.regarder(); runCurrent(); assertFalse(b.etat.guidage.actif.value)
        // À moins de 300 m du départ : « Partir » marche, et le guidage repart de la position.
        va(b, -18.0)
        assertFalse(b.etat.guidage.actif.value)
        i.partir(); runCurrent()
        assertTrue(b.etat.guidage.actif.value); assertNull(i.depart.value)
    }

    @Test fun `sans GPS, un trajet depuis ailleurs se calcule quand meme`() = runTest {
        val b = banc()
        val i = b.etat.itineraires
        i.allerVers(point(30.0), "Pontoise"); runCurrent()
        assertEquals(0, b.geo.nombre("route"))
        i.changeDepart(point(0.0), "Gare centrale"); runCurrent()
        assertTrue(i.choix.value.isNotEmpty())
        i.partir(); runCurrent(); assertFalse(b.etat.guidage.actif.value)
    }

    @Test fun `inverser fige la position, le meme endroit ne se calcule pas, annuler remet votre position`() = runTest {
        val b = banc()
        versPontoise(b)
        val i = b.etat.itineraires
        assertTrue(i.inverse()); runCurrent()
        assertEquals("Pontoise", i.depart.value!!.nom); assertEquals(point(0.0), i.destination.value!!.position)
        val appels = b.geo.nombre("route")
        i.changeDepart(null, ""); runCurrent()
        assertEquals(work.igor.commun.explorer.guidage.DepartTrajet.MEME_ENDROIT, i.erreur.value); assertTrue(i.choix.value.isEmpty())
        assertEquals(appels, b.geo.nombre("route"))
        i.changeDepart(point(20.0), "Gare"); runCurrent()
        b.etat.retour(); runCurrent()
        assertNull(i.depart.value); assertNull(i.destination.value)
    }

    @Test fun `l'appui long pose le depart, sinon il ajoute une etape`() = runTest {
        val b = banc()
        versPontoise(b)
        b.etat.choisisBout(work.igor.commun.explorer.guidage.BoutTrajet.DEPART); runCurrent()
        b.etat.touche(work.igor.explorer.ecrans.etat.Touche.Long(point(-10.0))); runCurrent()
        assertEquals(point(-10.0), b.etat.itineraires.depart.value!!.position)
        assertTrue(b.etat.itineraires.destination.value!!.etapes.isEmpty())
        assertEquals(Panneau.ITINERAIRES, b.etat.panneaux.ouvert.value)
        b.etat.touche(work.igor.explorer.ecrans.etat.Touche.Long(point(10.0))); runCurrent()
        assertEquals(1, b.etat.itineraires.destination.value!!.etapes.size)
        assertNotNull(b.etat.itineraires.depart.value)
        // Retour pendant le choix : rien n'est perdu.
        b.etat.choisisBout(work.igor.commun.explorer.guidage.BoutTrajet.ARRIVEE); b.etat.retour(); runCurrent()
        assertEquals("Pontoise", b.etat.itineraires.destination.value!!.nom)
    }

    @Test fun `with a waypoint the chosen route is violet up to it then turquoise, and the flags take the same colours`() = runTest {
        val b = banc()
        versPontoise(b)
        b.etat.itineraires.ajouteEtape(PointGeo(GeoFacticeGuidage.LAT0 + 15 * GeoFacticeGuidage.PAS, GeoFacticeGuidage.LON), "Boulangerie")
        runCurrent()
        val choisi = b.carte.lignes[Couche.ITINERAIRE]!!.single()
        assertEquals("#B48CE0", choisi.couleur)
        assertEquals("#B48CE0", choisi.degrade.first().second); assertEquals("#8BEBFA", choisi.degrade.last().second)
        val drapeaux = b.carte.points[Couche.DESTINATION]!!.associate { it.id to it.couleur }
        assertEquals("#8BEBFA", drapeaux["destination"]); assertEquals("#B48CE0", drapeaux["etape0"])
    }

    @Test fun `by day the route is deep turquoise with its glow, the waypoint violet deeper, the flags too (croquis 120)`() = runTest {
        val b = banc()
        versPontoise(b)
        b.etat.carte.lumiereMontree(work.igor.commun.explorer.Eclairage.JOUR); runCurrent()
        val seul = b.carte.lignes[Couche.ITINERAIRE]!!.single()
        assertEquals("#16A6CF", seul.couleur); assertEquals("#1593C2", seul.couleurHalo)
        assertEquals("#16A6CF", b.carte.points[Couche.DESTINATION]!!.first { it.id == "destination" }.couleur)
        b.etat.itineraires.ajouteEtape(PointGeo(GeoFacticeGuidage.LAT0 + 15 * GeoFacticeGuidage.PAS, GeoFacticeGuidage.LON), "Boulangerie")
        runCurrent()
        val choisi = b.carte.lignes[Couche.ITINERAIRE]!!.single()
        assertEquals("#8A5BD6", choisi.couleur); assertEquals("#8A5BD6", choisi.couleurHalo)
        assertEquals("#16A6CF", choisi.degrade.last().second); assertEquals("#1593C2", choisi.degradeHalo.last().second)
        assertEquals(choisi.degrade.map { it.first }, choisi.degradeHalo.map { it.first })
        // À la nuit tombée, le tracé reprend le turquoise pâle (sa lueur aussi).
        b.etat.carte.lumiereMontree(work.igor.commun.explorer.Eclairage.CREPUSCULE); runCurrent()
        val nuit = b.carte.lignes[Couche.ITINERAIRE]!!.single()
        assertEquals("#8BEBFA", nuit.degrade.last().second); assertEquals("#8BEBFA", nuit.degradeHalo.last().second)
    }

    @Test fun `on the satellite photos the route stays pale turquoise, even by day`() = runTest {
        val b = banc()
        versPontoise(b)
        b.etat.carte.lumiereMontree(work.igor.commun.explorer.Eclairage.JOUR); runCurrent()
        assertEquals("#16A6CF", b.carte.lignes[Couche.ITINERAIRE]!!.single().couleur)
        b.etat.carte.satellite(true); runCurrent()
        assertTrue(b.carte.satellite)
        val l = b.carte.lignes[Couche.ITINERAIRE]!!.single()
        assertEquals("#8BEBFA", l.couleur); assertEquals("#8BEBFA", l.couleurHalo)
        assertEquals("#8BEBFA", b.carte.points[Couche.DESTINATION]!!.first { it.id == "destination" }.couleur)
        b.etat.carte.satellite(false); runCurrent()
        assertEquals("#16A6CF", b.carte.lignes[Couche.ITINERAIRE]!!.single().couleur)
    }

    @Test fun `the chosen route is coloured by the traffic, in a gradient, then the part driven trimmed away`() = runTest {
        val b = banc()
        // Le même trajet tout droit, un bouchon (rouge) de 1,5 à 2 km et un ralentissement (ambre) de 2,5 à 2,8 km.
        val pts = (0..30).joinToString(",") { "[${GeoFacticeGuidage.LON},${GeoFacticeGuidage.LAT0 + it * GeoFacticeGuidage.PAS}]" }
        b.geo.routeRepond = """{"enabled":true,"ok":true,"source":"tomtom","routes":[{"coords":[$pts],"distance":3000,"duration":300,"mode":"car","delay":120,
            "steps":[{"at":3000,"loc":[${GeoFacticeGuidage.LON},${GeoFacticeGuidage.LAT0 + 30 * GeoFacticeGuidage.PAS}],"maneuver":"ARRIVE"}],
            "jams":[{"start":15,"end":20,"level":2,"delay":120,"kind":"jam"},{"start":25,"end":28,"level":1,"delay":0,"kind":"slow"}]}]}"""
        versPontoise(b)
        val choisi = b.carte.lignes[Couche.ITINERAIRE]!!.single()
        assertEquals("#8BEBFA", choisi.couleur); assertTrue(choisi.halo && choisi.echelle); assertNull(choisi.lisere)
        assertEquals(setOf("#8BEBFA", "#E2A94A", "#E0372F"), choisi.degrade.map { it.second }.toSet())
        assertEquals(0.0, choisi.degrade.first().first, 1e-9); assertEquals(1.0, choisi.degrade.last().first, 1e-9)
        // Les autres itinéraires restent gris, sans dégradé.
        assertTrue(b.carte.lignes[Couche.ITINERAIRES_AUTRES]!!.all { it.degrade.isEmpty() })

        b.etat.itineraires.partir(); runCurrent()
        advanceTimeBy(1_500); runCurrent()
        va(b, 22.0)
        // Le bouchon est passé : la route reste entière (son dégradé aussi, calculé sur toute la ligne), le bleu rogné
        // jusqu'à la flèche cache le bouchon ; dessous, le tracé pâli, sans dégradé.
        val route = b.carte.lignes[Couche.ITINERAIRE]!!.single()
        assertEquals(31, route.points.size)
        assertEquals(setOf("#8BEBFA", "#E2A94A", "#E0372F"), route.degrade.map { it.second }.toSet())
        val finBouchon = route.degrade.last { it.second == "#E0372F" }.first
        assertTrue("le bouchon (fin à $finBouchon) est derrière la flèche (${b.carte.fraction(Couche.ITINERAIRE)})", b.carte.fraction(Couche.ITINERAIRE) > finBouchon)
        assertTrue(b.carte.lignes[Couche.ITINERAIRES_AUTRES]!!.all { it.degrade.isEmpty() })
    }

    // --- croquis 154 : l'itinéraire gardé tant que le trajet n'est pas fini ---
    private val cle = work.igor.commun.guidage.ItineraireGarde.CLE

    @Test fun `guidance in the car keeps the itinerary until it is stopped`() = runTest {
        val b = banc()
        versPontoise(b)
        b.etat.itineraires.partir(); runCurrent()
        advanceTimeBy(1_500); runCurrent()
        val garde = work.igor.commun.guidage.ItineraireGarde.lis(b.memoire.m[cle], T0 + testScheduler.currentTime)
        assertEquals("Pontoise", garde?.nom)
        b.etat.itineraires.arreter(); runCurrent()
        assertEquals("", b.memoire.m[cle])
    }

    /** Croquis 200 : « Reprendre le dernier guidage », même après un arrêt, et d'une ouverture à l'autre. */
    @Test fun `le dernier guidage se reprend apres un arret`() = runTest {
        val m = MemoireFactice()
        val b = banc(memoire = m)
        versPontoise(b)
        b.etat.itineraires.partir(); runCurrent()
        b.etat.itineraires.arreter(); runCurrent()
        assertNull(b.etat.itineraires.destination.value)
        val rouvert = banc(memoire = m)
        assertEquals("Pontoise", rouvert.etat.itineraires.dernier.value?.first?.nom)
        va(rouvert, 0.0)
        rouvert.etat.itineraires.reprendsDernier(); runCurrent()
        assertEquals("Pontoise", rouvert.etat.itineraires.destination.value?.nom)
        assertEquals(ModeTrajet.VOITURE, rouvert.etat.itineraires.mode.value)
    }

    /** Croquis 200 : l'arrivée se montre jusqu'à « Terminer », avec ce qui a été parcouru. */
    @Test fun `l'arrivee reste, avec la distance parcourue`() = runTest {
        val b = banc()
        versPontoise(b)
        b.etat.itineraires.partir(); runCurrent()
        var i = 0.0
        while (i <= 31.0 && b.etat.guidage.arrivee.value == null) { va(b, i); advanceTimeBy(1_000); i += 0.3 }
        val a = b.etat.guidage.arrivee.value
        assertEquals("Pontoise", a?.nom)
        assertTrue("${a?.metres}", a!!.metres in 2_700.0..3_100.0)
        advanceTimeBy(6_000); runCurrent()
        assertFalse(b.etat.guidage.actif.value)
        assertEquals(a, b.etat.guidage.arrivee.value)
    }

    /** Croquis 200 : « Démarrer un trajet » compte la distance sans socle ni destination. */
    @Test fun `un trajet demarre a la main compte sa distance`() {
        val e = work.igor.explorer.ecrans.etat.EtatTrajetEnCours().apply { maintenant = { T0 } }
        e.position(T0, ici, 10.0, 5.0)
        e.demarre()
        for (i in 0..10) e.position(T0 + i * 2_000L, PointGeo(ici.lat + i * 0.0002, ici.lon), 10.0, 5.0)
        assertEquals(222.0, e.distanceM.value, 3.0)
        e.termine()
        assertNull(e.manuel.value); assertEquals(0.0, e.distanceM.value, 0.0)
    }

    @Test fun `back in the car without guidance, the kept itinerary comes back with its stops`() = runTest {
        val m = MemoireFactice()
        val d = work.igor.commun.explorer.Destination(PointGeo(GeoFacticeGuidage.LAT0 + 30 * GeoFacticeGuidage.PAS, GeoFacticeGuidage.LON), "Pontoise",
            listOf(work.igor.commun.explorer.Destination(PointGeo(GeoFacticeGuidage.LAT0 + 10 * GeoFacticeGuidage.PAS, GeoFacticeGuidage.LON), "Cergy", emptyList(), emptyList())), emptyList())
        m.m[cle] = work.igor.commun.guidage.ItineraireGarde.ecris(d, T0 - 3_600_000L)
        var dedans = false
        val b = banc(memoire = m, voiture = { dedans })
        va(b, 0.0)
        advanceTimeBy(2_000); runCurrent()
        assertNull(b.etat.itineraires.destination.value)
        dedans = true
        advanceTimeBy(2_000); runCurrent()
        assertEquals(d, b.etat.itineraires.destination.value)
        assertEquals(ModeTrajet.VOITURE, b.etat.itineraires.mode.value)
        assertTrue(b.geo.nombre("route") > 0)
        val via = b.geo.appels.last { it.first == "route" }.second["via"].toString()
        assertTrue(via, via.contains("${GeoFacticeGuidage.LAT0 + 10 * GeoFacticeGuidage.PAS}"))
    }

    @Test fun `a kept itinerary older than 12 hours does not come back`() = runTest {
        val m = MemoireFactice()
        val d = work.igor.commun.explorer.Destination(PointGeo(GeoFacticeGuidage.LAT0 + 30 * GeoFacticeGuidage.PAS, GeoFacticeGuidage.LON), "Pontoise", emptyList(), emptyList())
        m.m[cle] = work.igor.commun.guidage.ItineraireGarde.ecris(d, T0 - 13 * 3_600_000L)
        val b = banc(memoire = m, voiture = { true })
        va(b, 0.0)
        advanceTimeBy(3_000); runCurrent()
        assertNull(b.etat.itineraires.destination.value)
        assertEquals(0, b.geo.nombre("route"))
    }

    /** L'abscisse (m) d'une position du trajet factice tout droit vers le nord, depuis son début. */
    private fun abscisse(i: Double) = work.igor.commun.explorer.guidage.Geodesie.distance(ici, PointGeo(GeoFacticeGuidage.LAT0 + i * GeoFacticeGuidage.PAS, GeoFacticeGuidage.LON))

    @Test fun `guidance - the whole route drawn once, pale under turquoise, the turquoise trimmed exactly under the arrow at each position`() = runTest {
        val b = banc()
        versPontoise(b)
        b.etat.itineraires.partir(); runCurrent()
        advanceTimeBy(1_500); runCurrent()
        val route = b.carte.lignes[Couche.ITINERAIRE]!!.single()
        val pale = b.carte.lignes[Couche.ITINERAIRES_AUTRES]!!.single()
        // La route entière en bleu, et dessous la même, entière, pâlie.
        assertEquals(31, route.points.size)
        assertEquals(route.points, pale.points)
        assertEquals("#8BEBFA", route.couleur)
        assertEquals("#3A7298", pale.couleur)
        val dessins = b.carte.journal.count { it.startsWith("lignes ITINERAIRE ") || it.startsWith("lignes ITINERAIRES_AUTRES ") }
        val r = work.igor.commun.explorer.guidage.RognageTrace(route.points)
        // Des pas de 15 m, chaque seconde (54 km/h) : l'ancien seuil de 15 m n'aurait rien redécoupé.
        var i = 3.0
        repeat(12) {
            advanceTimeBy(1_000); va(b, i, kmh = 54.0)
            // Aucun bleu derrière la flèche : rognée exactement à son abscisse, en fraction de Mercator.
            assertEquals("à ${"%.2f".format(i)} pas", abscisse(i), b.carte.avancees[Couche.ITINERAIRE]!!, 0.5)
            assertEquals(r.fraction(abscisse(i)), b.carte.fraction(Couche.ITINERAIRE), 1e-6)
            i += 15.0 / (GeoFacticeGuidage.PAS * 111_195.0)
        }
        // Et rien n'a été redessiné : une seule propriété a changé à chaque position.
        assertEquals(dessins, b.carte.journal.count { it.startsWith("lignes ITINERAIRE ") || it.startsWith("lignes ITINERAIRES_AUTRES ") })
        assertEquals(12, b.carte.journalAvance.count { it.second != null && it.second!! > 200 })
        // L'arrêt efface tout : la route et son rognage.
        b.etat.itineraires.arreter(); runCurrent()
        assertTrue(b.carte.lignes[Couche.ITINERAIRE]!!.isEmpty())
        assertTrue(b.carte.avancees.isEmpty())
    }

    /**
     * Le défaut du 11 décembre 2026 : arrêtée, la flèche suivait le bruit du GPS (rue d'à côté, demi-tour) et le tracé
     * pâli reculait avec elle. Arrêtée, la flèche est tenue où elle s'est arrêtée, et le rognage ne bouge plus.
     */
    @Test fun `guidance - stopped, the arrow and the trim stay where the car stopped despite the GPS noise`() = runTest {
        val b = banc()
        versPontoise(b)
        b.etat.itineraires.partir(); runCurrent()
        // On roule à 54 km/h jusqu'à 2 pas (200 m), puis arrêt.
        var i = 0.0
        while (i < 2.0) { advanceTimeBy(1_000); i += 15.0 / (GeoFacticeGuidage.PAS * 111_195.0); va(b, i, kmh = 54.0) }
        advanceTimeBy(1_000); va(b, i, kmh = 0.0)
        val tenue = b.carte.positionCalee!!
        val rogne = b.carte.avancees[Couche.ITINERAIRE]!!
        val hasard = kotlin.random.Random(11)
        repeat(30) {
            advanceTimeBy(1_000)
            // 15 m de bruit (un pas vaut 100 m), dont 15 m en arrière, le cap au hasard.
            b.carte.recoit(PositionCarte(PointGeo(GeoFacticeGuidage.LAT0 + i * GeoFacticeGuidage.PAS + hasard.nextDouble(-0.000135, 0.000135),
                GeoFacticeGuidage.LON + hasard.nextDouble(-0.0002, 0.0002)), hasard.nextDouble(0.0, 360.0), 0.4, 15.0, T0 + testScheduler.currentTime))
            runCurrent()
            val vu = b.carte.positionCalee!!
            assertEquals(0.0, work.igor.commun.explorer.guidage.Geodesie.distance(vu.point, tenue.point), 0.5)
            assertEquals(0.0, work.igor.commun.explorer.guidage.Geodesie.ecart(vu.cap!!, 0.0), 1.0)
            assertEquals(rogne, b.carte.avancees[Couche.ITINERAIRE]!!, 0.5)
        }
        assertTrue(b.etat.guidage.actif.value)
    }

    @Test fun `guidance - a new route draws everything again, entire, the trim back to its start`() = runTest {
        val b = banc()
        versPontoise(b)
        b.etat.itineraires.partir(); runCurrent()
        advanceTimeBy(9_000); va(b, 4.0); runCurrent()
        assertEquals(abscisse(4.0), b.carte.avancees[Couche.ITINERAIRE]!!, 0.5)
        val avant = b.geo.nombre("route")
        repeat(6) { k ->
            b.carte.recoit(PositionCarte(PointGeo(GeoFacticeGuidage.LAT0 + 0.001 * k, GeoFacticeGuidage.LON + 0.004), 90.0, 14.0, 5.0, T0 + testScheduler.currentTime))
            advanceTimeBy(1_000); runCurrent()
        }
        assertEquals(avant + 1, b.geo.nombre("route"))
        // Hors de l'itinéraire, le rognage n'a pas bougé (pas de bleu revenu jusqu'au début) ; le nouvel itinéraire
        // part de la voiture : redessiné entier, rogné à son début.
        assertEquals(0.0, b.carte.journalAvance.last().second!!, 1e-9)
        assertEquals(abscisse(4.0), b.carte.journalAvance.mapNotNull { it.second }.last { it > 0 }, 0.5)
    }

    @Test fun `choosing a route - nothing trimmed, the preview unchanged`() = runTest {
        val b = banc()
        versPontoise(b)
        assertTrue(b.carte.journalAvance.isEmpty())
        assertEquals(0.0, b.carte.fraction(Couche.ITINERAIRE), 0.0)
        assertEquals(31, b.carte.lignes[Couche.ITINERAIRE]!!.single().points.size)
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

    @Test fun `without a gesture the first choice leaves after 10 s, counted down on screen`() = runTest {
        val b = banc()
        versPontoise(b)
        val it = b.etat.itineraires
        assertEquals(10, it.departDans.value)
        // Le cadre des choix coupe le suivi, l'état le sait (sinon le départ ne pouvait pas le rallumer).
        assertFalse(b.etat.carte.suivi.value)
        advanceTimeBy(4_000); runCurrent()
        assertEquals(6, it.departDans.value)
        advanceTimeBy(5_500); runCurrent()
        assertFalse(b.etat.guidage.actif.value)
        assertEquals(1, it.departDans.value)
        advanceTimeBy(600); runCurrent()
        assertTrue(b.etat.guidage.actif.value)
        assertNull(it.departDans.value)
        // Le mode guidage tout seul : la flèche, suivie de derrière, dans le sens de la route, en 3D.
        assertTrue(b.carte.fleche)
        assertTrue(b.carte.suivi)
        assertEquals(Orientation.ROUTE, b.carte.orientation)
        assertEquals(true, b.carte.vue3d)
        assertTrue(b.etat.carte.en3d.value)
        advanceTimeBy(1_500); runCurrent()
        val ecrit = b.geo.appels.last { a -> a.first == "car_set" }.second
        assertEquals("destination", ecrit["what"]!!.jsonPrimitive.content)
        assertTrue(ecrit["value"]!!.jsonPrimitive.content.endsWith(";Pontoise"))
    }

    @Test fun `a choice touched restarts the countdown and leaves with that choice`() = runTest {
        val b = banc()
        versPontoise(b)
        val it = b.etat.itineraires
        advanceTimeBy(6_000); runCurrent()
        it.choisis(1); runCurrent()
        assertEquals(10, it.departDans.value)
        advanceTimeBy(9_000); runCurrent()
        assertFalse(b.etat.guidage.actif.value)
        advanceTimeBy(1_100); runCurrent()
        assertTrue(b.etat.guidage.actif.value)
        va(b, 0.0)
        // « Le plus court » (400 s dans le faux service, 300 s pour le plus rapide).
        assertEquals(400.0, b.etat.guidage.restant.value!!.secondes, 30.0)
    }

    @Test fun `wait stops the countdown, cancel clears the choice and the map`() = runTest {
        val b = banc()
        versPontoise(b)
        val it = b.etat.itineraires
        it.attends(); runCurrent()
        assertNull(it.departDans.value)
        advanceTimeBy(30_000); runCurrent()
        assertFalse(b.etat.guidage.actif.value)
        assertEquals(2, it.choix.value.size)
        // « Partir » reste possible.
        it.annuler(); runCurrent()
        assertNull(it.destination.value)
        assertTrue(it.choix.value.isEmpty())
        assertTrue(b.carte.lignes[Couche.ITINERAIRE]!!.isEmpty())
        assertTrue(b.carte.lignes[Couche.ITINERAIRES_AUTRES]!!.isEmpty())
        assertTrue(b.carte.points[Couche.DESTINATION]!!.isEmpty())
        advanceTimeBy(30_000); runCurrent()
        assertFalse(b.etat.guidage.actif.value)
        // Rien n'a été écrit côté site : le trajet n'était pas parti.
        assertEquals(0, b.geo.nombre("car_set"))
    }

    @Test fun `back - the choice goes back to the place then to the free map, guidance asks before stopping`() = runTest {
        val b = banc()
        val e = b.etat
        e.panneaux.ouvre(Panneau.LIEU)
        versPontoise(b)
        assertEquals(Panneau.ITINERAIRES, e.panneaux.ouvert.value)
        assertTrue(e.retour()); runCurrent()
        assertEquals(Panneau.LIEU, e.panneaux.ouvert.value)
        assertNull(e.itineraires.destination.value)
        assertTrue(b.carte.lignes[Couche.ITINERAIRE]!!.isEmpty())
        advanceTimeBy(20_000); runCurrent()
        assertFalse(e.guidage.actif.value)
        assertTrue(e.retour())
        assertNull(e.panneaux.ouvert.value)
        assertFalse("carte libre : Retour quitte Explorer", e.retour())

        versPontoise(b)
        e.itineraires.partir(); runCurrent()
        assertTrue(e.guidage.actif.value)
        assertTrue(e.retour())
        assertTrue(e.guidage.confirmeArret.value)
        assertTrue("toujours en guidage tant que ce n'est pas confirmé", e.guidage.actif.value)
        assertTrue(e.retour())
        assertFalse(e.guidage.confirmeArret.value)
        assertTrue(e.guidage.actif.value)
        assertTrue(e.retour())
        e.arreteLeGuidage(); runCurrent()
        advanceTimeBy(1_500); runCurrent()
        assertFalse(e.guidage.confirmeArret.value)
        assertFalse(e.guidage.actif.value)
        assertFalse(b.carte.fleche)
        // Comme le bouton Arrêter : la destination effacée côté site.
        assertEquals("", b.geo.appels.last { a -> a.first == "car_set" }.second["value"]!!.jsonPrimitive.content)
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
        assertEquals("tourner-droite", bandeau.picto)
        assertEquals("450 m", bandeau.distance)
        // Croquis 176 : la distance exacte et la vitesse suivent, pour que le bandeau décompte au mètre.
        val vive = b.etat.guidage.distance.value!!
        assertEquals(bandeau.cle, vive.cle)
        assertEquals(450.0, vive.metres, 25.0)
        assertEquals(b.etat.guidage.vitesseKmh.value!! / 3.6, vive.vitesse!!, 0.2)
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
        // La barre du trajet (croquis 93) : le trajet entier, avec ses radars ; les prix d'une station demandés à car_fuel (1 km).
        val vt = b.etat.guidage.vignettes
        assertTrue(vt.trajet.value.toString(), vt.trajet.value!!.trame.devant.any { p -> p.t == work.igor.commun.guidage.SortePoint.Radar })
        val prix = vt.prix!!.invoke(work.igor.commun.guidage.frise.DemandePrix("f|Relais", 48.802, 2.30))!!
        assertEquals(1.719, prix.first().prix["gazole"]!!, 1e-9)
        assertEquals(1, b.geo.appels.last { a -> a.first == "car_fuel" }.second["radius_km"]!!.jsonPrimitive.content.toInt())

        b.etat.itineraires.arreter(); runCurrent()
        advanceTimeBy(1_500); runCurrent()
        assertFalse(b.etat.guidage.actif.value)
        assertNull("plus de guidage : ni pastille ni vignette", b.etat.guidage.vignettes.trajet.value)
        assertFalse(b.carte.fleche)
        assertTrue(b.carte.lignes[Couche.ITINERAIRE]!!.isEmpty())
        assertEquals("", b.geo.appels.last { a -> a.first == "car_set" }.second["value"]!!.jsonPrimitive.content)
    }

    @Test fun `croquis 247 - les alertes et les aires de la route - sur la carte, dites une fois, retirees a la fin`() = runTest {
        val b = banc()
        fun lat(i: Double) = GeoFacticeGuidage.LAT0 + i * GeoFacticeGuidage.PAS
        b.geo.repond["route_alertes"] = """{"ok":true,"alertes":[{"id":"a1","sorte":"accident","texte":"Accident","detail":"voie de droite fermée","m":2000,"long":200,"retard_s":840,"lat":${lat(20.0)},"lon":${GeoFacticeGuidage.LON},"routes":[],"signale_ms":null,"boite":[2.29,48.81,2.31,48.82]},
            {"id":"a2","sorte":"travaux","texte":"Travaux","detail":null,"m":300,"long":0,"retard_s":0,"lat":${lat(3.0)},"lon":${GeoFacticeGuidage.LON},"routes":[],"signale_ms":null,"boite":[2.29,48.80,2.31,48.81]}]}"""
        b.geo.repond["route_aires"] = """{"ok":true,"aires":[{"nom":"Aire des Tilleuls","lat":${lat(25.0)},"lon":2.301,"m":2500,"services":true,"restos":2,"cafe":"h24","toilettes":true,"gazole":1.789}]}"""
        versPontoise(b); b.etat.itineraires.partir(); runCurrent()
        for (k in 1..3) { advanceTimeBy(1_100); runCurrent(); va(b, k * 0.5) }
        val jetons = b.carte.points[Couche.ALERTES_TRAJET]!!
        assertEquals(listOf("Travaux" to "", "Accident" to "+14 min", "Aire des Tilleuls" to "1,789 €"), jetons.map { it.titre to it.jeton!!.mot })
        assertTrue("rien n'est dit de loin, ni pour des travaux", b.dit.none { "Accident" in it || "Travaux" in it })
        for (k in 12..18) { advanceTimeBy(1_100); runCurrent(); va(b, k.toDouble()) }
        assertEquals(1, b.dit.count { it.startsWith("Accident dans") && "voie de droite fermée" in it })
        assertEquals("une seule lecture en moins de 2 min", 1, b.geo.nombre("route_alertes"))
        b.etat.itineraires.arreter(); runCurrent()
        assertTrue(b.carte.points[Couche.ALERTES_TRAJET]!!.isEmpty())
    }

    @Test fun `contourner - une coupure garde le choix, une route qui traverse quand meme la zone l'abandonne`() = runTest {
        val b = banc()
        fun lat(i: Double) = GeoFacticeGuidage.LAT0 + i * GeoFacticeGuidage.PAS
        val boite = "[${GeoFacticeGuidage.LON - 0.001},${lat(19.0)},${GeoFacticeGuidage.LON + 0.001},${lat(21.0)}]"
        b.geo.repond["route_alertes"] = """{"ok":true,"alertes":[{"id":"a1","sorte":"accident","texte":"Accident","m":2000,"long":0,"retard_s":840,"lat":${lat(20.0)},"lon":${GeoFacticeGuidage.LON},"signale_ms":null,"boite":$boite}]}"""
        versPontoise(b); b.etat.itineraires.partir(); runCurrent()
        for (k in 1..3) { advanceTimeBy(1_100); runCurrent(); va(b, k * 0.5) }
        fun routes() = b.geo.appels.filter { it.first == "route" }.map { it.second["avoid"] != null }
        val avant = routes().size
        b.geo.routeRefus = GeoException(0, "coupure")
        assertTrue(b.publication.contourne("a1")); runCurrent()
        assertEquals("une seule demande, avec la zone", listOf(true), routes().drop(avant))
        b.geo.routeRefus = null
        // Le service répond une route tout droit, à travers la zone : redemandée sans elle, puis le choix est oublié.
        assertTrue(b.publication.contourne("a1")); runCurrent()
        assertEquals(listOf(true, true, false), routes().drop(avant))
    }

    @Test fun `every radar of the route is on the map in its own layer, the nearest ahead on top, the incidents untouched`() = runTest {
        val b = banc()
        // 80 radars le long du trajet (route_along) : plus que les 30 et 60 d'avant ; et deux autour (car_cameras), un seul sur la route.
        val cams = (0 until 80).joinToString(",") { k -> """{"lat":${GeoFacticeGuidage.LAT0 + (1 + k * 0.35) * GeoFacticeGuidage.PAS},"lon":${GeoFacticeGuidage.LON},"what":"Radar fixe","along_m":${100 + k * 35}}""" }
        b.geo.repond["route_along"] = """{"ok":true,"cameras":[$cams],"fuel":[]}"""
        b.geo.repond["car_cameras"] = """{"ok":true,"cameras":[{"id":"fr1","lat":${GeoFacticeGuidage.LAT0 + 29.5 * GeoFacticeGuidage.PAS},"lon":${GeoFacticeGuidage.LON + 0.0001},"what":"Feu rouge","kind":"feux"},
            {"id":"fr2","lat":${GeoFacticeGuidage.LAT0 + 10 * GeoFacticeGuidage.PAS},"lon":${GeoFacticeGuidage.LON + 0.01},"what":"Radar fixe"}]}"""
        versPontoise(b)
        // Le choix : déjà tous ceux du chemin, dans leur couche.
        assertEquals(80, b.carte.points[Couche.RADARS]!!.size)
        assertNull(b.carte.points[Couche.ALERTES])
        b.etat.itineraires.partir(); runCurrent()
        advanceTimeBy(1_500); runCurrent()
        va(b, 0.5)
        advanceTimeBy(1_100); runCurrent()
        va(b, 1.5)
        val vus = b.carte.points[Couche.RADARS]!!
        // Tous ceux du trajet, et celui d'autour qui est dessus ; pas celui d'une autre route.
        assertEquals(81, vus.size)
        assertTrue(vus.any { it.id == "fr1" })
        assertTrue(vus.none { it.id == "fr2" })
        // Le plus proche devant d'abord, avec la plus haute priorité ; les couches des incidents jamais touchées.
        assertEquals(vus.maxBy { it.priorite!! }, vus.first())
        assertNull(b.carte.points[Couche.ALERTES])
        assertNull(b.carte.lignes[Couche.ALERTES])
        // On avance : le radar passé laisse la première place au suivant.
        val premier = vus.first().id
        repeat(3) { k -> advanceTimeBy(1_100); runCurrent(); va(b, 2.5 + k) }
        assertTrue(b.carte.points[Couche.RADARS]!!.first().id != premier)
        assertEquals(81, b.carte.points[Couche.RADARS]!!.size)

        b.etat.itineraires.arreter(); runCurrent()
        assertTrue(b.carte.points[Couche.RADARS]!!.isEmpty())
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

    /** La voix coupée (31 décembre 2026) : un bip au radar en excès de vitesse, une fois ; aucun à la bonne vitesse, ni quand la voix parle. */
    @Test fun `voix coupee - un bip au radar en exces de vitesse`() = runTest {
        for ((mode, kmh, attendu) in listOf(Triple(ModeVoix.MUET, 70.0, 1), Triple(ModeVoix.MUET, 50.0, 0), Triple(ModeVoix.TOUT, 70.0, 0))) {
            var bips = 0
            val dit = mutableListOf<String>()
            val b = banc(parleur = object : Parleur { override fun dis(texte: String) { dit += texte }; override fun bip() { bips++ } })
            b.etat.voix.choisis(mode)
            versPontoise(b)
            b.etat.itineraires.partir(); runCurrent()
            advanceTimeBy(1_500); runCurrent()
            for (i in 0..3) { va(b, 16.0 + i, kmh = kmh); advanceTimeBy(1_000); runCurrent() }
            assertEquals("$mode à $kmh", attendu, bips)
            if (mode == ModeVoix.MUET) assertTrue(dit.toString(), dit.isEmpty())
        }
    }

    /**
     * Une étape au bout de la route que l'on reprend pour finir (31 décembre 2026) : le chemin vers l'étape reste violet
     * par-dessus la suite, son drapeau devant celui de la destination, et rien ne se recalcule en passant la destination.
     */
    @Test fun `la route de l'etape reprise dans l'autre sens - l'etape reste visible, sans recalcul`() = runTest {
        val b = banc()
        val pts = ((0..30) + (29 downTo 10)).joinToString(",") { "[${GeoFacticeGuidage.LON},${GeoFacticeGuidage.LAT0 + it * GeoFacticeGuidage.PAS}]" }
        b.geo.routeRepond = """{"enabled":true,"ok":true,"source":"tomtom","routes":[{"coords":[$pts],"distance":5000,"duration":500,"mode":"car","steps":[],"legs":[{"distance":3000,"duration":300},{"distance":2000,"duration":200}]}]}"""
        va(b, 0.0)
        b.etat.itineraires.allerVers(point(10.0), "La Halle"); runCurrent()
        b.etat.itineraires.ajouteEtape(point(30.0), "Le Moulin"); runCurrent()
        val violet = work.igor.commun.explorer.guidage.CouleursTrajet.Teintes.SOMBRES.etape
        b.etat.itineraires.partir(); runCurrent()
        advanceTimeBy(1_500); runCurrent()
        val haut = b.carte.lignes[Couche.ITINERAIRE]!!.single()
        assertEquals(31, haut.points.size, 1)
        assertEquals(violet, haut.couleur)
        val dessous = b.carte.lignes[Couche.ITINERAIRES_AUTRES]!!
        assertEquals(listOf("parcouru", "route-suite"), dessous.map { it.id })
        assertEquals("#8BEBFA", dessous.last().couleur)
        val drapeaux = b.carte.points[Couche.DESTINATION]!!.associateBy { it.id }
        assertTrue(drapeaux.getValue("etape0").priorite!! > drapeaux.getValue("destination").priorite!!)
        val avant = b.geo.nombre("route")
        for (i in 1..28) { advanceTimeBy(5_000); va(b, i.toDouble()) }
        assertNull(b.etat.guidage.arrivee.value)
        assertEquals(1, b.etat.itineraires.destination.value!!.etapes.size)
        assertEquals(avant, b.geo.nombre("route"))
        // L'étape atteinte : une seule fois, un seul nouvel itinéraire, vers la destination.
        advanceTimeBy(5_000); va(b, 30.0)
        assertTrue(b.etat.itineraires.destination.value!!.etapes.isEmpty())
        assertEquals(avant + 1, b.geo.nombre("route"))
        assertEquals(1, b.dit.count { it.contains("étape") })
    }

    private fun assertEquals(attendu: Int, vu: Int, pres: Int) = assertTrue("$vu au lieu de $attendu", kotlin.math.abs(attendu - vu) <= pres)

    @Test fun `during guidance the map comes back behind the car 8 s after the last finger move`() = runTest {
        val b = banc()
        versPontoise(b)
        b.etat.itineraires.partir(); runCurrent()
        b.etat.carte.basculeVue3d(); runCurrent()   // l'utilisateur passe en 2D…
        b.carte.glisse(CameraCarte(PointGeo(48.81, 2.30), 15.0, 0.0, 0.0)); runCurrent()
        assertFalse(b.etat.carte.suivi.value)
        advanceTimeBy(5_000); runCurrent()
        // … et bouge encore la carte : l'attente repart de ce geste.
        b.carte.glisse(CameraCarte(PointGeo(48.82, 2.30), 15.0, 0.0, 0.0)); runCurrent()
        advanceTimeBy(7_000); runCurrent()
        assertFalse(b.etat.carte.suivi.value)
        b.etat.carte.basculeOrientation(); runCurrent()
        advanceTimeBy(2_000); runCurrent()
        assertTrue(b.etat.carte.suivi.value)
        assertTrue(b.carte.suivi)
        assertEquals(Orientation.ROUTE, b.carte.orientation)
        assertEquals(true, b.carte.vue3d)
    }

    @Test fun `without a route the map moved by the finger is never brought back`() = runTest {
        val b = banc()
        va(b, 0.0)
        b.carte.glisse(); runCurrent()
        repeat(6) { k -> advanceTimeBy(10_000); va(b, k * 0.5) }
        assertFalse(b.etat.carte.suivi.value)
        assertFalse(b.carte.suivi)
        // Le bouton de position recentre.
        b.etat.carte.suivre(); runCurrent()
        assertTrue(b.carte.suivi)
    }

    @Test fun `a frame of results stops the follow - the north button then does not jump back to the position`() = runTest {
        val b = banc()
        va(b, 0.0)
        assertTrue(b.etat.carte.suivi.value)
        b.carte.cadre(listOf(PointGeo(48.9, 2.4), PointGeo(48.95, 2.45))); runCurrent()
        assertFalse(b.etat.carte.suivi.value)
        b.carte.journal.clear()
        b.etat.carte.basculeOrientation(); runCurrent()
        assertFalse(b.carte.journal.toString(), b.carte.journal.contains("suivi true NORD"))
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

    @Test fun `stations during guidance - one source (along the route), kept while a new route waits, the ones passed dropped`() = runTest {
        val b = banc()
        versPontoise(b)
        b.etat.itineraires.partir(); runCurrent()
        advanceTimeBy(1_500); runCurrent()  // route_along, par la boucle
        va(b, 2.0)
        assertEquals(listOf("gazole0"), b.carte.points[Couche.STATIONS]!!.map { it.id })
        // La recherche du panneau pendant le guidage remplit sa liste, pas la carte.
        b.etat.stations.cherche(); runCurrent()
        assertEquals(2, b.etat.stations.lignes.value.size)
        assertEquals(listOf("gazole0"), b.carte.points[Couche.STATIONS]!!.map { it.id })
        // Un nouvel itinéraire dont « ce qui longe » ne répond pas (encore) : les stations restent.
        b.geo.refus["route_along"] = GeoException(502, "La carte (igor-geo) ne répond pas.")
        val avant = b.geo.nombre("route")
        advanceTimeBy(9_000); runCurrent()
        repeat(6) { k ->
            b.carte.recoit(PositionCarte(PointGeo(GeoFacticeGuidage.LAT0 + 0.001 * k, GeoFacticeGuidage.LON + 0.004), 90.0, 14.0, 5.0, T0 + testScheduler.currentTime))
            advanceTimeBy(1_000); runCurrent()
        }
        assertEquals(avant + 1, b.geo.nombre("route"))
        advanceTimeBy(3_000); runCurrent()
        assertEquals(listOf("gazole0"), b.carte.points[Couche.STATIONS]!!.map { it.id })
        // La station passée (à 1 500 m) : elle s'efface avec la position.
        va(b, 20.0)
        advanceTimeBy(1_100); runCurrent()
        va(b, 21.0)
        assertTrue(b.carte.points[Couche.STATIONS]!!.isEmpty())
    }

    private fun TestScope.stations(regle: (GeoFacticeGuidage) -> Unit): String? {
        val b = banc()
        regle(b.geo)
        va(b, 0.0)
        b.etat.stations.cherche(); runCurrent()
        assertTrue(b.etat.stations.lignes.value.isEmpty()); assertFalse(b.etat.stations.enCours.value)
        return b.etat.stations.note.value
    }
    private fun tout(g: GeoFacticeGuidage, x: Exception) { for (s in listOf("car_nearby", "car_fuel", "car_pois")) g.refus[s] = x }

    @Test fun `stations - the proxy refuses the address (404) - the step to run, not a lost network`() = runTest {
        val note = stations { tout(it, GeoException(404, RaisonGeo.PROXY)) }
        assertEquals("Stations indisponibles : Le proxy refuse cette adresse : lancez l'étape 3 de maj-tout.sh (maj-nginx-geo.sh sur le proxy).", note)
        assertFalse(note!!.contains("internet"))
    }

    @Test fun `stations - 401 pairing, 403 role, 502 and 503 igor-geo`() = runTest {
        assertEquals("Stations indisponibles : " + RaisonGeo.APPAIRAGE, stations { tout(it, GeoException(401, RaisonGeo.APPAIRAGE)) })
        assertEquals("Stations indisponibles : " + RaisonGeo.ROLE, stations { tout(it, GeoException(403, RaisonGeo.ROLE)) })
        assertEquals("Stations indisponibles : " + RaisonGeo.GEO_MUET, stations { tout(it, GeoException(502, RaisonGeo.GEO_MUET)) })
        assertEquals("Stations indisponibles : " + RaisonGeo.GEO_ABSENT, stations { tout(it, GeoException(503, RaisonGeo.GEO_ABSENT)) })
    }

    @Test fun `stations - no network only for a real connection error`() = runTest {
        assertEquals("Stations indisponibles : " + RaisonGeo.SANS_RESEAU, stations { tout(it, RaisonGeo.echec(java.net.UnknownHostException("site"))) })
        // Une exception quelconque (réponse illisible…) : jamais « pas de connexion ».
        val autre = stations { tout(it, IllegalStateException("oups")) }!!
        assertFalse(autre, autre.contains("connexion", ignoreCase = true) || autre.contains("internet"))
    }

    @Test fun `stations - igor-geo's own word, a missing key, or simply none around`() = runTest {
        // Les deux services répondent, sans station : le mot d'igor-geo.
        assertEquals("flux des prix injoignable (…timeout)", stations {
            it.repond["car_nearby"] = """{"ok":true,"places":[]}"""; it.repond["car_fuel"] = """{"ok":false,"error":"flux des prix injoignable (…timeout)"}"""
        })
        // Une clé absente, dite par la réponse.
        assertEquals("Une clé manque dans igor-geo pour ce service : à saisir dans Réglages d'Igor.", stations {
            it.repond["car_nearby"] = """{"enabled":false}"""; it.repond["car_fuel"] = """{"ok":true,"stations":[]}"""
        })
        // Un appel refusé, l'autre vide : la raison du refus plutôt que « aucune station ».
        assertEquals(RaisonGeo.PROXY, stations {
            it.refus["car_nearby"] = GeoException(404, RaisonGeo.PROXY); it.repond["car_fuel"] = """{"ok":true,"stations":[]}"""
        })
        // Tout répond, rien autour.
        assertEquals("Aucune station trouvée autour.", stations {
            it.repond["car_nearby"] = """{"ok":true,"places":[]}"""; it.repond["car_fuel"] = """{"ok":true,"stations":[]}"""
        })
    }

    private fun TestScope.itineraire(x: Exception): String? {
        val b = banc()
        b.geo.refus["route"] = x
        versPontoise(b)
        assertTrue(b.etat.itineraires.choix.value.isEmpty()); assertFalse(b.etat.itineraires.enCours.value)
        return b.etat.itineraires.erreur.value
    }

    @Test fun `routes - the same real reasons (proxy, pairing, role, igor-geo, network)`() = runTest {
        assertEquals(RaisonGeo.PROXY, itineraire(GeoException(404, RaisonGeo.PROXY)))
        assertEquals(RaisonGeo.APPAIRAGE, itineraire(GeoException(401, RaisonGeo.APPAIRAGE)))
        assertEquals(RaisonGeo.ROLE, itineraire(GeoException(403, RaisonGeo.ROLE)))
        assertEquals(RaisonGeo.GEO_MUET, itineraire(GeoException(502, RaisonGeo.GEO_MUET)))
        assertEquals(RaisonGeo.GEO_ABSENT, itineraire(GeoException(503, RaisonGeo.GEO_ABSENT)))
        assertEquals(RaisonGeo.SANS_RESEAU, itineraire(RaisonGeo.echec(java.net.ConnectException("refusé"))))
        assertEquals(RaisonGeo.HORS_DELAI, itineraire(java.net.SocketTimeoutException("lent")))
        val autre = itineraire(IllegalStateException("oups"))!!
        assertFalse(autre, autre.contains("connexion", ignoreCase = true) || autre.contains("internet"))
        assertTrue(LectureGuidage.SANS_CLE, LectureGuidage.SANS_CLE.endsWith("à saisir dans Réglages d'Igor."))
    }

    // --- « Essayer la voix » ---
    @Test fun `try the voice - the sentence is said and the panel follows`() = runTest {
        val b = banc()
        assertNull(b.etat.voix.essai.value)
        b.etat.voix.essaie(); runCurrent()
        assertEquals(listOf(EtatVoix.PHRASE), b.dit)
        assertEquals(EssaiVoix.Dit, b.etat.voix.essai.value)
        // En « Alertes » aussi.
        b.etat.voix.choisis(ModeVoix.ALERTES); assertNull(b.etat.voix.essai.value)
        b.etat.voix.essaie(); runCurrent()
        assertEquals(2, b.dit.size)
    }

    @Test fun `try the voice - a voice that cannot speak says why on screen`() = runTest {
        val suites = mutableListOf<(EssaiVoix) -> Unit>()
        val b = banc(parleur = object : Parleur {
            override fun dis(texte: String) {}
            override fun essaie(texte: String, suite: (EssaiVoix) -> Unit) { suites += suite; suite(EssaiVoix.Prepare) }
        })
        b.etat.voix.essaie(); runCurrent()
        assertEquals(EssaiVoix.Prepare, b.etat.voix.essai.value)
        // Le moteur d'Android ne démarre pas (ou le français manque) : la raison arrive plus tard, elle est montrée.
        suites.single()(EssaiVoix.Echec("La voix française n'est pas installée."))
        assertEquals(EssaiVoix.Echec("La voix française n'est pas installée."), b.etat.voix.essai.value)
        // Un nouvel essai qui marche efface la raison.
        b.etat.voix.essaie(); runCurrent()
        suites.last()(EssaiVoix.Parle); assertEquals(EssaiVoix.Parle, b.etat.voix.essai.value)
        suites.last()(EssaiVoix.Dit); assertEquals(EssaiVoix.Dit, b.etat.voix.essai.value)
    }

    @Test fun `try the voice - muted, or no engine listening - said instead of nothing`() = runTest {
        val b = banc()
        b.etat.voix.choisis(ModeVoix.MUET)
        b.etat.voix.essaie(); runCurrent()
        assertTrue(b.dit.isEmpty())
        assertEquals(EssaiVoix.Echec(EtatVoix.EN_MUET), b.etat.voix.essai.value)
        // Sans moteur du guidage (appareil non appairé) : personne n'écoute, on le dit.
        val seul = ExplorerEtat()
        seul.voix.essaie()
        assertEquals(EssaiVoix.Echec(EtatVoix.SANS_MOTEUR), seul.voix.essai.value)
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

    @Test fun `who speaks (Igor's voice or the phone's) is kept, Igor's voice by default`() = runTest {
        val m = MemoireFactice()
        val b = banc(m)
        assertEquals(work.igor.commun.explorer.guidage.ChoixVoix.IGOR, b.etat.voix.choix.value)
        b.etat.voix.essai.value = EssaiVoix.Dit
        b.etat.voix.choisisVoix(work.igor.commun.explorer.guidage.ChoixVoix.TELEPHONE); runCurrent()
        assertNull(b.etat.voix.essai.value)                                  // ce que l'essai d'avant a dit ne vaut plus
        assertEquals("telephone", m.m["voix_qui"])
        val c = banc(m)
        assertEquals(work.igor.commun.explorer.guidage.ChoixVoix.TELEPHONE, c.etat.voix.choix.value)
        assertNull(c.etat.voix.refus.value)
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

    /** Un trajet tout droit vers le nord, un rond-point à 1 km (index 10), l'arrivée à 3 km. */
    private val ROND_POINT = run {
        val L0 = GeoFacticeGuidage.LAT0; val L = GeoFacticeGuidage.LON; val P = GeoFacticeGuidage.PAS
        val pts = (0..30).joinToString(",") { "[$L,${L0 + it * P}]" }
        """{"enabled":true,"ok":true,"source":"tomtom","routes":[{"coords":[$pts],"distance":3000,"duration":300,"mode":"car",
            "steps":[{"at":1000,"loc":[$L,${L0 + 10 * P}],"maneuver":"ROUNDABOUT_RIGHT","exit":"2","road":"Rue de Pontoise"},
                     {"at":3000,"loc":[$L,${L0 + 30 * P}],"maneuver":"ARRIVE"}],
            "limits":[{"start":0,"end":30,"v":50}]}]}"""
    }

    private fun TestScope.enRouteVersLeRondPoint(): Banc {
        val b = banc()
        b.geo.routeRepond = ROND_POINT
        versPontoise(b)
        b.etat.itineraires.partir(); runCurrent()
        advanceTimeBy(1_500); runCurrent()
        return b
    }

    @Test fun `junction zoom - flat on the roundabout at its threshold, kept when the car radio goes silent, the finger and Recentrer, back after the exit`() = runTest {
        val b = enRouteVersLeRondPoint()
        val c = b.etat.carte
        va(b, 7.0)
        assertNull(c.zoomJonction.value); assertNull(b.etat.guidage.jonction.value)
        advanceTimeBy(1_000); runCurrent()
        va(b, 8.3)
        val z = c.zoomJonction.value!!
        assertEquals(1000.0, z.cle, 15.0)
        assertTrue(z.zoom in 15.0..17.5); assertFalse(z.autoroute)
        // La même fenêtre part dans la trame (PublicationGuidage la lit), et la carte l'a reçue sans quitter le suivi.
        assertEquals(z.cle, b.etat.guidage.jonction.value!!.manoeuvre.a, 0.01)
        assertEquals(z, b.carte.zoomJonction)
        assertTrue(c.suivi.value)
        // L'autoradio écoute, puis se tait : la caméra ne rejoue pas la bascule.
        b.etat.guidage.autoradioEcoute.value = true; runCurrent()
        b.etat.guidage.autoradioEcoute.value = false; runCurrent()
        advanceTimeBy(1_000); runCurrent()
        va(b, 8.8)
        val z2 = c.zoomJonction.value!!
        assertEquals(z.depuis, z2.depuis); assertEquals(z.jonction, z2.jonction); assertTrue(z2.zoom >= z.zoom)
        // Le doigt déplace la carte : « Recentrer » ; le toucher ramène au zoom, qui dure encore.
        b.carte.glisse(); runCurrent()
        assertFalse(c.suivi.value)
        c.suivre(); runCurrent()
        assertTrue(b.carte.suivi); assertNotNull(b.carte.zoomJonction)
        // 40 m après la sortie de l'anneau : retour à la 3D qui suit.
        advanceTimeBy(1_000); runCurrent()
        va(b, 11.0, kmh = 30.0)
        assertNull(c.zoomJonction.value); assertNull(b.carte.zoomJonction); assertNull(b.etat.guidage.jonction.value)
    }

    @Test fun `junction zoom - off the route nothing zooms, the chip and the setting turn it off`() = runTest {
        val b = enRouteVersLeRondPoint()
        val c = b.etat.carte
        va(b, 8.3)
        assertNotNull(c.zoomJonction.value)
        // Hors itinéraire (300 m à l'est) : plus de fenêtre, plus de zoom.
        advanceTimeBy(1_000); runCurrent()
        b.carte.recoit(PositionCarte(PointGeo(GeoFacticeGuidage.LAT0 + 8.5 * GeoFacticeGuidage.PAS, GeoFacticeGuidage.LON + 0.004), 0.0, 13.9, 5.0, T0 + testScheduler.currentTime)); runCurrent()
        assertNull(c.zoomJonction.value); assertNull(b.etat.guidage.jonction.value)
        // De retour : la puce « 2D carrefour » touchée rend la 3D pour cette jonction.
        advanceTimeBy(1_000); runCurrent()
        va(b, 8.5)
        assertNotNull(c.zoomJonction.value)
        c.refuseZoomJonction()
        assertNull(c.zoomJonction.value)
        advanceTimeBy(1_000); runCurrent()
        va(b, 8.8)
        assertNull(c.zoomJonction.value)
        assertNotNull(b.etat.guidage.jonction.value)  // l'autoradio garde sa vue de jonction
        // Le réglage coupé : jamais de zoom, et il est gardé.
        c.zoomCarrefour(false)
        assertFalse(c.reglages.value.zoomCarrefour)
        assertTrue(c.reglages.value.enTexte().contains("carrefour=non"))
    }

    /** En route vers Pontoise, le GPS donne la 3e centaine de mètres à 50 km/h, puis se tait (un tunnel) [silence] ms. */
    private fun TestScope.dansLeTunnel(obd: () -> Double?, silence: Long): Banc {
        val b = banc(obd = obd)
        versPontoise(b)
        b.etat.itineraires.partir(); runCurrent()
        // Une position par seconde à 50 km/h (une voiture ne se téléporte pas : GardeVoiture), jusqu'à 300 m.
        var i = 0.0
        while (i < 3.0) { advanceTimeBy(1_000); i = minOf(3.0, i + 50 / 3.6 / (GeoFacticeGuidage.PAS * 111_195.0)); va(b, i) }
        advanceTimeBy(silence); runCurrent()
        return b
    }

    @Test fun `tunnel - without GPS the arrow keeps going along the route at the OBD speed`() = runTest {
        val b = dansLeTunnel({ 20.0 }, 6_000)
        val p = assertNotNull(b.carte.positionCalee).let { b.carte.positionCalee!! }
        // 300 m, puis 6 s à 20 m/s : vers 420 m, sur la trace (même longitude).
        assertEquals(4.2, (p.point.lat - GeoFacticeGuidage.LAT0) / GeoFacticeGuidage.PAS, 0.25)
        assertEquals(GeoFacticeGuidage.LON, p.point.lon, 1e-6)
        assertEquals(0.0, p.cap!!, 2.0)
        assertNotNull("le repère glisse sur la route", p.ligne)
        assertTrue(b.etat.guidage.actif.value)
    }

    @Test fun `tunnel - without OBD the last GPS speed is kept`() = runTest {
        val b = dansLeTunnel({ null }, 6_000)
        val p = b.carte.positionCalee!!
        // 50 km/h (13,9 m/s) pendant 6 s : vers 383 m.
        assertEquals(3.83, (p.point.lat - GeoFacticeGuidage.LAT0) / GeoFacticeGuidage.PAS, 0.25)
    }

    @Test fun `tunnel - a coarse network position does not pull the arrow back, a GPS fix ends the estimate`() = runTest {
        val b = dansLeTunnel({ 20.0 }, 6_000)
        // Une position réseau à 500 m de précision, en arrière : ignorée.
        b.carte.recoit(PositionCarte(PointGeo(GeoFacticeGuidage.LAT0 + 1 * GeoFacticeGuidage.PAS, GeoFacticeGuidage.LON), null, null, 500.0, T0 + testScheduler.currentTime))
        runCurrent()
        advanceTimeBy(1_000); runCurrent()
        assertTrue((b.carte.positionCalee!!.point.lat - GeoFacticeGuidage.LAT0) / GeoFacticeGuidage.PAS > 4.0)
        // La sortie du tunnel : le GPS reprend, à 500 m (l'estime, en retard, disait environ 450 m).
        va(b, 5.0)
        advanceTimeBy(1_000); runCurrent()
        assertEquals(5.0, (b.carte.positionCalee!!.point.lat - GeoFacticeGuidage.LAT0) / GeoFacticeGuidage.PAS, 0.1)
    }

    @Test fun `tunnel - the estimate reaching the end does not end the guidance nor ask a new route`() = runTest {
        val b = banc(obd = { 20.0 })
        versPontoise(b)
        b.etat.itineraires.partir(); runCurrent()
        advanceTimeBy(1_000); va(b, 27.0)
        advanceTimeBy(1_000); va(b, 28.0)
        val routes = b.geo.nombre("route")
        // 20 s de tunnel à 20 m/s : l'estime atteint la fin (3 km) ; seule une vraie position dit l'arrivée.
        advanceTimeBy(20_000); runCurrent()
        assertTrue(b.etat.guidage.actif.value)
        assertEquals(routes, b.geo.nombre("route"))
    }

    // --- l'ordre « destination » d'Igor (contrat L3 ↔ L6) : le choix prêt, le mode présélectionné, rien ne part seul ---

    @Test fun `a trip asked by Igor opens the choice in its mode, and nothing leaves alone`() = runTest {
        val b = banc()
        va(b, 0.0)
        val it = b.etat.itineraires
        val gare = work.igor.commun.explorer.TrajetDemande("Gare de Pontoise", PointGeo(GeoFacticeGuidage.LAT0 + 30 * GeoFacticeGuidage.PAS, GeoFacticeGuidage.LON), ModeTrajet.VOITURE)
        it.demandeDeDehors(gare); runCurrent()
        assertEquals("Gare de Pontoise", it.destination.value?.nom)
        assertEquals(ModeTrajet.VOITURE, it.mode.value)
        assertEquals(Panneau.ITINERAIRES, b.etat.panneaux.ouvert.value)
        assertEquals(2, it.choix.value.size)
        // Aucun compte à rebours : la personne choisit et part elle-même.
        assertNull(it.departDans.value)
        advanceTimeBy(60_000); runCurrent()
        assertFalse(b.etat.guidage.actif.value)
        assertNull(it.departDans.value)
        assertNull(it.demandeExterieure.value)
        // « Partir » reste à elle.
        it.partir(); runCurrent()
        assertTrue(b.etat.guidage.actif.value)
    }

    @Test fun `the mode asked by Igor is preselected but not kept as the preferred one`() = runTest {
        val memoire = MemoireFactice()
        val b = banc(memoire)
        va(b, 0.0)
        val it = b.etat.itineraires
        it.demandeDeDehors(work.igor.commun.explorer.TrajetDemande("Parc", PointGeo(GeoFacticeGuidage.LAT0 + 30 * GeoFacticeGuidage.PAS, GeoFacticeGuidage.LON), ModeTrajet.VELO))
        runCurrent()
        assertEquals(ModeTrajet.VELO, it.mode.value)
        assertEquals(ModeTrajet.VOITURE, it.prefere.value)
        assertEquals("bicycle", b.geo.appels.last { a -> a.first == "route" }.second["mode"]!!.jsonPrimitive.content)
        // Ensuite, un lieu choisi par la personne retrouve le départ automatique habituel.
        it.allerVers(PointGeo(GeoFacticeGuidage.LAT0 + 30 * GeoFacticeGuidage.PAS, GeoFacticeGuidage.LON), "Pontoise", ModeTrajet.VOITURE); runCurrent()
        assertEquals(10, it.departDans.value)
    }

    @Test fun `a trip asked during a guidance never cuts it`() = runTest {
        val b = banc()
        versPontoise(b)
        b.etat.itineraires.partir(); runCurrent()
        assertTrue(b.etat.guidage.actif.value)
        b.etat.itineraires.demandeDeDehors(work.igor.commun.explorer.TrajetDemande("Ailleurs", PointGeo(GeoFacticeGuidage.LAT0, GeoFacticeGuidage.LON + 0.01), ModeTrajet.A_PIED))
        runCurrent()
        assertTrue(b.etat.guidage.actif.value)
        assertEquals("Pontoise", b.etat.itineraires.destination.value?.nom)
        assertNull(b.etat.itineraires.demandeExterieure.value)
    }

    @Test fun `a trip asked before the engine runs is applied once it starts`() = runTest {
        val etat = ExplorerEtat()
        etat.itineraires.demandeDeDehors(work.igor.commun.explorer.TrajetDemande("Halle", PointGeo(GeoFacticeGuidage.LAT0 + 30 * GeoFacticeGuidage.PAS, GeoFacticeGuidage.LON), ModeTrajet.A_PIED))
        val geo = GeoFacticeGuidage()
        val carte = CarteFactice()
        backgroundScope.launch { LiaisonCarte(etat, carte, horloge = { NUIT }, heureLocale = { 2 }).suis() }
        backgroundScope.launch { Navigation(etat, geo, carte, Parleur { }, MemoireFactice(), horloge = { testScheduler.currentTime + T0 }, heure = { "12:00" }).suis() }
        runCurrent()
        carte.recoit(PositionCarte(ici, 0.0, 0.0, 5.0, T0)); runCurrent()
        assertEquals("Halle", etat.itineraires.destination.value?.nom)
        assertEquals(ModeTrajet.A_PIED, etat.itineraires.mode.value)
        assertNull(etat.itineraires.departDans.value)
    }

    private companion object {
        /** Un instant fixe (le 3 décembre 2026, 18 h UTC). */
        const val T0 = 1_796_320_800_000L
        /** Une nuit fixe pour le soleil de la carte (le 15 janvier 2026, 2 h UTC). */
        const val NUIT = 1_768_442_400_000L
    }
}
