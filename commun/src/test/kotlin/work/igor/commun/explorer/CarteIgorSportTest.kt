package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.montre.Categorie
import work.igor.commun.montre.CollectionSommets
import work.igor.commun.montre.ObjetCasier
import work.igor.commun.montre.Palier
import work.igor.commun.montre.PlaceCasier
import work.igor.commun.montre.SommetAtteint
import work.igor.commun.montre.Territoire
import work.igor.connect.contrat.Temps
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.time.ZonedDateTime

class CarteIgorSportTest {
    private val zone = ZoneId.of("Europe/Paris")
    private fun h(heure: Int) = ZonedDateTime.of(2026, 12, 19, heure, 0, 0, 0, zone).toInstant().toEpochMilli()

    @Test fun `departures are read, a bad one is dropped`() {
        val j = Json.parseToJsonElement("""{"ok":true,"sorties":[
            {"id":"osm-r12","nom":"Les Crêtes","distance_km":14.2,"montee_m":1120,"boucle":false,"complet":true,"depart":[45.1,5.8],"eloignement_km":4.2,"temps_min":125,"source":"osm"},
            {"id":"../x","nom":"Faux","distance_km":3,"depart":[45,5]},
            {"id":"osm-r13","nom":"Sans départ","distance_km":3}]}""")
        val d = CarteSport.departs(j, SportCourse.TRAIL)
        assertEquals(1, d.size)
        assertEquals("Les Crêtes", d[0].nom); assertEquals(1120.0, d[0].monteeM!!, 0.0); assertEquals(125, d[0].tempsMin)
        assertEquals(Difficulte.DIFFICILE, Difficulte.de(d[0].distanceKm, d[0].monteeM)); assertEquals(Difficulte.MOYEN, Difficulte.de(9.4, 320.0))
        assertEquals(Difficulte.FACILE, Difficulte.de(5.0, null)); assertEquals(Difficulte.DIFFICILE, Difficulte.de(20.0, 1500.0))
    }

    @Test fun `the course sheet and the mountain places are read`() {
        val f = CarteSport.fiche(Json.parseToJsonElement("""{"ok":true,"id":"osm-r12","nom":"Les Crêtes","points":[[45.0,5.0],[45.01,5.0]],
            "profil":[1000,null,1200],"montee_m":200,"descente_m":0,"point_haut_m":1200.4,"abris":[{"nom":"Refuge","sorte":"refuge","lat":45.005,"lon":5.0,"distance_m":40}],
            "gpx":true,"complet":true,"credits":["© OpenStreetMap"]}"""))!!
        assertEquals(2, f.points.size); assertEquals(listOf(1000.0, null, 1200.0), f.profil); assertEquals(1200, f.pointHautM); assertEquals(1, f.abris.size)
        val l = CarteSport.lieux(Json.parseToJsonElement("""{"ok":true,"lieux":[{"id":"n1","sorte":"sommet","nom":"Pointe Noire","alt":2740,"lat":45.01,"lon":5.0},{"id":"n2","sorte":"autre","lat":1,"lon":1}]}"""))
        assertEquals(1, l.size); assertEquals(SorteMontagne.SOMMET, l[0].sorte)
        assertEquals("4.8000,44.8000,5.2000,45.2000", CarteSport.boite(PointGeo(45.0, 5.0)))
    }

    @Test fun `the ideal window is the longest dry run of today from now`() {
        fun t(heure: Int, pluie: Int, code: Int = 1) = Temps(h(heure), 5.0, code, pluieProba = pluie)
        val heures = listOf(t(9, 10), t(10, 10), t(11, 80), t(14, 5), t(15, 5), t(16, 0, 2), t(17, 60), t(18, 0, 61))
        assertEquals(Fenetre(14, 17), CarteSport.fenetre(heures, h(9), zone))
        assertEquals("14–17 h", Fenetre(14, 17).texte())
        assertNull(CarteSport.fenetre(heures, h(17), zone))
    }

    @Test fun `the invitation only when weather, energy and agenda allow`() {
        val d = DepartCourse("osm-r1", "Les Crêtes", SportCourse.TRAIL, 14.2, 1120.0, false, true, PointGeo(45.0, 5.0), 4.2, 125, null, "osm")
        assertEquals("Ciel sans pluie de 14 h à 16 h, Body Battery 78. Les Crêtes vous attend, à 4,2 km.", CarteSport.invitation(Fenetre(14, 16), 78, emptyList(), d))
        assertNull(CarteSport.invitation(Fenetre(14, 16), 40, emptyList(), d))
        assertNull(CarteSport.invitation(Fenetre(14, 16), 78, listOf(15 to 16), d))
        assertNull(CarteSport.invitation(null, 78, emptyList(), d))
    }

    @Test fun `to unlock and advised gear`() {
        val trace = (0..20).map { PointGeo(45.0 + it * 0.0005, 5.0) }
        val pointe = LieuMontagne("n1", SorteMontagne.SOMMET, "Pointe Noire", 2740, PointGeo(45.01, 5.0002))
        val deja = LieuMontagne("n2", SorteMontagne.SOMMET, "Le Bec", 2080, PointGeo(45.005, 5.0))
        val loin = LieuMontagne("n3", SorteMontagne.SOMMET, "Loin", 2000, PointGeo(45.2, 5.2))
        val c = CollectionSommets(listOf(SommetAtteint("n2", "Le Bec", 2080, PointGeo(45.005, 5.0), "s", 0L)), 1, 1, 0, false)
        val t = Territoire(20, 150, 0.001, 0.001, 100, 0, 0.0, emptyList(), false)
        val a = CarteSport.aDebloquer(trace, listOf(pointe, deja, loin), c, t)
        assertEquals(listOf(pointe), a.sommets)
        assertTrue(a.territoirePct!! > 5)
        val chaussures = ObjetCasier("a", "Speedgoat 5", "Hoka", PlaceCasier.PIEDS, Categorie.Course, false, 650.0, 0.0, 40, null, Palier.EPIQUE)
        val k = CarteSport.conseils(SportCourse.TRAIL, listOf(chaussures))
        assertEquals(chaussures, k.first { it.place == PlaceCasier.PIEDS }.objet)
        assertNull(k.first { it.place == PlaceCasier.SAC }.objet)
    }

    @Test fun `busy hours of today come from the agenda, whole days left out`() {
        fun o(id: String, d: Long, f: Long, j: Boolean = false) = work.igor.commun.coeur.OccurrenceAgenda(id, id, "c", id, d, f, j)
        val occ = AgendaSport.occupe(listOf(
            o("rdv", h(14) + 30 * 60_000, h(15) + 15 * 60_000),
            o("ferie", h(0), h(23), j = true),
            o("demain", h(14) + 86_400_000, h(15) + 86_400_000),
        ), h(9), zone)
        assertEquals(listOf(14 to 16), occ)
    }

    @Test fun `the camera stands at the foot and looks at the summit`() {
        val pied = PointGeo(45.0, 6.0)
        val c = VueDuPied.course(listOf(pied, PointGeo(45.01, 6.0), PointGeo(45.005, 6.0)), listOf(800.0, 1500.0, 1200.0))!!
        assertEquals(0.0, c.cap, 1.0) // plein nord, vers le point le plus haut
        assertEquals(45.0035, c.centre.lat, 1e-6)
        assertEquals(72.0, c.inclinaison, 0.0)
        assertTrue(c.zoom in 11.5..16.5)
        val p = VueDuPied.piste(listOf(PointGeo(45.01, 6.0), PointGeo(45.0, 6.0)))!!
        assertEquals(0.0, p.cap, 1.0) // du bas de la piste vers le haut
        assertNull(VueDuPied.camera(pied, PointGeo(45.0001, 6.0)))
    }

    @Test fun `the territory veil is pierced by the explored cells, and the access time is estimated`() {
        val t = Territoire(20, 150, 0.001, 0.002, 100, 2, 2.0, listOf(45_000 to 3_000, 46_000 to 3_000), false)
        val centre = PointGeo(45.0, 6.0)
        assertEquals(4, VoileTerritoire.contour(centre).size)
        val trous = VoileTerritoire.trous(t, centre)
        assertEquals(1, trous.size) // la cellule de 46,0° est hors du voile
        assertEquals(45.0, trous[0][0].lat, 1e-9); assertEquals(6.0, trous[0][0].lon, 1e-9)
        assertEquals(7, accesMin(4.2)); assertEquals(1, accesMin(0.1))
    }

    private class GeoEtat(val corps: String?, val refus: Int? = null) : Geo {
        override val base = "https://igor.example/site/app/geo/"
        val chemins = mutableListOf<String>()
        override suspend fun get(chemin: String, parametres: Map<String, String>): JsonElement {
            chemins += chemin
            refus?.let { throw GeoException(it, "refus $it") }
            return Json.parseToJsonElement(corps!!)
        }
        override suspend fun post(chemin: String, corps: JsonElement): JsonElement = JsonObject(emptyMap())
        override suspend fun appel(service: String, donnees: JsonObject): JsonObject = JsonObject(emptyMap())
        override suspend fun octets(chemin: String, parametres: Map<String, String>): ByteArray? = null
        override fun entetes(methode: String, url: String): Map<String, String>? = null
    }

    @Test fun `l'etat des tuiles de sport est lu, une panne donne null`() = runTest {
        val g = GeoEtat("""{"ok":true,"fabrique":5,"parcours":3,"erreur":null,"tuiles":true}""")
        assertEquals(EtatTuilesSport(true, 5, 3, null), ClientCarteSport(g).etatTuiles())
        assertEquals(listOf("sport/tuiles/etat"), g.chemins)
        assertNull(ClientCarteSport(GeoEtat(null, refus = 503)).etatTuiles())
        assertNull(ClientCarteSport(GeoEtat("""{"ok":false,"error":"x"}""")).etatTuiles())
    }
}
