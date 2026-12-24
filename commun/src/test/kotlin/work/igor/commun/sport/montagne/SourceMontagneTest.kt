package work.igor.commun.sport.montagne

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.GeoException
import work.igor.commun.explorer.PointGeo
import java.util.Base64

/** Le relief et les départs lus à la maison, gardés sur le téléphone, et le choix du pays montré. */
class SourceMontagneTest {
    @get:Rule val d = TemporaryFolder()

    private class Faux(var panne: Boolean = false) : Geo {
        val demandes = ArrayList<String>()
        override val base = "https://exemple.invalid/"
        override suspend fun get(chemin: String, parametres: Map<String, String>): JsonElement {
            synchronized(demandes) { demandes += "$chemin?${parametres["t"]}" }
            if (panne) throw GeoException(502, "relief injoignable")
            return JsonObject(mapOf("ok" to JsonPrimitive(true), "alt" to JsonPrimitive(Base64.getEncoder().encodeToString(ByteArray(256 * 256 * 2) { if (it % 2 == 0) 100 else 0 }))))
        }
        override suspend fun post(chemin: String, corps: JsonElement) = error("rien")
        override suspend fun appel(service: String, donnees: JsonObject) = error("rien")
        override suspend fun octets(chemin: String, parametres: Map<String, String>): ByteArray? { synchronized(demandes) { demandes += chemin }; return if (panne) null else ByteArray(0) }
        override fun entetes(methode: String, url: String): Map<String, String>? = null
    }
    private val ici = Emprise(PointGeo(45.0, 5.0), 11.0)
    private fun ligne(lat: Double, lon: Double, pas: Double = .002) = (0..9).map { PointGeo(lat + it * pas, lon) }

    @Test fun `le relief est demande une fois, puis relu sur le telephone meme sans reseau`() = runBlocking {
        val g = Faux(); val t = SourceMontagne(g, d.root).terrain(ici)
        assertNotNull(t); assertEquals(ici.carreaux.map { "relief?${it.cle}" }.sorted(), g.demandes.sorted())
        assertEquals(ici.carreaux.size, d.root.listFiles()!!.count { it.name.endsWith(".alt") }); assertTrue(d.root.listFiles()!!.none { it.name.endsWith(".tmp") })
        val coupe = Faux(panne = true); assertNotNull(SourceMontagne(coupe, d.root).terrain(ici)); assertTrue(coupe.demandes.isEmpty())
    }

    @Test fun `un carreau qui manque - pas de terrain, et rien n'est garde`() = runBlocking {
        assertNull(SourceMontagne(Faux(panne = true), d.root).terrain(ici)); assertNull(SourceMontagne(null).terrain(ici)); assertEquals(0, d.root.listFiles()!!.size)
    }

    @Test fun `un terrain deja calcule est rendu tel quel, un fichier abime est relu a la maison`() = runBlocking {
        val g = Faux(); val s = SourceMontagne(g, d.root); val t = s.terrain(ici); val n = g.demandes.size
        assertSame(t, s.terrain(ici)); assertSame(t, s.pret(ici)); assertEquals(n, g.demandes.size)
        d.root.listFiles()!!.first().writeBytes(ByteArray(3)); val g2 = Faux(); assertNotNull(SourceMontagne(g2, d.root).terrain(ici)); assertEquals(1, g2.demandes.size)
    }

    @Test fun `les departs du bloc - les tuiles de sport, rien d'autre, et null si aucune ne se lit`() = runBlocking {
        val g = Faux(); assertEquals(emptyList<Any>(), SourceMontagne(g).departs(ici))
        assertTrue(g.demandes.isNotEmpty() && g.demandes.all { Regex("sport/tuiles/12/\\d+/\\d+\\.pbf").matches(it) })
        assertNull(SourceMontagne(Faux(panne = true)).departs(ici)); assertTrue(SourceMontagne.carreauxDeparts(Emprise(PointGeo(45.0, 5.0), 384.0)).isEmpty())
    }

    @Test fun `deux seances voisines partagent leur pays, une lointaine en change`() {
        val e = Paysages.pour(ligne(45.0, 5.0))!!; assertEquals(11.0, e.km, 0.0)
        assertSame(e, Paysages.pour(ligne(45.01, 5.02), e)); assertNotNull(Paysages.pour(ligne(46.0, 5.0), e).also { assertTrue(it !== e) })
        assertNull(Paysages.pour(emptyList(), e)); assertSame(e, Paysages.autourDe(PointGeo(45.01, 5.0), 11.0, e))
        assertTrue(Paysages.autourDe(PointGeo(45.2, 5.0), 11.0, e) !== e)
    }

    @Test fun `le massif du bilan porte le plus de seances`() {
        val l = listOf(ligne(48.0, 2.0), ligne(45.0, 5.0), listOf(PointGeo(45.0, 5.0)), ligne(45.03, 5.03))
        val (e, rangs) = Paysages.massif(l)!!; assertEquals(listOf(1, 3), rangs); assertTrue(rangs.all { r -> l[r].all(e::contient) })
        assertNull(Paysages.massif(emptyList())); assertEquals(listOf(0), Paysages.massif(l.take(2))!!.second)
    }

    @Test fun `les fractions suivent la distance`() {
        val f = Paysages.fractions(listOf(PointGeo(45.0, 5.0), PointGeo(45.01, 5.0), PointGeo(45.04, 5.0))); assertEquals(.25f, f[1], .001f); assertEquals(1f, f[2], 0f)
        assertEquals(0, Paysages.fractions(emptyList()).size)
    }
}
