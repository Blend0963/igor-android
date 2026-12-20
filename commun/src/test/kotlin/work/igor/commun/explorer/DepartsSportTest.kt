package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.FamilleSport.COURSE
import work.igor.commun.explorer.FamilleSport.KAYAK
import work.igor.commun.explorer.FamilleSport.RANDO
import work.igor.commun.explorer.FamilleSport.VELO

/** La carte Igor Sport « façon jeu » (croquis 156) : familles, anneau des groupes, calques, signature des tuiles. */
class DepartsSportTest {
    @Test fun `les couleurs du croquis 156`() {
        assertEquals("#2F8BFF", VELO.couleur)
        assertEquals("#FF5A1F", COURSE.couleur)
        assertEquals(COURSE, FamilleSport.de(SportCourse.TRAIL))
        assertEquals(RANDO, FamilleSport.de(SportCourse.RANDONNEE))
        assertEquals(VELO, FamilleSport.de(SportCourse.VTT))
        assertEquals(KAYAK, FamilleSport.de(SportCourse.KAYAK))
        assertEquals(RANDO, FamilleSport.deCle("rando"))
        assertEquals(null, FamilleSport.deCle("natation"))
    }

    @Test fun `anneau en huitiemes`() {
        assertEquals("anneau-c3r4v1s0k0", AnneauSport.cle(mapOf(COURSE to 30, RANDO to 40, VELO to 5)))
        assertEquals(8, AnneauSport.parts("anneau-c3r4v1s0k0").sumOf { it.second })
        assertEquals(listOf(COURSE to 3, RANDO to 4, VELO to 1), AnneauSport.parts("anneau-c3r4v1s0k0"))
    }

    @Test fun `une famille rare garde une part et la somme reste 8`() {
        val p = AnneauSport.parts(AnneauSport.cle(mapOf(RANDO to 999, KAYAK to 1)))
        assertEquals(1, p.first { it.first == KAYAK }.second)
        assertEquals(8, p.sumOf { it.second })
        assertEquals(listOf(COURSE to 8), AnneauSport.parts(AnneauSport.cle(mapOf(COURSE to 12))))
        assertEquals(emptyList<Pair<FamilleSport, Int>>(), AnneauSport.parts("autre-chose"))
    }

    @Test fun `l'expression de l'anneau est du JSON et lit les comptes de chaque famille`() {
        val e = AnneauSport.expressionCle()
        Json.parseToJsonElement(e)
        FamilleSport.entries.forEach { assertTrue(it.cle, "n_${it.cle}" in e) }
        // Le moteur et l'application calculent la même clé (sinon l'image demandée n'existerait pas).
        for (n in listOf(mapOf(COURSE to 30, RANDO to 40, VELO to 5), mapOf(RANDO to 999, KAYAK to 1), mapOf(FamilleSport.SKI to 2),
                         mapOf(COURSE to 1, RANDO to 1, VELO to 1, FamilleSport.SKI to 1, KAYAK to 1), mapOf(COURSE to 3, KAYAK to 13))) {
            val props = n.mapKeys { "n_${it.key.cle}" }
            assertEquals(AnneauSport.cle(n), evalue(Json.parseToJsonElement(e), props))
        }
    }

    /** Les opérateurs du moteur employés par l'expression de l'anneau, rien de plus. */
    private fun evalue(x: kotlinx.serialization.json.JsonElement, props: Map<String, Int>): Any {
        if (x is kotlinx.serialization.json.JsonPrimitive) return if (x.isString) x.content else x.content.toDouble()
        val l = x as kotlinx.serialization.json.JsonArray
        val op = l[0].jsonPrimitive.content
        fun v(i: Int) = evalue(l[i], props)
        fun d(i: Int) = v(i) as Double
        return when (op) {
            "get" -> props[l[1].jsonPrimitive.content]?.toDouble() ?: Unit
            "coalesce" -> (1 until l.size).map { v(it) }.first { it != Unit }
            "+" -> (1 until l.size).sumOf { d(it) }
            "*" -> d(1) * d(2)
            "/" -> d(1) / d(2)
            "max" -> maxOf(d(1), d(2))
            "min" -> minOf(d(1), d(2))
            "round" -> kotlin.math.floor(d(1) + 0.5)
            ">" -> d(1) > d(2)
            "case" -> if (v(1) as Boolean) v(2) else v(3)
            "to-string" -> (v(1) as Double).toLong().toString()
            "concat" -> (1 until l.size).joinToString("") { v(it).toString() }
            else -> error(op)
        }
    }

    @Test fun `les calques sont du JSON lisible et dans l'ordre`() {
        val c = StyleDepartsSport.calques(null, setOf("osm-r1"))
        val ids = c.map { Json.parseToJsonElement(it).jsonObject["id"]!!.jsonPrimitive.content }
        assertTrue(c.all { Json.parseToJsonElement(it) is JsonObject })
        assertTrue(ids.first().contains("halo"))
        assertEquals(StyleDepartsSport.IDS, ids)
        assertTrue(ids.indexOf("sport-groupes") < ids.indexOf("sport-departs"))
        assertTrue(ids.indexOf("sport-departs") < ids.indexOf("sport-noms"))
    }

    @Test fun `faites entrent dans l'or`() {
        assertTrue(StyleDepartsSport.calques(null, setOf("osm-r42")).any { "osm-r42" in it })
        assertTrue(StyleDepartsSport.calques(null, emptySet()).any { FamilleSport.OR in it })
    }

    @Test fun `un filtre ne garde que sa famille et les groupes qui en ont`() {
        val c = StyleDepartsSport.calques(VELO, emptySet()).joinToString("\n")
        assertTrue("\"n_velo\"" in c)
        assertTrue(StyleDepartsSport.calques(VELO, emptySet()).first { "\"sport-departs\"" in it }.contains("\"velo\""))
        assertFalse(StyleDepartsSport.calques(null, emptySet()).first { "\"sport-departs\"" in it }.contains("[\"==\",[\"get\",\"d\"]"))
    }

    @Test fun `les sources`() {
        val s = StyleDepartsSport.sources("https://igor.exemple/site/app/geo/").toMap()
        val v = Json.parseToJsonElement(s.getValue(StyleDepartsSport.SOURCE)).jsonObject
        assertEquals("vector", v["type"]!!.jsonPrimitive.content)
        assertTrue(v.toString().contains("https://igor.exemple/site/app/geo/sport/tuiles/{z}/{x}/{y}.pbf"))
        val moi = Json.parseToJsonElement(s.getValue(StyleDepartsSport.SOURCE_MOI)).jsonObject
        assertEquals("true", moi["cluster"]!!.jsonPrimitive.content)
        assertEquals(3, s.size)
    }

    @Test fun `la signature admet les tuiles sport et rien d'autre`() {
        assertTrue(GeoChemin.duMoteur("sport/tuiles/12/2100/1480.pbf"))
        assertFalse(GeoChemin.duMoteur("sport/proches"))
        assertFalse(GeoChemin.duMoteur("sport/tuiles/etat"))
        assertFalse(GeoChemin.duMoteur("sport/tuiles/12/2100/1480.png"))
        assertFalse(GeoChemin.duMoteur("sport/tuiles/12/2100/1480.pbf/x"))
        assertFalse(GeoChemin.duMoteur("sortie/osm-r1"))
        assertTrue(GeoChemin.duMoteur("spare/1/2/3.mvt"))
    }
}
