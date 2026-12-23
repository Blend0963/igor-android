package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Croquis 189, planche B : le départ de chaque piste, et la liste des pistes. Tout est inventé. */
class DepartsPistesTest {
    private val sommet = PointGeo(45.12, 6.0)
    private fun p(id: String, nom: String, n: Piste.Niveau, haut: PointGeo, bas: PointGeo, s: Piste.Sorte = Piste.Sorte.ALPIN) = Piste(id, nom, s, n, "", listOf(listOf(haut, bas)))
    private val l = listOf(
        p("w1", "Les Myrtilles", Piste.Niveau.BLEU, sommet, PointGeo(45.10, 6.0)),
        p("w2", "Le Grand Couloir", Piste.Niveau.ROUGE, PointGeo(45.1202, 6.0002), PointGeo(45.09, 6.0)),
        p("w3", "Le Lac", Piste.Niveau.VERT, PointGeo(45.11, 6.02), PointGeo(45.10, 6.02)),
        p("w4", "", Piste.Niveau.BLEU, PointGeo(45.105, 6.05), PointGeo(45.104, 6.05)),
        p("r1", "Télésiège des Crêtes", Piste.Niveau.AUCUN, PointGeo(45.09, 6.0), PointGeo(45.1205, 6.0), Piste.Sorte.REMONTEE),
    )

    @Test fun `un point par depart, un seul pour les pistes qui partent du meme endroit`() {
        val d = DepartsPistes.de(l, emptySet())
        assertEquals("la liaison sans nom et la remontée n'en ont pas", listOf(2, 1), d.map { it.pistes.size })
        assertEquals("w1", d[0].id)
        assertEquals(1, DepartsPistes.de(l, setOf(Piste.Niveau.ROUGE)).single().pistes.size)
        val f = Json.parseToJsonElement(DepartsPistes.geojson(d, "w1")).jsonObject["features"]!!.jsonArray.map { it.jsonObject["properties"]!!.jsonObject }
        assertEquals("", f[0]["nom"]!!.jsonPrimitive.content); assertEquals("Le Lac", f[1]["nom"]!!.jsonPrimitive.content)
        val i = DepartsPistes.imageDe(f[0]["image"]!!.jsonPrimitive.content)!!
        assertEquals(listOf(Piste.Niveau.BLEU, Piste.Niveau.ROUGE), i.niveaux); assertEquals(2, i.nombre); assertTrue(i.choisi)
        assertFalse(DepartsPistes.imageDe(f[1]["image"]!!.jsonPrimitive.content)!!.choisi); assertNull(DepartsPistes.imageDe("sport-station-x"))
    }

    @Test fun `une piste tracee a l'envers part quand meme du haut`() {
        val z = DepartsPistes.altitudes(listOf(l[2]), listOf(1500.0, 1800.0))
        assertEquals(PointGeo(45.10, 6.02), DepartsPistes.de(listOf(l[2]), emptySet(), z).single().point)
        assertTrue(DepartsPistes.altitudes(l, listOf(1.0)).isEmpty())
    }

    @Test fun `le lieu, le detail et les tris`() {
        val suivies = DepartsPistes.pistes(l)
        val z = DepartsPistes.altitudes(suivies, listOf(2140.0, 1720.0, 2141.0, 1300.0, 1900.0, 1850.0))
        val d = DepartsPistes.de(l, emptySet(), z)
        assertTrue(DepartsPistes.lieu(d[0], l, z).startsWith("Télésiège des Crêtes · 2")); assertEquals("", DepartsPistes.lieu(d[1], l, emptyMap()))
        assertEquals("Bleue · −420 m", DepartsPistes.detail(l[0], z["w1"], false)); assertEquals("Bleue · −420 m · 19 %", DepartsPistes.detail(l[0], z["w1"], true))
        assertEquals("Verte", DepartsPistes.detail(l[2], null, true))
        assertEquals(listOf("w2", "w1", "w3"), DepartsPistes.trie(suivies, TriPistes.LONGUE, z).map { it.id })
        assertEquals(listOf("w2", "w1", "w3"), DepartsPistes.trie(suivies, TriPistes.RAIDE, z).map { it.id })
        assertEquals(listOf("w2", "w3", "w1"), DepartsPistes.trie(suivies, TriPistes.NOM, z).map { it.id })
    }

    @Test fun `un depart touche - ses pistes restent en couleur, les autres palissent`() {
        val f = Json.parseToJsonElement(StationsSki.domaine(l, emptySet(), null, setOf("w1", "w2"))).jsonObject["features"]!!.jsonArray.map { it.jsonObject["properties"]!!.jsonObject }
        fun couleur(id: String) = f.first { it["id"]!!.jsonPrimitive.content == id }["motif"]!!.jsonPrimitive.content
        assertEquals("plein", couleur("w1")); assertEquals("gris", couleur("w3"))
    }
}
