package work.igor.commun.explorer.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.PaletteExplorer
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.Troncon

/** Le tracé coloré selon le trafic (bleu fluide, ambre ralenti, rouge bouchon), en dégradé : les arrêts de line-gradient. */
class DegradeTraficTest {
    /** Une route droite vers le nord, sur l'équateur (la projection de Mercator y vaut les mètres) : un point tous les 100 m, 10 km. */
    private val m100 = 100.0 / 111_195.08
    private val route = List(101) { PointGeo(it * m100, 2.0) }
    private fun bouchon(de: Int, a: Int, niveau: Int = 2) = Troncon(de, a, niveau, 120, "jam")

    private fun croissants(arrets: List<DegradeTrafic.Arret>) {
        for (i in 1 until arrets.size) assertTrue("arrêts strictement croissants : $arrets", arrets[i].fraction > arrets[i - 1].fraction)
        assertTrue(arrets.all { it.fraction in 0.0..1.0 })
    }

    /** Le niveau lu sur le dégradé à la fraction [f] (à 0,1 m près : 1e-3 sur une rampe de 200 m). */
    private fun niveauA(arrets: List<DegradeTrafic.Arret>, f: Double): Double {
        val apres = arrets.indexOfFirst { it.fraction >= f }
        if (apres <= 0) return (arrets.getOrNull(apres) ?: arrets.last()).niveau.toDouble()
        val a = arrets[apres - 1]; val b = arrets[apres]
        return a.niveau + (b.niveau - a.niveau) * (f - a.fraction) / (b.fraction - a.fraction)
    }

    @Test fun `no jam, all blue, no stops`() {
        assertTrue(DegradeTrafic.arrets(route, emptyList()).isEmpty())
        assertTrue(DegradeTrafic.couleurs(DegradeTrafic.arrets(route, emptyList()), PaletteExplorer.BLEU).isEmpty())
    }

    @Test fun `a jam is red on its whole length, with a ramp of 200 m on each side, blue elsewhere`() {
        val a = DegradeTrafic.arrets(route, listOf(bouchon(40, 60)))
        croissants(a)
        assertEquals(0.0, a.first().fraction, 1e-9); assertEquals(0, a.first().niveau)
        assertEquals(1.0, a.last().fraction, 1e-9); assertEquals(0, a.last().niveau)
        assertEquals(2.0, niveauA(a, 0.40), 1e-3); assertEquals(2.0, niveauA(a, 0.50), 1e-3); assertEquals(2.0, niveauA(a, 0.60), 1e-3)
        assertEquals(0.0, niveauA(a, 0.379), 1e-3); assertEquals(0.0, niveauA(a, 0.621), 1e-3)
        // Au milieu de la rampe, la moitié du chemin : un dégradé, pas une marche.
        assertEquals(1.0, niveauA(a, 0.39), 1e-3); assertEquals(1.0, niveauA(a, 0.61), 1e-3)
    }

    @Test fun `slow is amber, jammed is red`() {
        val a = DegradeTrafic.arrets(route, listOf(bouchon(20, 30, niveau = 1), bouchon(70, 80, niveau = 2)))
        croissants(a)
        assertEquals(1.0, niveauA(a, 0.25), 1e-3); assertEquals(2.0, niveauA(a, 0.75), 1e-3)
        val c = DegradeTrafic.couleurs(a, PaletteExplorer.BLEU)
        assertEquals(setOf(PaletteExplorer.BLEU, PaletteExplorer.AMBRE, PaletteExplorer.ROUGE), c.map { it.second }.toSet())
        assertEquals(a.map { it.fraction }, c.map { it.first })
    }

    @Test fun `a ramp is bounded by the blue between two jams, never crosses it`() {
        // 100 m de bleu entre deux bouchons : chaque rampe en prend 50 au plus, les deux bouchons restent rouges en entier.
        val a = DegradeTrafic.arrets(route, listOf(bouchon(30, 40), bouchon(41, 50)))
        croissants(a)
        assertEquals(2.0, niveauA(a, 0.40), 1e-3); assertEquals(2.0, niveauA(a, 0.41), 1e-3)
        assertEquals(0.0, niveauA(a, 0.405), 1e-3)
        assertEquals(1.0, niveauA(a, 0.4025), 1e-3)
    }

    @Test fun `overlapping stretches, the worse wins, no stop goes back`() {
        val a = DegradeTrafic.arrets(route, listOf(bouchon(20, 60, niveau = 1), bouchon(40, 50, niveau = 2), bouchon(45, 70, niveau = 1)))
        croissants(a)
        assertEquals(1.0, niveauA(a, 0.30), 1e-3); assertEquals(2.0, niveauA(a, 0.45), 1e-3); assertEquals(2.0, niveauA(a, 0.50), 1e-3)
        assertEquals(1.0, niveauA(a, 0.65), 1e-3); assertEquals(0.0, niveauA(a, 0.75), 1e-3)
        // Du ralenti au bouchon : la rampe est prise sur le ralenti, le bouchon reste rouge sur toute sa longueur.
        assertEquals(1.5, niveauA(a, 0.39), 1e-3)
    }

    @Test fun `adjacent stretches of the same level are one`() {
        assertEquals(DegradeTrafic.arrets(route, listOf(bouchon(20, 50))), DegradeTrafic.arrets(route, listOf(bouchon(20, 30), bouchon(30, 50))))
    }

    @Test fun `stretches out of the trace are clipped or dropped`() {
        assertTrue(DegradeTrafic.arrets(route, listOf(bouchon(200, 300), bouchon(-20, -5), bouchon(50, 50), bouchon(60, 40))).isEmpty())
        val a = DegradeTrafic.arrets(route, listOf(bouchon(90, 500)))
        croissants(a)
        assertEquals(1.0, a.last().fraction, 1e-9); assertEquals(2, a.last().niveau)
        val b = DegradeTrafic.arrets(route, listOf(bouchon(-10, 5)))
        croissants(b)
        assertEquals(0.0, b.first().fraction, 1e-9); assertEquals(2, b.first().niveau)
    }

    @Test fun `a trace of zero length, or one point, has no stops`() {
        assertTrue(DegradeTrafic.arrets(List(5) { PointGeo(48.0, 2.0) }, listOf(bouchon(1, 3))).isEmpty())
        assertTrue(DegradeTrafic.arrets(listOf(PointGeo(48.0, 2.0)), listOf(bouchon(0, 0))).isEmpty())
        assertTrue(DegradeTrafic.arrets(emptyList(), listOf(bouchon(0, 1))).isEmpty())
    }

    @Test fun `the ramp is short on a long route, a few hundred metres, bounded in fraction`() {
        val longue = List(1001) { PointGeo(it * m100, 2.0) }   // 100 km
        val a = DegradeTrafic.arrets(longue, listOf(bouchon(500, 520)))
        croissants(a)
        assertEquals(0.0, niveauA(a, 0.4979), 1e-3); assertEquals(2.0, niveauA(a, 0.50), 1e-3)
        assertEquals(0.0, niveauA(a, 0.5221), 1e-3)
    }

    @Test fun `from the car on, stops along the line still to drive, the jams behind gone`() {
        // La voiture à 5 km : la ligne dessinée va de 5 à 10 km.
        val a = DegradeTrafic.arrets(route, listOf(bouchon(10, 20), bouchon(70, 80)), depuis = 5_000.0)
        croissants(a)
        assertEquals(0.0, niveauA(a, 0.2), 1e-3)
        assertEquals(2.0, niveauA(a, 0.4), 1e-3); assertEquals(2.0, niveauA(a, 0.6), 1e-3)
        assertEquals(0.0, niveauA(a, 0.9), 1e-3)
        // Dans un bouchon : la ligne commence rouge.
        val dedans = DegradeTrafic.arrets(route, listOf(bouchon(40, 60)), depuis = 5_000.0)
        assertEquals(2, dedans.first().niveau)
        assertTrue(DegradeTrafic.arrets(route, listOf(bouchon(10, 20)), depuis = 5_000.0).isEmpty())
        assertTrue(DegradeTrafic.arrets(route, listOf(bouchon(10, 20)), depuis = 20_000.0).isEmpty())
    }

    @Test fun `fractions follow the map's projection, not the metres, on a route going north`() {
        // De 43° à 51° nord : Mercator étire le nord ; le milieu en mètres tombe avant 0,5 en fraction (line-progress).
        val nord = List(101) { PointGeo(43.0 + it * 0.08, 2.0) }
        val a = DegradeTrafic.arrets(nord, listOf(bouchon(50, 51)))
        croissants(a)
        val milieu = a.first { it.niveau == 2 }.fraction
        assertTrue("fraction $milieu", milieu < 0.49)
    }

    @Test fun `the Mapbox expression, along line-progress, in Lab or in RGB`() {
        val c = listOf(0.0 to "#6CC4F5", 0.4 to "#6CC4F5", 0.5 to "#E0372F", 1.0 to "#6CC4F5")
        assertEquals("[\"interpolate-lab\",[\"linear\"],[\"line-progress\"],0.0,\"#6CC4F5\",0.4,\"#6CC4F5\",0.5,\"#E0372F\",1.0,\"#6CC4F5\"]", DegradeTrafic.expression(c))
        assertTrue(DegradeTrafic.expression(c, lab = false).startsWith("[\"interpolate\",[\"linear\"]"))
        kotlinx.serialization.json.Json.parseToJsonElement(DegradeTrafic.expression(c))
    }
}
