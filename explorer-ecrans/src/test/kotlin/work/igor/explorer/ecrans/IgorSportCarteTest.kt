package work.igor.explorer.ecrans

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.ClientCarteSport
import work.igor.commun.explorer.Famille
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.LieuMontagne
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.ReglagesCarte
import work.igor.commun.explorer.SorteMontagne
import work.igor.commun.explorer.SportCourse
import work.igor.commun.montre.CollectionSommets
import work.igor.commun.montre.SommetAtteint
import work.igor.explorer.ecrans.carte.CameraCarte
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.CarteSportive
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.PointCarte
import work.igor.explorer.ecrans.etat.DessinSport
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.LiaisonCarte
import work.igor.explorer.ecrans.etat.MoteurIgorSport

private class GeoSport : Geo {
    override val base = "https://exemple.invalid/site/app/geo/"
    val appels = mutableListOf<String>()
    /** Combien de fois « sorties » échoue encore (le site a coupé : igor-geo lisait Overpass). */
    var echecs = 0
    override suspend fun get(chemin: String, parametres: Map<String, String>): JsonElement {
        appels += chemin + parametres.toSortedMap()
        if (chemin == "sorties" && echecs > 0) { echecs--; throw work.igor.commun.explorer.GeoException(502, work.igor.commun.explorer.RaisonGeo.GEO_MUET) }
        return Json.parseToJsonElement(when (chemin) {
            "sorties" -> """{"ok":true,"sorties":[
                {"id":"osm-r12","nom":"Les Crêtes","distance_km":14.2,"montee_m":1120,"depart":[45.1,5.8],"eloignement_km":4.2,"temps_min":125,"source":"osm"},
                {"id":"osm-r13","nom":"Le Lac","distance_km":6,"depart":[45.12,5.81],"eloignement_km":1.5,"source":"osm"}]}"""
            "sommets" -> """{"ok":true,"lieux":[{"id":"n1","sorte":"sommet","nom":"Moucherotte","alt":1901,"lat":45.1,"lon":5.7}]}"""
            "sortie/osm-r12" -> """{"ok":true,"id":"osm-r12","nom":"Les Crêtes","points":[[45.1,5.8],[45.11,5.81],[45.12,5.82]],"profil":[900,1200,1500]}"""
            else -> "{}"
        })
    }
    override suspend fun post(chemin: String, corps: JsonElement): JsonElement = throw UnsupportedOperationException()
    override suspend fun appel(service: String, donnees: JsonObject): JsonObject = throw UnsupportedOperationException()
    override suspend fun octets(chemin: String, parametres: Map<String, String>): ByteArray? = null
    override fun entetes(methode: String, url: String): Map<String, String>? = null
}

@OptIn(ExperimentalCoroutinesApi::class)
class IgorSportCarteTest {
    private fun p(id: String) = PointCarte(id, PointGeo(45.0, 5.0), "#FFFFFF")

    @Test fun `in Sport the city layers are held back, and come back as they were`() {
        val f = CarteFactice()
        val c = CarteSportive(f)
        c.points(Couche.LIEUX, listOf(p("boulangerie")))
        c.points(Couche.DEPARTS, listOf(p("d")))
        c.sport(true)
        assertEquals(emptyList<PointCarte>(), f.points[Couche.LIEUX])
        c.points(Couche.CATEGORIES, listOf(p("pharmacie")))
        assertNull("rien de la ville ne passe en Sport", f.points[Couche.CATEGORIES])
        c.points(Couche.SOMMETS, listOf(p("s")))
        assertEquals(1, f.points[Couche.SOMMETS]?.size)
        c.sport(false)
        assertEquals("boulangerie", f.points[Couche.LIEUX]?.single()?.id)
        assertEquals("pharmacie", f.points[Couche.CATEGORIES]?.single()?.id)
    }

    @Test fun `in Sport every family of the background places is off`() = runTest {
        val e = ExplorerEtat(ReglagesCarte())
        val f = CarteFactice()
        backgroundScope.launch { LiaisonCarte(e, f, horloge = { 0L }, heureLocale = { 13 }).suis() }
        runCurrent()
        assertTrue(f.lieuxDuFond!!.first.isEmpty())
        e.carte.basculeMode(ModeCarte.SPORT); runCurrent()
        assertEquals(Famille.entries.toSet(), f.lieuxDuFond!!.first)
        e.carte.basculeMode(ModeCarte.VILLE); runCurrent()
        assertTrue(f.lieuxDuFond!!.first.isEmpty())
    }

    @Test fun `beacons and medals as on planche B`() {
        val c = ClientCarteSport(GeoSport())
        val d = kotlinx.coroutines.runBlocking { c.departs(PointGeo(45.1, 5.8), SportCourse.TRAIL) }
        assertEquals("LES CRÊTES 14,2 km · D+ 1120 m", DessinSport.etiquette(d[0]))
        assertEquals("›››", DessinSport.chevrons(d[0]))
        val pts = DessinSport.departs(d, d[0])
        assertTrue(pts[0].grand); assertFalse(pts[1].grand)
        assertTrue("les balises de départ sont hexagonales", pts.all { it.hexagone })
        assertEquals("#FF6A2B", pts[0].couleur); assertEquals("course-pied", pts[0].picto)
        val sommet = LieuMontagne("n1", SorteMontagne.SOMMET, "Moucherotte", 1901, PointGeo(45.1, 5.7))
        val col = CollectionSommets(listOf(SommetAtteint("n1", "Moucherotte", 1901, PointGeo(45.1, 5.7), "s", 0)), 1, 1, 0, false)
        assertEquals(DessinSport.OR, DessinSport.lieux(listOf(sommet), col).single().couleur)
        assertEquals(DessinSport.GRIS, DessinSport.lieux(listOf(sommet), null).single().couleur)
        assertEquals("Moucherotte · 1901 m", DessinSport.lieux(listOf(sommet), null).single().titre)
    }

    @Test fun `the Sport engine finds departures where we look, a touch picks a course and draws it, Ville clears all`() = runTest {
        val e = ExplorerEtat(ReglagesCarte())
        val f = CarteFactice()
        val geo = GeoSport()
        backgroundScope.launch { MoteurIgorSport(e, ClientCarteSport(geo), null, f).suis() }
        e.carte.cameraBougee(CameraCarte(PointGeo(45.1, 5.8), 12.0, 0.0, 0.0), parLeDoigt = false)
        runCurrent()
        assertTrue("rien n'est cherché en Ville", geo.appels.none { it.startsWith("sorties") })

        e.carte.basculeMode(ModeCarte.SPORT); runCurrent()
        assertEquals(listOf("Le Lac", "Les Crêtes"), e.sport.departs.value.map { it.nom })
        assertEquals(2, f.points[Couche.DEPARTS]?.size)
        assertEquals(1, f.points[Couche.SOMMETS]?.size)

        // À moins de 3 km : rien de plus n'est demandé.
        val n = geo.appels.count { it.startsWith("sorties") }
        e.carte.cameraBougee(CameraCarte(PointGeo(45.11, 5.8), 12.0, 0.0, 0.0), parLeDoigt = true); runCurrent()
        assertEquals(n, geo.appels.count { it.startsWith("sorties") })

        e.touche(work.igor.explorer.ecrans.etat.Touche.Point(Couche.DEPARTS, "depart:osm-r12")); runCurrent()
        assertEquals("osm-r12", e.sport.choisi.value?.id)
        assertEquals(3, f.lignes[Couche.TRACE_SPORT]?.single()?.points?.size)
        assertTrue(f.lignes[Couche.TRACE_SPORT]!!.single().pointillee)
        // La caméra au pied, tournée vers le point haut du profil (le dernier point), penchée.
        assertEquals(work.igor.commun.explorer.VueDuPied.INCLINAISON, f.pied!!.inclinaison, 0.0)
        assertTrue(f.pied!!.cap in 0.0..90.0)

        assertTrue(e.retour()); assertNull(e.sport.choisi.value)
        e.carte.basculeMode(ModeCarte.VILLE); runCurrent()
        assertEquals(emptyList<PointCarte>(), f.points[Couche.DEPARTS])
        assertEquals(emptyList<PointCarte>(), f.points[Couche.SOMMETS])
    }

    @Test fun `the territory veil is dark, hatched and pierced by the cells already walked`() {
        val t = work.igor.commun.montre.Territoire(20, 150, 0.001, 0.0015, 10, 2, 3.5, listOf(45000 to 3333, 45001 to 3334, 0 to 0), false)
        val z = DessinSport.voile(t, PointGeo(45.0, 5.0))
        assertTrue(z.hachures)
        assertEquals("#0E1726", z.couleur)
        assertEquals(2, z.trous.size)
        assertEquals(4, z.contour.size)
    }

    @Test fun `departures that time out are asked again, and a lasting failure says why`() = runTest {
        val e = ExplorerEtat(ReglagesCarte())
        val geo = GeoSport().apply { echecs = 1 }
        backgroundScope.launch { MoteurIgorSport(e, ClientCarteSport(geo), null, CarteFactice()).suis() }
        e.carte.cameraBougee(CameraCarte(PointGeo(45.1, 5.8), 12.0, 0.0, 0.0), parLeDoigt = false)
        e.carte.basculeMode(ModeCarte.SPORT); runCurrent()
        assertTrue(e.sport.departs.value.isEmpty())
        assertEquals(MoteurIgorSport.CHERCHE_ENCORE, e.sport.avis.value)
        advanceTimeBy(MoteurIgorSport.REESSAI_MS + 1); runCurrent()
        assertEquals(listOf("Le Lac", "Les Crêtes"), e.sport.departs.value.map { it.nom })
        assertNull(e.sport.avis.value)

        val e2 = ExplorerEtat(ReglagesCarte())
        val geo2 = GeoSport().apply { echecs = 99 }
        backgroundScope.launch { MoteurIgorSport(e2, ClientCarteSport(geo2), null, CarteFactice()).suis() }
        e2.carte.cameraBougee(CameraCarte(PointGeo(45.1, 5.8), 12.0, 0.0, 0.0), parLeDoigt = false)
        e2.carte.basculeMode(ModeCarte.SPORT); runCurrent()
        advanceTimeBy(MoteurIgorSport.REESSAI_MS * 3); runCurrent()
        val avis = e2.sport.avis.value!!
        assertTrue(avis, avis.startsWith("Igor n'a pas pu chercher les départs") && avis.contains("igor-geo"))
        assertEquals(1 + MoteurIgorSport.REESSAIS, geo2.appels.count { it.startsWith("sorties") })
    }
}
