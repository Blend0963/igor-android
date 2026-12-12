package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La recherche d'un genre de lieu dans la zone regardée (12 décembre) : le calcul pur. */
class ZoneRechercheTest {
    private val lyon = PointGeo(45.7640, 4.8357)
    private val pharmacies = ZoneRecherche.deCategorie(Categorie.PHARMACIES)
    private fun ph(id: String, nordM: Double, estM: Double = 0.0, nom: String = "Pharmacie $id") = Lieu(id,
        PointGeo(lyon.lat + nordM / 111_320.0, lyon.lon + estM / (111_320.0 * Math.cos(Math.toRadians(lyon.lat)))), "pharmacy", "pharmacy", nom, 3)

    @Test fun `the radius comes from the view - half its diagonal, bounded`() {
        // Au zoom 15, à plat, sur 400 × 800 dp : 447 dp × 1,64 m ≈ 730 m, sous le minimum : 1 km.
        val r15 = ZoneVisible.rayonM(lyon, 15.0, 0.0, 0.0, 400, 800)
        assertEquals(730.0, r15, 30.0)
        assertEquals(1_000, ZoneRecherche.paliers(r15).first())
        // Au zoom 12 : 5,8 km, gardé tel quel.
        val r12 = ZoneVisible.rayonM(lyon, 12.0, 0.0, 0.0, 400, 800)
        assertEquals(r12.toInt(), ZoneRecherche.paliers(r12).first())
        // De très haut : 20 km au plus.
        assertEquals(listOf(ZoneRecherche.RAYON_MAX), ZoneRecherche.paliers(ZoneVisible.rayonM(lyon, 6.0, 0.0, 0.0, 400, 800)))
    }

    @Test fun `too few results widen the search around the centre, by steps, up to 20 km`() {
        assertEquals(listOf(1_000, 3_000, 9_000, 20_000), ZoneRecherche.paliers(300.0))
        assertEquals(listOf(5_000, 15_000, 20_000), ZoneRecherche.paliers(5_000.0))
        assertEquals(listOf(1_000, 3_000, 9_000, 20_000), ZoneRecherche.paliers(Double.NaN))
    }

    @Test fun `sorted from the user when they are in the zone, else from the centre of the screen`() {
        val vue = ZoneVisible.vue(lyon, 14.0, 0.0, 0.0, 400, 800)
        val dedans = ph("x", -500.0)
        assertEquals(dedans.position, ZoneRecherche.reference(lyon, dedans.position, vue))
        val paris = PointGeo(48.8566, 2.3522)
        assertEquals(lyon, ZoneRecherche.reference(lyon, paris, vue))
        assertEquals(lyon, ZoneRecherche.reference(lyon, null, vue))
        val a = ph("a", 600.0); val b = ph("b", -100.0); val c = ph("c", -800.0)
        assertEquals(listOf("b", "a", "c"), ZoneRecherche.trie(listOf(a, b, c), lyon).map { it.id })
        assertEquals(listOf("c", "b", "a"), ZoneRecherche.trie(listOf(a, b, c), ph("u", -900.0).position).map { it.id })
    }

    @Test fun `the map frames the results only when it does not already show them all, the centre kept`() {
        val vue = ZoneVisible.vue(lyon, 14.0, 0.0, 0.0, 400, 800)
        assertNull(ZoneRecherche.aCadrer(listOf(ph("a", 200.0), ph("b", -300.0)), lyon, vue))
        val loin = ph("loin", 6_000.0)
        val k = ZoneRecherche.aCadrer(listOf(ph("a", 200.0), loin), lyon, vue)!!
        assertTrue(loin.position in k && lyon in k)
        assertNull(ZoneRecherche.aCadrer(emptyList(), lyon, vue))
    }

    @Test fun `sources are merged - only the kind looked for, one pin per place`() {
        val deGeo = listOf(ph("n1", 100.0, nom = "Pharmacie Bellecour"))
        val duFond = listOf(ph("mbx:1", 105.0, nom = "Pharmacie Bellecour"), ph("mbx:2", 400.0),
            Lieu("mbx:3", lyon, "cafe", "cafe", "Le Comptoir", 3))
        val tomtom = listOf(ph("tt:9", 108.0, nom = "PHARMACIE BELLECOUR"), ph("tt:10", 2_000.0, nom = ""))
        val r = ZoneRecherche.reunis(listOf(deGeo, duFond, tomtom), pharmacies)
        assertEquals(listOf("n1", "mbx:2", "tt:10"), r.map { it.id })
    }

    @Test fun `a typed kind word searches the zone, a precise name does not`() {
        assertEquals(Categorie.PHARMACIES, ZoneRecherche.genreDuMot("pharmacie")?.categorie)
        assertEquals(Categorie.PHARMACIES, ZoneRecherche.genreDuMot("  Des Pharmacies ")?.categorie)
        assertEquals(listOf("bakery"), ZoneRecherche.genreDuMot("boulangerie")?.sousClasses)
        assertEquals(listOf("bakery"), ZoneRecherche.genreDuMot("boulangeries")?.sortes)
        assertEquals(Categorie.CARBURANT, ZoneRecherche.genreDuMot("station-service")?.categorie)
        assertEquals(Categorie.CAFES, ZoneRecherche.genreDuMot("cafés")?.categorie)
        assertEquals(Categorie.POINTS_DE_VUE, ZoneRecherche.genreDuMot("point de vue")?.categorie)
        assertNotNull(ZoneRecherche.genreDuMot("hôpitaux"))
        assertNotNull(ZoneRecherche.genreDuMot("bureaux de poste"))
        assertNull(ZoneRecherche.genreDuMot("pharmacie du Centre"))
        assertNull(ZoneRecherche.genreDuMot("12 rue de la Paix"))
        assertNull(ZoneRecherche.genreDuMot("Lyon"))
        assertNull(ZoneRecherche.genreDuMot(""))
    }

    @Test fun `car_pois (TomTom) answers become places of the kind`() {
        val d = ZoneRecherche.demandePois(lyon, 3_000, listOf("pharmacy"))
        assertEquals("3.0", d["radius_km"].toString()); assertEquals("\"pharmacy\"", d["kinds"].toString())
        assertEquals("20.0", ZoneRecherche.demandePois(lyon, 90_000, listOf("pharmacy"))["radius_km"].toString())
        val pois = Json.parseToJsonElement("""{"ok":true,"source":"tomtom","kinds":["pharmacy"],"failed":0,"pois":[
            {"id":"tt123","kind":"pharmacy","lat":45.765,"lon":4.836,"label":"Pharmacie Bellec","brand":""},
            {"id":"tt124","kind":"pharmacy","lat":"x","lon":4.836,"label":"?","brand":""}]}""").jsonObject
        val l = ZoneRecherche.lieuxDePois(pois)!!.single()
        assertEquals("tt:tt123", l.id); assertEquals("pharmacy", l.sousClasse); assertEquals("Pharmacie Bellec", l.nom)
        assertNull(ZoneRecherche.lieuxDePois(Json.parseToJsonElement("""{"ok":false,"error":"pas de clé TomTom"}""").jsonObject))
    }

    @Test fun `framing - a result inside the box but outside the pitched view still moves the map`() {
        val k = ZoneVisible.coins(lyon, 16.0, 0.0, 60.0, 400, 800)
        val v = ZoneVisible.vue(lyon, 16.0, 0.0, 60.0, 400, 800)
        val coin = Lieu("x", PointGeo(v.sud + 1e-6, v.ouest + 1e-6), "pharmacy", "pharmacy", "Coin", 3)
        val devant = Lieu("y", PointGeo(lyon.lat + 100 / 111_320.0, lyon.lon), "pharmacy", "pharmacy", "Devant", 3)
        assertNull(ZoneRecherche.aCadrer(listOf(devant), lyon, k))
        assertNotNull(ZoneRecherche.aCadrer(listOf(devant, coin), lyon, k))
    }

    @Test fun `every typed word and every tile asks igor-geo's box route only for kinds it knows`() {
        val manquants = (ZoneRecherche.genresTapes + Categorie.entries.map { ZoneRecherche.deCategorie(it) })
            .filter { ZoneRecherche.sortesBoite(it).isEmpty() }.map { it.nom }
        assertEquals(emptyList<String>(), manquants)
        val inconnues = ZoneRecherche.genresTapes.flatMap { g -> g.sousClasses.filter { it !in ZoneRecherche.SORTES_BOITE }.map { "${g.nom}:$it" } }
        assertEquals(emptyList<String>(), inconnues)
        assertTrue(Categorie.entries.all { ZoneRecherche.sortesBoite(ZoneRecherche.deCategorie(it)).size <= 40 })
    }
}
