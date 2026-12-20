package work.igor.commun.explorer

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.montre.ClientSport

/** La carte Igor Sport « façon jeu » (croquis 156) : lectures des routes et GeoJSON de mes séances. */
class MesDepartsSportTest {
    @Test fun `l'etat des tuiles est lu, une reponse illisible donne null`() {
        val e = LecturesCarteSport.etatTuiles(Json.parseToJsonElement(
            """{"ok":true,"fabrique":1797000000000,"base_osm":"x","parcours":41250,"pays":["france"],"erreur":null,"tuiles":true}"""))!!
        assertEquals(EtatTuilesSport(true, 1_797_000_000_000, 41250, null), e)
        val vide = LecturesCarteSport.etatTuiles(Json.parseToJsonElement("""{"ok":true,"fabrique":null,"parcours":"x","erreur":"case 3 sur 40 en échec","tuiles":false}"""))!!
        assertEquals(EtatTuilesSport(false, null, 0, "case 3 sur 40 en échec"), vide)
        assertNull(LecturesCarteSport.etatTuiles(Json.parseToJsonElement("""{"ok":false}""")))
        assertNull(LecturesCarteSport.etatTuiles(Json.parseToJsonElement("""[1]""")))
    }

    @Test fun `les seances de la carte sont lues, un element faux est oublie`() {
        val l = LecturesCarteSport.seancesCarte("""{"seances":[
            {"id":"s-1","famille":"course","debut":1796000000000,"depart":[45.1,5.7],"trace":[[45.1,5.7],[45.2,5.7],["x",1]]},
            {"id":"s-2","famille":"natation","debut":1,"depart":[45,5],"trace":[]},
            {"id":"s-3","famille":"velo","debut":2,"depart":[95,5],"trace":[]},
            {"famille":"rando","debut":3,"depart":[45,5],"trace":[]},
            {"id":"s-4","famille":"rando","debut":4,"depart":[45.3,5.8]}]}""")!!
        assertEquals(listOf("s-1", "s-4"), l.map { it.id })
        assertEquals(FamilleSport.COURSE, l[0].famille); assertEquals(PointGeo(45.1, 5.7), l[0].depart)
        assertEquals(2, l[0].trace.size); assertEquals(emptyList<PointGeo>(), l[1].trace)
        assertNull(LecturesCarteSport.seancesCarte("pas du json"))
        assertNull(LecturesCarteSport.seancesCarte("""{"autre":1}"""))
    }

    @Test fun `les courses faites sont lues, avec leurs seances`() {
        val c = LecturesCarteSport.coursesFaites("""{"faites":[
            {"id":"osm-r1","fois":2,"premiere":1796000000000,"seances":["s-1","s-2",3]},
            {"id":"../x","fois":1,"premiere":1},
            {"id":"osm-r2","fois":1,"premiere":5}],"enCours":true}""")!!
        assertTrue(c.enCours)
        assertEquals(listOf(CourseFaite("osm-r1", 2, 1_796_000_000_000, listOf("s-1", "s-2")), CourseFaite("osm-r2", 1, 5, emptyList())), c.faites)
        assertEquals(setOf("osm-r1", "osm-r2"), c.ids)
        assertNull(LecturesCarteSport.coursesFaites("{"))
    }

    private val s1 = SeanceCarte("s-1", FamilleSport.COURSE, 1_796_000_000_000, PointGeo(45.1, 5.7), listOf(PointGeo(45.1, 5.7), PointGeo(45.2, 5.7)))
    private val s2 = SeanceCarte("s-2", FamilleSport.RANDO, 1_796_100_000_000, PointGeo(45.3, 5.8), listOf(PointGeo(45.3, 5.8), PointGeo(45.31, 5.8)))
    private val s3 = SeanceCarte("s-3", FamilleSport.VELO, 1_796_200_000_000, PointGeo(45.5, 5.9), emptyList())

    private fun features(s: String) = Json.parseToJsonElement(s).jsonObject["features"]!!.jsonArray.map { it.jsonObject }
    private fun JsonObject.p(k: String): JsonElement? = this["properties"]!!.jsonObject[k]

    @Test fun `le geojson ne contient pas la seance qui a rendu une course faite`() {
        val faites = listOf(CourseFaite("osm-r1", 1, s1.debut, listOf("s-1")))
        val f = features(MesDepartsSport.geojson(listOf(s1, s2, s3), faites))
        assertEquals(listOf("seance-s-2", "seance-s-3"), f.map { it.p("id")!!.jsonPrimitive.content })
        val rando = f[0]
        assertEquals("Point", rando["geometry"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals(listOf(5.8, 45.3), rando["geometry"]!!.jsonObject["coordinates"]!!.jsonArray.map { it.jsonPrimitive.content.toDouble() })
        assertEquals("rando", rando.p("d")!!.jsonPrimitive.content)
        assertEquals(s2.debut, rando.p("debut")!!.jsonPrimitive.long)
        // Les sommes des groupes : 1 pour sa famille, 0 ailleurs.
        assertEquals(1, rando.p("n_rando")!!.jsonPrimitive.content.toInt())
        assertEquals(0, rando.p("n_course")!!.jsonPrimitive.content.toInt())
        // Une course faite par une séance d'avant ce champ (sans `seances`) : sa première séance est reconnue à son début.
        val ancien = features(MesDepartsSport.geojson(listOf(s1, s2), listOf(CourseFaite("osm-r1", 1, s1.debut, emptyList()))))
        assertEquals(listOf("seance-s-2"), ancien.map { it.p("id")!!.jsonPrimitive.content })
    }

    @Test fun `les traces des seances posees sont des LineString faites, une trace d'un point est oubliee`() {
        val f = features(MesDepartsSport.traces(listOf(s1, s2, s3), listOf(CourseFaite("osm-r1", 1, s1.debut, listOf("s-1")))))
        assertEquals(1, f.size)
        assertEquals("LineString", f[0]["geometry"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("seance-s-2", f[0].p("id")!!.jsonPrimitive.content)
        assertEquals("rando", f[0].p("d")!!.jsonPrimitive.content)
        assertEquals(1, f[0].p("fait")!!.jsonPrimitive.content.toInt())
        assertEquals(2, f[0]["geometry"]!!.jsonObject["coordinates"]!!.jsonArray.size)
    }

    @Test fun `aucune seance donne une collection vide`() {
        assertEquals(0, features(MesDepartsSport.geojson(emptyList(), emptyList())).size)
        assertFalse(MesDepartsSport.geojson(emptyList(), emptyList()).contains("null"))
    }

    private class PorteFixe(val reponses: Map<String, Answer>) : Porte {
        override suspend fun appel(method: String, path: String, body: ByteArray?): Answer {
            assertEquals("GET", method)
            return reponses[path] ?: Answer(404, """{"ok":false}""")
        }
    }

    @Test fun `le client lit les deux routes du site`() = runTest {
        val c = ClientSport(PorteFixe(mapOf(
            "/site/app/montre/seances-carte" to Answer(200, """{"seances":[{"id":"s-1","famille":"ski","debut":1,"depart":[45,6],"trace":[]}]}"""),
            "/site/app/montre/courses-faites" to Answer(200, """{"faites":[],"enCours":false}"""))))
        assertEquals(listOf("s-1"), c.seancesCarte().map { it.id })
        assertEquals(CoursesFaites(emptyList(), false), c.coursesFaites())
    }
}
