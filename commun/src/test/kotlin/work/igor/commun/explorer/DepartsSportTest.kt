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
        assertEquals("#FF6B2C", COURSE.couleur)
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

    @Test fun `un filtre garde les traces, les fleches et les noms de sa seule famille`() {
        val c = calquesLus(VELO)
        for (id in listOf("sport-traces-halo", "sport-traces-lisere", "sport-traces-faites", "sport-traces", "sport-traces-tirets", "sport-fleches", "sport-noms", "sport-moi-traces", "sport-moi-departs")) {
            assertTrue(id, "\"velo\"" in c.getValue(id)["filter"].toString())
        }
        // Mes séances suivent le filtre comme avant : leurs groupes aussi.
        assertTrue("\"n_velo\"" in c.getValue("sport-moi-groupes")["filter"].toString())
        assertFalse(calquesLus().getValue("sport-departs")["filter"].toString().contains("[\"==\",[\"get\",\"d\"]"))
    }

    @Test fun `un filtre ne cache plus les departs des autres familles, ils deviennent neutres`() {
        // Croquis 175, planche G (décision du 22 décembre) : « orange pour la discipline choisie, neutres pour les autres ».
        val c = calquesLus(VELO, setOf("osm-r1"))
        val departs = c.getValue("sport-departs")
        assertEquals(calquesLus().getValue("sport-departs")["filter"], departs["filter"])
        assertEquals(
            """["concat","sport-epingle-",["get","d"],["case",["in",["get","id"],["literal",["osm-r1"]]],"-1",["==",["get","d"],"velo"],"-0","-n"]]""",
            departs.layout("icon-image").toString(),
        )
    }

    @Test fun `sous un filtre, un groupe compte ce qui est montre, et disparait a zero`() {
        // Croquis 178, planche A : « le nombre d'un groupe compte seulement ce qui est montré ; à zéro il disparaît, nombre compris ».
        val c = calquesLus(VELO)
        for ((id, or) in listOf("sport-groupes" to 0, "sport-moi-groupes" to 1)) {
            val g = c.getValue(id)
            assertEquals("""["all",["has","point_count"],[">",["coalesce",["get","n_velo"],0],0]]""", g["filter"].toString())
            assertEquals(StyleDepartsSport.nomGroupe("anneau-c0r0v8s0k0", or == 1), g.layout("icon-image")!!.jsonPrimitive.content)
            val nombre = g.layout("text-field").toString()
            assertTrue(nombre, "n_velo" in nombre && "point_count" !in nombre)
            // Le fond de secours suit le même filtre : jamais de tête sans son groupe.
            assertEquals(g["filter"], c.getValue("$id-fond")["filter"])
        }
        // Sans filtre : tous les groupes, leur anneau partagé et leur total.
        val libre = calquesLus().getValue("sport-groupes")
        assertEquals("""["has","point_count"]""", libre["filter"].toString())
        assertTrue(libre.layout("icon-image").toString().startsWith("""["concat","sport-groupe-0-","""))
        assertTrue("point_count" in libre.layout("text-field").toString())
    }

    @Test fun `une image de secours sous chaque groupe, prete d'avance`() {
        val c = calquesLus()
        for (id in listOf("sport-groupes", "sport-moi-groupes")) {
            val fond = c.getValue("$id-fond")
            assertEquals(StyleDepartsSport.NOM_GROUPE_NEUTRE, fond.layout("icon-image")!!.jsonPrimitive.content)
            assertFalse("le fond n'a pas de nombre", "text-field" in fond["layout"]!!.jsonObject)
            assertTrue(StyleDepartsSport.IDS.indexOf("$id-fond") == StyleDepartsSport.IDS.indexOf(id) - 1)
        }
        // Tout ce qu'un filtre peut demander est préchargé : aucun anneau d'une seule couleur n'attend le moteur.
        val pretes = StyleDepartsSport.IMAGES_PRETES
        assertTrue(StyleDepartsSport.NOM_GROUPE_NEUTRE in pretes)
        for (f in FamilleSport.entries) {
            assertTrue(calquesLus(f).getValue("sport-groupes").layout("icon-image")!!.jsonPrimitive.content in pretes)
            assertTrue(StyleDepartsSport.nomEpingleChoisie(f.cle, true) in pretes)
        }
        assertEquals(null, StyleDepartsSport.groupeDe(StyleDepartsSport.NOM_GROUPE_NEUTRE))
    }

    @Test fun `une course faite garde sa couleur et gagne un lisere or`() {
        val c = calquesLus(null, setOf("osm-r1"))
        assertFalse("osm-r1" in c.getValue("sport-traces")["filter"].toString())
        assertTrue("osm-r1" in c.getValue("sport-traces-faites")["filter"].toString())
        // L'or est dessous.
        assertTrue(StyleDepartsSport.IDS.indexOf("sport-traces-faites") < StyleDepartsSport.IDS.indexOf("sport-traces-lisere"))
        // La randonnée en tirets, le reste plein.
        assertTrue("line-dasharray" !in c.getValue("sport-traces").toString())
        assertTrue("\"rando\"" in c.getValue("sport-traces-tirets")["filter"].toString() && "line-dasharray" in c.getValue("sport-traces-tirets").toString())
    }

    private fun calquesLus(filtre: FamilleSport? = null, faites: Set<String> = emptySet()) =
        StyleDepartsSport.calques(filtre, faites).associate { c ->
            val o = Json.parseToJsonElement(c).jsonObject
            o["id"]!!.jsonPrimitive.content to o
        }

    private fun JsonObject.layout(nom: String) = this["layout"]!!.jsonObject[nom]

    @Test fun `plus de pastille ronde ni d'etoile, des epingles ancrees en bas`() {
        val c = calquesLus()
        // Un seul rond : le point blanc au départ du tracé choisi (croquis 178, planche B).
        assertEquals(listOf("sport-choisi-point"), c.filterValues { it["type"]!!.jsonPrimitive.content == "circle" }.keys.toList())
        assertTrue(c.values.none { "★" in it.toString() })
        for (id in listOf("sport-groupes", "sport-departs", "sport-moi-groupes", "sport-moi-departs")) {
            val l = c.getValue(id)
            assertEquals(id, "symbol", l["type"]!!.jsonPrimitive.content)
            assertEquals(id, "bottom", l.layout("icon-anchor")!!.jsonPrimitive.content)
            assertEquals(id, "true", l.layout("icon-allow-overlap")!!.jsonPrimitive.content)
            // La plus au sud (la plus basse à l'écran) passe devant.
            assertEquals(id, "viewport-y", l.layout("symbol-z-order")!!.jsonPrimitive.content)
        }
    }

    @Test fun `sans discipline choisie les epingles restent orange, les faites dorees`() {
        val lu = calquesLus(null, setOf("osm-r1")).getValue("sport-departs").layout("icon-image").toString()
        assertTrue(lu, "\"-0\"" in lu)
        assertFalse(lu, "\"-n\"" in lu)
        assertTrue(lu, "\"-1\"" in lu)
        // Mes séances sont toujours faites.
        val moi = calquesLus().getValue("sport-moi-departs").layout("icon-image").toString()
        assertTrue(moi, "\"-1\"" in moi)
        assertFalse(moi, "\"-n\"" in moi)
    }

    @Test fun `l'epingle neutre a son nom, distinct des deux autres`() {
        assertEquals("sport-epingle-rando-n", StyleDepartsSport.nomEpingleNeutre("rando"))
        assertEquals(FamilleSport.RANDO, StyleDepartsSport.epingleNeutreDe("sport-epingle-rando-n"))
        assertEquals(null, StyleDepartsSport.epingleNeutreDe("sport-epingle-rando-0"))
        assertEquals(null, StyleDepartsSport.epingleNeutreDe("sport-epingle-natation-n"))
        assertEquals(null, StyleDepartsSport.epingleDe("sport-epingle-rando-n"))
    }

    @Test fun `les noms des images d'epingle sont stables`() {
        assertEquals("sport-epingle-course-1", StyleDepartsSport.nomEpingle("course", true))
        assertEquals("sport-epingle-kayak-0", StyleDepartsSport.nomEpingle("kayak", false))
        assertEquals(VELO to true, StyleDepartsSport.epingleDe("sport-epingle-velo-1"))
        assertEquals(null, StyleDepartsSport.epingleDe("sport-epingle-natation-1"))
        assertEquals("sport-groupe-1-anneau-c8r0v0s0k0", StyleDepartsSport.nomGroupe("anneau-c8r0v0s0k0", true))
        assertEquals(listOf(COURSE to 8) to false, StyleDepartsSport.groupeDe("sport-groupe-0-anneau-c8r0v0s0k0"))
        assertEquals(null, StyleDepartsSport.groupeDe("anneau-c8r0v0s0k0"))
        assertEquals(null, StyleDepartsSport.groupeDe("sport-groupe-0-autre"))
    }

    @Test fun `l'image d'un depart suit sa famille et s'il est fait, mes seances sont toujours faites`() {
        // Une discipline choisie : orange (« -0 »), faite (« -1 ») ou neutre pour les autres (essai plus haut).
        val c = calquesLus(VELO, faites = setOf("osm-r42"))
        val tuiles = c.getValue("sport-departs").layout("icon-image").toString()
        assertTrue("sport-epingle-" in tuiles && "osm-r42" in tuiles && "\"-1\"" in tuiles && "\"-0\"" in tuiles)
        assertEquals("[\"concat\",\"sport-epingle-\",[\"get\",\"d\"],\"-1\"]", c.getValue("sport-moi-departs").layout("icon-image").toString())
    }

    @Test fun `un groupe porte son nombre dans la tete, sans badge decale`() {
        val c = calquesLus()
        for ((id, or) in listOf("sport-groupes" to "0", "sport-moi-groupes" to "1")) {
            val l = c.getValue(id)
            assertTrue(id, l.layout("icon-image").toString().startsWith("[\"concat\",\"sport-groupe-$or-\","))
            assertTrue(id, "point_count" in l.layout("text-field").toString())
            assertEquals(id, "center", l.layout("text-anchor")!!.jsonPrimitive.content)
            assertTrue(id, "-translate" !in l.toString())
        }
        assertFalse("sport-moi-groupes-nombre" in c)
    }

    @Test fun `les sources`() {
        val s = StyleDepartsSport.sources("https://igor.exemple/site/app/geo/").toMap()
        val v = Json.parseToJsonElement(s.getValue(StyleDepartsSport.SOURCE)).jsonObject
        assertEquals("vector", v["type"]!!.jsonPrimitive.content)
        assertTrue(v.toString().contains("https://igor.exemple/site/app/geo/sport/tuiles/{z}/{x}/{y}.pbf"))
        val moi = Json.parseToJsonElement(s.getValue(StyleDepartsSport.SOURCE_MOI)).jsonObject
        assertEquals("true", moi["cluster"]!!.jsonPrimitive.content)
        assertEquals(4, s.size)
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
