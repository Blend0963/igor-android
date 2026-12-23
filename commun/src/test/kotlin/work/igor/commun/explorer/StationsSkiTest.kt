package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Croquis 188 : une station de ski sans encombrement, et la légende. */
class StationsSkiTest {
    private fun st(id: String, alpin: Int, fond: Int, lat: Double = 45.0, lon: Double = 6.0) = StationSki(id, "Val $id", PointGeo(lat, lon), alpin, fond, listOf(PointGeo(lat - 0.1, lon - 0.1), PointGeo(lat + 0.1, lon + 0.1)))
    private fun piste(id: String, nom: String, n: Piste.Niveau, vararg p: PointGeo, sorte: Piste.Sorte = Piste.Sorte.ALPIN) = Piste(id, nom, sorte, n, "", listOf(p.toList()))
    private val a = PointGeo(45.03, 6.0); private val b = PointGeo(45.02, 6.0); private val c = PointGeo(45.01, 6.0)

    @Test fun `la liste se lit, ce qui est illisible est oublie`() {
        val l = StationsSki.lis(Json.parseToJsonElement("""{"ok":true,"pending":true,"stations":[
            {"id":"w1","nom":"Val des Crêtes","lat":45.1,"lon":6.1,"alpin":82,"fond":0,"boite":[6.0,45.0,6.2,45.2]},
            {"id":"x;1","nom":"Faux","lat":45.1,"lon":6.1,"alpin":1,"fond":0,"boite":[6.0,45.0,6.2,45.2]},
            {"id":"w2","nom":"Sans boite","lat":45.1,"lon":6.1,"alpin":1,"fond":0}, 3]}"""))!!
        assertTrue(l.enAttente)
        val s = l.stations.single()
        assertEquals("Val des Crêtes", s.nom); assertEquals(PointGeo(45.0, 6.0), s.boite.first()); assertEquals(PointGeo(45.2, 6.2), s.boite.last())
        assertNull("un igor-geo d'avant : pas de liste", StationsSki.lis(Json.parseToJsonElement("""{"ok":false}""")))
    }

    @Test fun `le mot sous le nom`() {
        assertEquals("82 pistes", StationsSki.sousTitre(st("1", 82, 0)))
        assertEquals("1 piste", StationsSki.sousTitre(st("1", 1, 0)))
        assertEquals("12 pistes · fond", StationsSki.sousTitre(st("1", 12, 3)))
        assertEquals("fond seulement", StationsSki.sousTitre(st("1", 0, 3)))
    }

    @Test fun `les tris - fond, et a moins de deux heures d'ici`() {
        val l = listOf(st("pres", 10, 0, 45.5), st("loin", 10, 2, 48.5), st("fond", 0, 4, 45.4))
        val ici = PointGeo(45.0, 6.0)
        assertEquals(3, StationsSki.montrees(l, fond = false, proche = false, ici = null).size)
        assertEquals(listOf("loin", "fond"), StationsSki.montrees(l, true, false, ici).map { it.id })
        assertEquals(listOf("pres", "fond"), StationsSki.montrees(l, false, true, ici).map { it.id })
        // Sans position, « à moins de 2 h » ne trie rien plutôt que de tout cacher.
        assertEquals(3, StationsSki.montrees(l, false, true, null).size)
    }

    @Test fun `les images - la plus grande d'abord, seulement ce que l'on voit, jamais plus de quarante`() {
        val l = (1..80).map { st("$it", it, 0, 45.0 + it * 0.01) } + st("ailleurs", 500, 0, 48.0)
        val v = StationsSki.enVue(l, sud = 44.0, ouest = 5.0, nord = 46.0, est = 7.0)
        assertEquals(StationsSki.EN_VUE_MAX, v.size); assertTrue(v.any { it.id == "80" }); assertFalse(v.any { it.id == "ailleurs" })
    }

    @Test fun `un massif de petites stations se voit, meme avec beaucoup de grandes ailleurs`() {
        val alpes = (1..90).map { st("a$it", 300 + it, 0, 45.0 + (it % 10) * 0.1, 6.0 + (it / 10) * 0.1) }
        val centre = listOf(st("c1", 40, 0, 45.5, 2.8), st("c2", 12, 0, 45.1, 2.7))
        fun vus(dLon: Double) = StationsSki.enVue(alpes + centre, 41.0, -2.0 + dLon, 51.0, 9.0 + dLon).map { it.id }
        assertTrue("c1" in vus(0.0)); assertTrue("la plus grande des Alpes aussi", "a90" in vus(0.0))
        assertEquals("glisser un peu ne change pas le choix", vus(0.0), vus(0.1))
    }

    @Test fun `la liste gardee sur le telephone se relit pareille`() {
        val l = listOf(st("w1", 82, 3), st("r2", 0, 4, 44.0, 2.5))
        assertEquals(l, StationsSki.lis(Json.parseToJsonElement(StationsSki.ecris(l)))!!.stations)
    }

    @Test fun `une piste coupee en morceaux redevient une seule, du haut vers le bas`() {
        val l = StationsSki.reunit(listOf(piste("w2", "Le Lac", Piste.Niveau.BLEU, b, c), piste("w1", "le lac", Piste.Niveau.BLEU, a, b), piste("w3", "Le Lac", Piste.Niveau.NOIR, a, c),
            piste("w4", "", Piste.Niveau.BLEU, a, b), piste("w5", "", Piste.Niveau.BLEU, b, c),
            piste("r1", "TS", Piste.Niveau.AUCUN, c, a, sorte = Piste.Sorte.REMONTEE), piste("r2", "TS", Piste.Niveau.AUCUN, c, b, sorte = Piste.Sorte.REMONTEE)))
        val lac = l.single { it.id == "w2" }
        assertEquals(listOf(listOf(a, b, c)), lac.traces)
        assertEquals(6, l.size)
        // Les deux morceaux sans nom sont dessinés, pas comptés.
        assertEquals("2 pistes · 2 remontées", StationsSki.resume(l, emptySet()))
        assertEquals("1 piste montrée", StationsSki.resume(l, setOf(Piste.Niveau.BLEU)))
        assertEquals(mapOf(Piste.Niveau.BLEU to 1, Piste.Niveau.NOIR to 1), StationsSki.comptes(l))
    }

    @Test fun `les morceaux sans nom ne comptent que faute de mieux`() {
        val sans = (1..9).map { piste("s$it", "", Piste.Niveau.VERT, a, b) }
        assertEquals("9 pistes", StationsSki.resume(sans, emptySet()))
        assertEquals("presque rien n'est nommé : tout compte", "10 pistes", StationsSki.resume(sans + piste("n", "Le Lac", Piste.Niveau.BLEU, a, b), emptySet()))
        val l = sans.take(2) + listOf("A", "B", "C").map { piste(it, it, Piste.Niveau.ROUGE, a, b) }
        assertEquals("3 pistes", StationsSki.resume(l, emptySet()))
        // Une couleur qui n'a que des morceaux sans nom garde son bouton : on peut toujours la trier.
        assertEquals(mapOf(Piste.Niveau.VERT to 2, Piste.Niveau.ROUGE to 3), StationsSki.comptes(l))
    }

    private fun domaine(filtre: Set<Piste.Niveau>, choisie: String? = null) = Json.parseToJsonElement(StationsSki.domaine(listOf(
        piste("w1", "Rouge", Piste.Niveau.ROUGE, a, b), piste("w2", "Noire", Piste.Niveau.NOIR, a, c), piste("w3", "Fond", Piste.Niveau.BLEU, a, c, sorte = Piste.Sorte.FOND),
        piste("w4", "TS", Piste.Niveau.AUCUN, c, a, sorte = Piste.Sorte.REMONTEE)), filtre, choisie)).jsonObject["features"]!!.jsonArray.map { it.jsonObject }
    private fun JsonObject.p(n: String) = this["properties"]!!.jsonObject[n]?.jsonPrimitive?.content
    private fun List<JsonObject>.ligne(id: String) = first { it.p("id") == id && it["geometry"]!!.jsonObject["type"]!!.jsonPrimitive.content == "LineString" }

    @Test fun `le domaine - chaque piste a sa couleur, la noire cernee de clair, la remontee fine et grise`() {
        val l = domaine(emptySet())
        assertEquals("#D7372F", l.ligne("w1").p("couleur")); assertEquals("4.0", l.ligne("w1").p("largeur")); assertEquals("plein", l.ligne("w1").p("motif"))
        assertEquals(TracesSport.LISERE_NOIRE, l.ligne("w2").p("lisere"))
        assertEquals("points", l.ligne("w3").p("motif"))
        assertEquals("remontee", l.ligne("w4").p("motif")); assertEquals("rgba(236,231,222,0.5)", l.ligne("w4").p("couleur"))
    }

    @Test fun `trie par couleur - les autres pistes sont en gris pale, les noms viennent`() {
        val l = domaine(setOf(Piste.Niveau.ROUGE))
        assertEquals("5.0", l.ligne("w1").p("largeur")); assertEquals("Rouge", l.first { it.p("nomme") == "1" }.p("nom"))
        assertEquals("rgba(150,165,195,0.26)", l.ligne("w2").p("couleur")); assertEquals("2.5", l.ligne("w2").p("largeur")); assertEquals("gris", l.ligne("w2").p("motif"))
        assertEquals(1, l.count { it.p("nomme") == "1" })
    }

    @Test fun `une piste touchee reste seule, avec les remontees`() {
        assertEquals(listOf("w4"), domaine(emptySet(), "w1").map { it.p("id") })
        assertEquals("rgba(236,231,222,0.3)", domaine(emptySet(), "w1").single().p("couleur"))
    }

    @Test fun `les stations de la carte portent leur image, la plus grande passe devant`() {
        val f = Json.parseToJsonElement(StationsSki.epingles(listOf(st("w1", 82, 0)))).jsonObject["features"]!!.jsonArray.single().jsonObject
        assertEquals("w1", f.p("id")); assertEquals("-82", f.p("rang"))
        assertEquals("Val w1" to "82 pistes", StationsSki.imageDe(f.p("image")!!))
        assertNull(StationsSki.imageDe("sport-epingle-ski-0"))
    }

    @Test fun `avec les stations, le filtre Ski ne montre plus aucun depart`() {
        fun vus(ski: Boolean) = StyleDepartsSport.calques(FamilleSport.SKI, emptySet(), null, ski).map { Json.parseToJsonElement(it).jsonObject }
            .filter { it["layout"]?.jsonObject?.get("visibility")?.jsonPrimitive?.content == "visible" }.map { it["id"]!!.jsonPrimitive.content }
        assertTrue("sport-departs" in vus(false))
        assertFalse(vus(true).any { it.startsWith("sport-departs") || it.startsWith("sport-groupes") || it.startsWith("sport-moi") || it == "sport-noms" })
        assertTrue("sport-stations" in vus(true))
        assertEquals(StyleDepartsSport.IDS, StyleDepartsSport.calques(null, emptySet()).map { Json.parseToJsonElement(it).jsonObject["id"]!!.jsonPrimitive.content })
    }

    @Test fun `denivele et pente d'une piste, dans le sens de la descente`() {
        val m = StationsSki.mesure(listOf(2000.0, 1700.0, 1360.0), 2800.0)!!
        assertEquals(640, m.deniveleM); assertEquals(23, m.pentePct)
        // Tracée à l'envers dans OpenStreetMap : on descend quand même.
        assertEquals(m, StationsSki.mesure(listOf(1360.0, 1700.0, 2000.0), 2800.0))
        assertNull(StationsSki.mesure(listOf(1360.0), 2800.0)); assertNull(StationsSki.mesure(listOf(1.0, 2.0), 0.0))
    }

    @Test fun `la legende de chaque sport, telle que la carte dessine`() {
        val ski = LegendeSport.lignes(FamilleSport.SKI)
        assertEquals(listOf("Piste verte", "Piste bleue", "Piste rouge", "Piste noire", "Ski de fond", "Ski de rando", "Remontée"), ski.map { it.nom })
        assertEquals("très facile", ski[0].texte); assertEquals("#2E9B4E", ski[0].pastille)
        val r = LegendeSport.lignes(FamilleSport.RANDO)
        assertEquals(listOf("GR", "GR de Pays", "PR", "Autre balisage", "Balisage inconnu", "Déjà fait", "Ma séance"), r.map { it.nom })
        assertEquals(TracesSport.course(FamilleSport.RANDO, emptyList(), balise = "gr").couleur, r[0].trace.couleur)
        assertTrue(r[5].fait)
        for (f in FamilleSport.entries + null) assertTrue(LegendeSport.lignes(f).isNotEmpty())
        assertEquals(FamilleSport.entries.size + 2, LegendeSport.lignes(null).size)
    }
}
