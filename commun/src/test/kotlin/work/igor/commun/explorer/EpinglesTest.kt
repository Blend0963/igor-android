package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les épingles d'Igor comme sur la carte du site (gps-places.js, gps-layers-igor-warnings.js). */
class EpinglesTest {
    private fun calque(s: String): JsonObject = Json.parseToJsonElement(s).jsonObject
    private fun JsonObject.layout(k: String) = this["layout"]!!.jsonObject[k]

    @Test fun `nine families, each its own colour of the site`() {
        assertEquals(9, Famille.entries.size)
        assertEquals(9, Famille.entries.map(Epingles::couleur).toSet().size)
        assertEquals("#E0784A", Epingles.couleur(Famille.MANGER)); assertEquals("#1FA5B8", Epingles.couleur(Famille.COURSES))
        assertEquals("#25A866", Epingles.couleur(Famille.SANTE)); assertEquals("#2F6FD6", Epingles.couleur(Famille.VOITURE))
        assertEquals("#6E8494", Epingles.couleur(Famille.TRANSPORT)); assertEquals("#D63A7A", Epingles.couleur(Famille.TOURISME))
        assertEquals("#4F9A3A", Epingles.couleur(Famille.NATURE)); assertEquals("#7E57C2", Epingles.couleur(Famille.HEBERGEMENT))
        assertEquals("#5C6BC0", Epingles.couleur(Famille.SERVICES)); assertEquals("#8A9099", Epingles.couleur(null))
    }

    @Test fun `each family its own shape, closed, its point on the place`() {
        assertEquals(9, Famille.entries.map { Epingles.contour(it) }.toSet().size)
        for (f in Famille.entries) {
            val c = Epingles.contour(f)
            assertEquals("$f", Trait.Ferme, c.last())
            // La pointe : au milieu, tout en bas (24, 55 ; 56 pour la goutte), le point le plus bas de la forme.
            val bas = c.mapNotNull { when (it) { is Trait.Ligne -> it.x to it.y; is Trait.Courbe2 -> it.x to it.y; is Trait.Courbe3 -> it.x to it.y; is Trait.Va -> it.x to it.y; else -> null } }.maxBy { it.second }
            assertEquals("$f", 24.0 to (if (f == Famille.MANGER) 56.0 else 55.0), bas)
            // Tout tient dans le cadre.
            c.forEach { t -> if (t is Trait.Ligne) { assertTrue(t.x in 0.0..Epingles.LARGEUR); assertTrue(t.y in 0.0..Epingles.HAUTEUR) } }
        }
        // La montagne et la maison portent leur pictogramme plus bas.
        assertEquals(29.0, Epingles.centre(Famille.NATURE), 0.0); assertEquals(27.0, Epingles.centre(Famille.HEBERGEMENT), 0.0)
        assertEquals(24.0, Epingles.centre(Famille.MANGER), 0.0)
        // La goutte pour manger (pas de forme à elle sur le site : la goutte par défaut), le rond de la santé est un arc.
        assertEquals(Epingles.contour(null), Epingles.contour(Famille.MANGER))
        assertTrue(Epingles.contour(Famille.SANTE).first() is Trait.Arc)
    }

    @Test fun `an image is named as on the site and read back`() {
        assertEquals("igl|manger|coffee", Epingles.imageDe("cafe"))
        assertEquals("igl|voiture|gas-station", Epingles.imageDe("fuel"))
        assertEquals("igl|services|map-marker", Epingles.imageDe("inconnu"))
        assertEquals(Famille.MANGER to "coffee", Epingles.lis("igl|manger|coffee"))
        assertNull(Epingles.lis("igor-etiquette")); assertNull(Epingles.lis("igl|rien|x"))
        val images = Epingles.images()
        assertTrue(images.containsAll(listOf("igl|services|map-marker", "igl|tourisme|binoculars", "igl|transport|subway-variant", "igl|transport|train", "igl|manger|coffee")))
        assertEquals(images.size, images.toSet().size)
        assertTrue(images.all { Epingles.lis(it) != null })
    }

    @Test fun `the places of Mapbox - from zoom 15, never the stops nor the entrances, only the families on`() {
        val c = calque(Epingles.calqueLieux(ThemeCarte.IGOR, emptySet(), false))
        assertEquals("symbol", c["type"]!!.jsonPrimitive.content)
        assertEquals("igor-mbx", c["source"]!!.jsonPrimitive.content); assertEquals("poi_label", c["source-layer"]!!.jsonPrimitive.content)
        assertEquals(15.0, c["minzoom"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals("bottom", c.layout("icon-anchor")!!.jsonPrimitive.content)
        assertEquals("visible", c.layout("visibility")!!.jsonPrimitive.content)
        val filtre = c["filter"]!!.jsonArray
        assertEquals("all", filtre[0].jsonPrimitive.content)
        assertEquals("""["!",["in",["get","maki"],["literal",["bus","rail-light","entrance"]]]]""", filtre[1].toString())
        assertEquals(1 + 9, filtre[2].jsonArray.size)                       // « any » et les neuf familles
        // Deux familles éteintes : sept restent, sans elles.
        val f2 = calque(Epingles.calqueLieux(ThemeCarte.IGOR, setOf(Famille.MANGER, Famille.SERVICES), false))["filter"]!!.jsonArray[2].jsonArray
        assertEquals(1 + 7, f2.size)
        assertFalse(f2.toString().contains("\"igl|manger|\"")); assertTrue(f2.toString().contains("\"igl|voiture|\""))
    }

    @Test fun `the image of a Mapbox place - by its Maki name, else its class, else the pin of the services`() {
        val m = Epingles.imageMapbox()
        assertEquals("match", m[0].jsonPrimitive.content); assertEquals("""["get","maki"]""", m[1].toString())
        val paires = (2 until m.size - 1 step 2).associate { m[it].jsonArray.map { k -> k.jsonPrimitive.content } to m[it + 1].jsonPrimitive.content }
        assertEquals("igl|manger|silverware-fork-knife", paires.entries.first { "restaurant-pizza" in it.key }.value)
        assertTrue("restaurant" in paires.entries.first { "restaurant-pizza" in it.key }.key)
        assertEquals("igl|voiture|gas-station", paires.entries.first { "fuel" in it.key }.value)
        // Chaque nom Maki une seule fois (une étiquette répétée est refusée par le moteur).
        val cles = paires.keys.flatten()
        assertEquals(cles.size, cles.toSet().size); assertEquals(PoisMapbox.MAKI.keys, cles.toSet())
        val repli = m.last().jsonArray
        assertEquals("""["get","class"]""", repli[1].toString())
        assertEquals(JsonPrimitive("igl|services|map-marker"), repli.last())
        val classes = (2 until repli.size - 1 step 2).flatMap { repli[it].jsonArray.map { k -> k.jsonPrimitive.content } }
        assertEquals(classes.size, classes.toSet().size)
    }

    @Test fun `the sizes of the site - car places larger, half as large again on a car trip`() {
        fun valeurs(t: JsonArray) = listOf(4, 6, 8).map { i -> t[i].jsonArray.let { it[2].jsonPrimitive.content.toDouble() to it[3].jsonPrimitive.content.toDouble() } }
        val t = Epingles.tailleMapbox(false)
        assertEquals("interpolate", t[0].jsonPrimitive.content); assertEquals("""["zoom"]""", t[2].toString())
        assertEquals(listOf("12", "15", "18"), listOf(3, 5, 7).map { t[it].jsonPrimitive.content })
        val k = Epingles.FACTEUR_IMAGE
        val v = valeurs(t)
        assertEquals(1.1, v[0].first * k, 0.002); assertEquals(0.7, v[0].second * k, 0.002)
        assertEquals(1.35, v[1].first * k, 0.002); assertEquals(0.85, v[1].second * k, 0.002)
        assertEquals(1.7, v[2].first * k, 0.002); assertEquals(1.05, v[2].second * k, 0.002)
        val enVoiture = valeurs(Epingles.tailleMapbox(true))
        assertEquals(1.35 * 1.5, enVoiture[1].first * k, 0.003)             // ceux de la voiture : × 1,5
        assertEquals(0.85, enVoiture[1].second * k, 0.002)                  // les autres : comme avant
        assertTrue(t[4].jsonArray[1].toString().startsWith("""["in","igl|voiture|","""))
    }

    @Test fun `the same pins in both themes, same zoom, same families`() {
        for (t in ThemeCarte.entries) {
            assertEquals(LieuxDuFond.EPINGLES, Epingles.mode(t, emptySet()))
            assertEquals(LieuxDuFond.EPINGLES, Epingles.mode(t, setOf(Famille.MANGER)))
            assertEquals(LieuxDuFond.RIEN, Epingles.mode(t, Famille.entries.toSet()))
            assertTrue(Epingles.lieuxVisibles(t, emptySet()))
            assertEquals("visible", calque(Epingles.calqueLieux(t, emptySet(), false)).layout("visibility")!!.jsonPrimitive.content)
            assertEquals("none", calque(Epingles.calqueLieux(t, Famille.entries.toSet(), false)).layout("visibility")!!.jsonPrimitive.content)
        }
        // Le même calque, mot pour mot, dans les deux thèmes.
        assertEquals(Epingles.calqueLieux(ThemeCarte.IGOR, setOf(Famille.NATURE), true), Epingles.calqueLieux(ThemeCarte.MAPBOX, setOf(Famille.NATURE), true))
        assertEquals(listOf(LieuxDuFond.EPINGLES, LieuxDuFond.RIEN), LieuxDuFond.entries)
    }

    @Test fun `views from zoom 12, summits from zoom 11, with their family`() {
        val v = calque(Epingles.calqueVues(emptySet()))
        assertEquals(12.0, v["minzoom"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals("igor-osm", v["source"]!!.jsonPrimitive.content); assertEquals("poi", v["source-layer"]!!.jsonPrimitive.content)
        assertEquals("""["==",["get","subclass"],"viewpoint"]""", v["filter"].toString())
        assertEquals("igl|tourisme|binoculars", v.layout("icon-image")!!.jsonPrimitive.content)
        assertEquals("none", calque(Epingles.calqueVues(setOf(Famille.TOURISME))).layout("visibility")!!.jsonPrimitive.content)
        val s = calque(Epingles.calqueSommets(emptySet(), clair = false))
        assertEquals(11.0, s["minzoom"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals("mountain_peak", s["source-layer"]!!.jsonPrimitive.content)
        assertTrue(s.layout("text-field").toString().startsWith("""["concat","▲ ",["get","name"]"""))
        assertEquals("none", calque(Epingles.calqueSommets(setOf(Famille.NATURE), false)).layout("visibility")!!.jsonPrimitive.content)
        assertNotEquals(s["paint"], calque(Epingles.calqueSommets(emptySet(), clair = true))["paint"])
    }

    @Test fun `the stops of Mapbox - from zoom 13, buses from 15, their icon gives way to the badges`() {
        val c = calque(Epingles.calqueArrets(emptySet(), insignes = false))
        assertEquals(13.0, c["minzoom"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals("transit_stop_label", c["source-layer"]!!.jsonPrimitive.content)
        assertEquals("""["all",["!=",["get","stop_type"],"entrance"],["any",["!=",["get","mode"],"bus"],[">=",["zoom"],15.0]]]""", c["filter"].toString())
        assertTrue(c.layout("icon-image").toString().contains("igl|transport|subway-variant"))
        val avec = calque(Epingles.calqueArrets(setOf(Famille.TRANSPORT), insignes = true))
        assertEquals("""["match",["get","mode"],["ferry"],"igl|transport|ferry",""]""", avec.layout("icon-image").toString())
        assertEquals("none", avec.layout("visibility")!!.jsonPrimitive.content)
        assertEquals("subway", Epingles.arret("Châtelet", "metro_rail", PointGeo(48.85, 2.35))!!.sousClasse)
        assertEquals("bus_stop", Epingles.arret("Mairie", "bus", PointGeo(48.85, 2.35))!!.sousClasse)
        assertEquals("station", Epingles.arret("Gare", "rail", PointGeo(48.85, 2.35))!!.sousClasse)
    }

    @Test fun `the layers of a point layer - pins, badge, price tag, casing, text along the line`() {
        val e = calque(CalquesPoints.epingles("x-epingle", "x", false))
        assertEquals("""["!=",["get","forme"],""]""", e["filter"].toString()); assertNull(e["minzoom"])
        assertEquals("bottom", e.layout("icon-anchor")!!.jsonPrimitive.content)
        assertTrue(e.layout("icon-size").toString().contains("""["==",["get","forme"],"voiture"]"""))
        val i = calque(CalquesPoints.insignes("x-insigne", "x", gras = true))
        assertEquals("""["interpolate",["linear"],["zoom"],12.5,9.5,16,12.5]""", i.layout("text-size").toString())
        assertEquals("""["get","encre"]""", i["paint"]!!.jsonObject["text-color"].toString())
        assertNull(calque(CalquesPoints.insignes("x-insigne", "x", gras = false)).layout("text-font"))
        val p = calque(CalquesPoints.etiquettes("x-etiquette", "x"))
        assertEquals("bottom", p.layout("text-anchor")!!.jsonPrimitive.content)         // au-dessus du point
        assertEquals("both", p.layout("icon-text-fit")!!.jsonPrimitive.content)
        assertTrue(p.layout("text-offset").toString().contains("[0,-3.4]"))
        val l = calque(CalquesPoints.liseres("x-lisere", "x"))
        assertEquals("line", l["type"]!!.jsonPrimitive.content)
        val t = calque(CalquesPoints.textes("x-texte", "x"))
        assertEquals("line", t.layout("symbol-placement")!!.jsonPrimitive.content)
        assertEquals("""["get","couleur"]""", t["paint"]!!.jsonObject["text-color"].toString())
    }
}
