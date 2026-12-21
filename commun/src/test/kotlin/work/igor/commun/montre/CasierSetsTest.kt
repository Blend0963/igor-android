package work.igor.commun.montre

import kotlinx.coroutines.runBlocking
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
import work.igor.commun.Answer
import work.igor.commun.Porte
import java.time.LocalDate

/** Le casier, partie 2 (conception du 20 décembre 2026) : départ, sets, équipement d'une séance, set prévu. */
class CasierSetsTest {
    private class P(val reponses: Map<String, Pair<Int, String>>) : Porte {
        val vus = mutableListOf<Triple<String, String, String?>>()
        override suspend fun appel(method: String, path: String, body: ByteArray?): Answer {
            vus += Triple(method, path, body?.toString(Charsets.UTF_8))
            val r = reponses["$method $path"] ?: (404 to """{"ok":false,"error":"introuvable"}""")
            return Answer(r.first, r.second)
        }
    }

    private val m = Materiel("cha", "Trail A", Categorie.Course, 0, 800.0, false, "Hoka", PlaceCasier.PIEDS)

    @Test fun `le depart d'un objet deja utilise se lit et s'ecrit avec le reste`() = runBlocking {
        val l = LecturesSport.materiel("""{"materiel":[{"id":"cha","nom":"Trail A","sport":"course","depuis":0,"kmMax":800,"retire":false,"place":"pieds","departKm":120.5,"departSeances":14,"departHeures":"x"}]}""")
        assertEquals(120.5, l[0].departKm!!, 0.0)
        assertEquals(14, l[0].departSeances)
        assertNull(l[0].departHeures)
        val p = P(mapOf("POST /site/app/montre/reglages" to (200 to "{}")))
        ClientSport(p).ecrisMateriel(listOf(m.copy(departKm = 120.5, departSeances = 14, departHeures = 20.0), m.copy(id = "neuf")))
        val corps = Json.parseToJsonElement(p.vus[0].third!!).jsonObject["materiel"]!!.jsonArray
        assertEquals("120.5", corps[0].jsonObject["departKm"]!!.jsonPrimitive.content)
        assertEquals("14", corps[0].jsonObject["departSeances"]!!.jsonPrimitive.content)
        assertFalse(corps[1].jsonObject.containsKey("departKm"))
    }

    @Test fun `le casier rend les sets et le depart de chaque objet`() {
        val c = LecturesSport.casier("""{"objets":[{"id":"cha","nom":"Trail A","place":"pieds","sport":"course","retire":false,"km":105.4,"heures":12.5,"seances":11,"departKm":100,"palier":"rare"}],
            "sets":[{"id":"trail","nom":"Trail long","sport":"course","objets":["cha","sac"],"parDefaut":true},{"id":"BAD ID","nom":"x","sport":"course","objets":[],"parDefaut":false}]}""")!!
        assertEquals(100.0, c[0].departKm!!, 0.0)
        val sets = LecturesSets.sets("""{"sets":[{"id":"trail","nom":"Trail long","sport":"course","objets":["cha","sac","cha"],"parDefaut":true},{"id":"BAD ID","nom":"x","sport":"course","objets":[],"parDefaut":false}]}""")
        assertEquals(listOf(SetMateriel("trail", "Trail long", Categorie.Course, listOf("cha", "sac"), true)), sets)
    }

    @Test fun `les sets s'ecrivent en entier, dix au plus, vingt objets chacun`() = runBlocking {
        val p = P(mapOf("POST /site/app/montre/reglages" to (200 to "{}")))
        val beaucoup = (1..12).map { SetMateriel("s$it", "Set $it", Categorie.Randonnee, (1..25).map { o -> "o$o" }, it == 1) }
        ClientCasier(p).ecrisSets(beaucoup)
        val sets = Json.parseToJsonElement(p.vus[0].third!!).jsonObject["sets"]!!.jsonArray
        assertEquals(SetMateriel.MAX, sets.size)
        assertEquals(SetMateriel.OBJETS_MAX, sets[0].jsonObject["objets"]!!.jsonArray.size)
        assertEquals(setOf("sets"), (Json.parseToJsonElement(p.vus[0].third!!) as JsonObject).keys)
    }

    @Test fun `l'equipement d'une seance se lit et se choisit`() = runBlocking {
        val p = P(mapOf(
            "GET /site/app/montre/seance/s-1/equipement" to (200 to """{"set":null,"objets":["cha","sac"],"source":"places"}"""),
            "POST /site/app/montre/seance/s-1/equipement" to (200 to """{"ok":true,"set":"trail","objets":["cha"],"source":"set"}"""),
        ))
        val c = ClientCasier(p)
        assertEquals(EquipementSeance(null, listOf("cha", "sac"), SourceEquipement.PLACES), c.equipement("s-1"))
        assertEquals(SourceEquipement.SET, c.choisisEquipement("s-1", "trail", null).source)
        assertEquals("""{"set":"trail","objets":null}""", p.vus[1].third)
        assertNull(c.equipement("../x"))
    }

    @Test fun `je prends ce set pour un jour, et je le relis`() = runBlocking {
        val p = P(mapOf(
            "POST /site/app/montre/set-prevu" to (200 to """{"ok":true,"set":"trail"}"""),
            "GET /site/app/montre/set-prevu?jour=2026-12-20&sport=randonnee" to (200 to """{"set":"bivouac"}"""),
        ))
        val c = ClientCasier(p)
        c.prendsSet(LocalDate.of(2026, 12, 20), Categorie.Randonnee, "trail")
        assertEquals("""{"jour":"2026-12-20","sport":"randonnee","set":"trail"}""", p.vus[0].third)
        assertEquals("bivouac", c.setPrevu(LocalDate.of(2026, 12, 20), Categorie.Randonnee))
    }

    @Test fun `retirer, remettre, effacer pour de bon (et sortir des sets)`() {
        val sac = m.copy(id = "sac", place = PlaceCasier.SAC)
        val l = listOf(m, sac)
        assertTrue(GestesCasier.retire(l, "cha").first { it.id == "cha" }.retire)
        assertFalse(GestesCasier.remet(GestesCasier.retire(l, "cha"), "cha").first { it.id == "cha" }.retire)
        val sets = listOf(SetMateriel("trail", "Trail", Categorie.Course, listOf("cha", "sac"), false))
        val (reste, setsReste) = GestesCasier.efface(l, sets, "cha")
        assertEquals(listOf("sac"), reste.map { it.id })
        assertEquals(listOf("sac"), setsReste[0].objets)
    }

    @Test fun `un set par defaut par sport`() {
        val sets = listOf(SetMateriel("a", "A", Categorie.Course, emptyList(), true), SetMateriel("b", "B", Categorie.Course, emptyList(), false),
            SetMateriel("c", "C", Categorie.Velo, emptyList(), true))
        val apres = GestesCasier.garde(sets, SetMateriel("b", "B", Categorie.Course, listOf("x"), true))
        assertEquals(listOf(false, true, true), apres.map { it.parDefaut })
        assertEquals(4, GestesCasier.garde(apres, SetMateriel("d", "D", Categorie.Marche, emptyList(), false)).size)
    }

    @Test fun `la sorte de materiel d'une place, pour les marques de la base d'Igor`() {
        assertEquals("chaussures", GestesCasier.sorte(PlaceCasier.PIEDS))
        assertEquals("vetements", GestesCasier.sorte(PlaceCasier.HAUT))
        assertNull(GestesCasier.sorte(PlaceCasier.AUTRE))
    }
}
