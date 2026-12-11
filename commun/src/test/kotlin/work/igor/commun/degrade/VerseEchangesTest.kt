package work.igor.commun.degrade

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import java.io.IOException

private class PorteVerse(var repond: (Int) -> Answer) : Porte {
    val corps = mutableListOf<JsonObject>()
    override suspend fun appel(method: String, path: String, body: ByteArray?): Answer {
        assertEquals("POST", method)
        assertEquals(VerseEchanges.CHEMIN, path)
        val o = Json.parseToJsonElement(body!!.decodeToString()).jsonObject
        corps += o
        return repond(corps.size)
    }
}

private val UUID = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")

/** Les échanges du mode dégradé versés au fil de l'appareil, au retour du site (POST /site/app/degrade/echanges). */
class VerseEchangesTest {
    private fun echanges(n: Int, depuis: Long = 1_765_000_000_000) = (0 until n).map { EchangeDegrade("question $it", "réponse $it", depuis + it) }
    private val ok = Answer(200, """{"ok":true,"ranges":1,"deja":0,"refuses":0}""")

    @Test fun `chaque echange a un identifiant uuid, garde d'une lecture a l'autre`() {
        val e = EchangeDegrade("q", "r", 1)
        assertTrue(e.id, UUID.matches(e.id))
        val f = FileDegradee(listOf(e, EchangeDegrade("q", "r", 2, java.util.UUID.randomUUID().toString())))
        assertEquals(f, FileDegradee.lis(f.texte(), maintenant = 3))
        // Une ancienne file sans identifiant : le même uuid à chaque lecture (un renvoi reste « déjà là » au site).
        val ancien = """[{"q":"a","r":"b","a":1}]"""
        assertEquals(FileDegradee.lis(ancien, 2).echanges.single().id, FileDegradee.lis(ancien, 2).echanges.single().id)
        assertTrue(UUID.matches(FileDegradee.lis(ancien, 2).echanges.single().id))
    }

    @Test fun `par lots de 20 au plus, dans l'ordre de a, au format du site , 200 retire tout`() = runTest {
        val p = PorteVerse { ok }
        val l = echanges(45).shuffled(java.util.Random(4))
        val r = VerseEchanges.verse(l, p)
        assertEquals(listOf(20, 20, 5), p.corps.map { it["echanges"]!!.jsonArray.size })
        val a = p.corps.flatMap { c -> c["echanges"]!!.jsonArray.map { it.jsonObject["a"]!!.jsonPrimitive.long } }
        assertEquals(a.sorted(), a)
        val premier = p.corps[0]
        assertEquals(setOf("v", "echanges"), premier.keys)
        assertEquals(1, premier["v"]!!.jsonPrimitive.content.toInt())
        assertEquals(setOf("id", "a", "question", "reponse"), premier["echanges"]!!.jsonArray[0].jsonObject.keys)
        assertEquals(l.map { it.id }.toSet(), r.retires)
        assertEquals(VerseEchanges.Fin.TOUT, r.fin)
    }

    @Test fun `un corps de 64 Ko au plus - les gros echanges partent en plusieurs lots`() = runTest {
        val p = PorteVerse { ok }
        val gros = (0 until 20).map { EchangeDegrade("é".repeat(2_000), "€".repeat(4_000), it.toLong()) }
        VerseEchanges.verse(gros, p)
        assertTrue(p.corps.size > 1)
        assertTrue(p.corps.all { it.toString().toByteArray(Charsets.UTF_8).size <= VerseEchanges.CORPS_MAX })
    }

    @Test fun `400 retire le lot et continue , 403 garde et arrete , 429 et 503 gardent`() = runTest {
        val l = echanges(30)
        val r400 = VerseEchanges.verse(l, PorteVerse { n -> if (n == 1) Answer(400, """{"error":"bad request"}""") else ok })
        assertEquals(l.map { it.id }.toSet(), r400.retires)

        val p403 = PorteVerse { Answer(403, """{"error":"not allowed"}""") }
        val r403 = VerseEchanges.verse(l, p403)
        assertEquals(emptySet<String>(), r403.retires)
        assertEquals(VerseEchanges.Fin.REFUSE, r403.fin)
        assertEquals(1, p403.corps.size)

        for (s in listOf(429, 502, 503, 500)) {
            val p = PorteVerse { n -> if (n == 1) ok else Answer(s, "{}") }
            val r = VerseEchanges.verse(l, p)
            assertEquals(l.take(20).map { it.id }.toSet(), r.retires)
            assertEquals(VerseEchanges.Fin.GARDE, r.fin)
            assertEquals(2, p.corps.size)
        }
        val r = VerseEchanges.verse(l, PorteVerse { throw IOException("réseau") })
        assertEquals(VerseEchanges.Fin.GARDE, r.fin)
        assertEquals(emptySet<String>(), r.retires)
    }

    @Test fun `une question vide ne part pas (le site refuserait tout le lot), elle est retiree`() = runTest {
        val vide = EchangeDegrade("  ", "r", 5)
        val p = PorteVerse { ok }
        val r = VerseEchanges.verse(listOf(vide) + echanges(2), p)
        assertEquals(2, p.corps.single()["echanges"]!!.jsonArray.size)
        assertTrue(vide.id in r.retires)
    }

    @Test fun `une file vide n'envoie rien`() = runTest {
        val p = PorteVerse { ok }
        assertEquals(VerseEchanges.Fin.TOUT, VerseEchanges.verse(emptyList(), p).fin)
        assertTrue(p.corps.isEmpty())
    }
}
