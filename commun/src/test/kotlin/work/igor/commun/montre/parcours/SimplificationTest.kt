package work.igor.commun.montre.parcours

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class SimplificationTest {
    /** Un mètre en degrés de latitude. */
    private val M = 1.0 / 111_195.0

    private fun pts(vararg p: Pair<Double, Double>, ele: Double = Double.NaN) =
        PointsParcours(p.map { it.first }.toDoubleArray(), p.map { it.second }.toDoubleArray(), DoubleArray(p.size) { ele })

    private fun ligne(n: Int, pasM: Double): PointsParcours =
        PointsParcours(DoubleArray(n) { 45.0 + it * pasM * M }, DoubleArray(n) { 5.0 }, DoubleArray(n) { Double.NaN })

    @Test fun ligneDroiteReduiteADeuxPoints() {
        val s = Simplification.simplifie(ligne(1_000, 10.0))
        assertEquals(2, s.taille)
        assertEquals(45.0, s.lat[0], 0.0)
        assertEquals(45.0 + 999 * 10.0 * M, s.lat[1], 1e-12)
    }

    @Test fun virageGarde() {
        // Un écart de 10 m au milieu d'une ligne de 1 km : gardé.
        val l = 1000.0 * M
        val avec10 = pts(45.0 to 5.0, 45.0 + l / 2 to 5.0 + 10 * M / cos(Math.toRadians(45.0)), 45.0 + l to 5.0)
        assertEquals(3, Simplification.simplifie(avec10).taille)
        // Un écart de 2 m : retiré.
        val avec2 = pts(45.0 to 5.0, 45.0 + l / 2 to 5.0 + 2 * M / cos(Math.toRadians(45.0)), 45.0 + l to 5.0)
        assertEquals(2, Simplification.simplifie(avec2).taille)
    }

    @Test fun aucunPointAPlusDe3mDuVrai() {
        // 300 km de sentier sinueux, un point tous les 5 m.
        val n = 60_000
        val la = DoubleArray(n) { 45.0 + it * 5.0 * M * 0.7 }
        val lo = DoubleArray(n) { 5.0 + 0.002 * sin(it / 40.0) + 0.0004 * sin(it / 7.0) }
        val vrai = PointsParcours(la, lo, DoubleArray(n) { 1000.0 + 300 * sin(it / 900.0) })
        val s = Simplification.simplifie(vrai)
        assertTrue("trop de points : ${s.taille}", s.taille < n / 2)
        // Chaque point vrai est à moins de 3 m (+ marge de calcul) du tracé simplifié.
        var j = 0
        for (i in 0 until n) {
            while (j < s.taille - 2 && !(s.lat[j + 1] >= la[i])) j++
            val d = minOf(
                Simplification.distanceAuSegmentM(la[i], lo[i], s.lat[j], s.lon[j], s.lat[j + 1], s.lon[j + 1]),
                if (j > 0) Simplification.distanceAuSegmentM(la[i], lo[i], s.lat[j - 1], s.lon[j - 1], s.lat[j], s.lon[j]) else Double.MAX_VALUE,
            )
            assertTrue("point $i à $d m", d <= 3.05)
        }
    }

    @Test fun doublonsFusionnes() {
        val s = Simplification.simplifie(pts(45.0 to 5.0, 45.0 to 5.0, 45.0 + 0.5 * M to 5.0, 45.0 + 100 * M to 5.0 + 50 * M, 45.0 + 200 * M to 5.0))
        assertEquals(3, s.taille)
    }

    @Test fun premierEtDernierGardes() {
        val s = Simplification.simplifie(pts(45.0 to 5.0, 45.0 + 0.2 * M to 5.0, 45.0 + 0.4 * M to 5.0))
        assertEquals(2, s.taille)
        assertEquals(45.0, s.lat[0], 0.0)
        assertEquals(45.0 + 0.4 * M, s.lat[1], 1e-12)
    }

    @Test fun grosTraceSansDebordementDePile() {
        val n = 2_000_000
        val p = PointsParcours(DoubleArray(n) { 45.0 + it * 2 * M }, DoubleArray(n) { 5.0 + 0.01 * sin(it / 500.0) }, DoubleArray(n) { Double.NaN })
        val debut = System.nanoTime()
        val s = Simplification.simplifie(p)
        assertTrue(s.taille in 3 until n)
        assertTrue(System.nanoTime() - debut < 30_000_000_000L)
    }

    @Test fun etapesSeTouchentEtRespectentLeMax() {
        val e = Simplification.etapes(ligne(45_000, 5.0))
        assertEquals(3, e.size)
        assertEquals(0, e.first().first)
        assertEquals(44_999, e.last().last)
        for (k in 1 until e.size) assertEquals(e[k - 1].last, e[k].first)
        for (r in e) assertTrue(r.last - r.first + 1 <= Simplification.ETAPE_MAX)
    }

    @Test fun uneSeuleEtapeQuandCaTient() {
        assertEquals(listOf(0..19_999), Simplification.etapes(ligne(20_000, 5.0)))
    }

    @Test fun resumeMonteeDescente() {
        val p = PointsParcours(doubleArrayOf(45.0, 45.0 + 1000 * M, 45.0 + 2000 * M, 45.0 + 3000 * M), DoubleArray(4) { 5.0 }, doubleArrayOf(100.0, 300.0, Double.NaN, 250.0))
        val r = Simplification.resume(p)
        assertEquals(3000.0, r.metres, 1.0)
        assertEquals(200.0, r.montee, 0.0)
        assertEquals(50.0, r.descente, 0.0)
        assertEquals(4, r.points)
    }

    @Test fun nomCourt15() {
        assertEquals("Grande Traversé", Simplification.nomCourt("Grande Traversée des Alpes"))
        assertEquals("Parcours", Simplification.nomCourt(null))
        assertEquals("Parcours", Simplification.nomCourt("   "))
    }

    @Test fun nomInvisibleRetire() {
        assertEquals("Lac Blanc", Simplification.nomCourt("Lac​ Blanc\u0007‮"))
    }

    @Test fun sinueuxEnTempsLineaire() {
        // Un zigzag de 30 m : aucun point ne peut partir. Sans fenêtres, le coût était le carré de la taille.
        val n = 200_000
        val p = PointsParcours(DoubleArray(n) { 45.0 + it * 20 * M }, DoubleArray(n) { 6.0 + if (it % 2 == 0) 0.0 else 30 * M }, DoubleArray(n) { 0.0 })
        val t0 = System.nanoTime()
        val s = Simplification.simplifie(p)
        assertTrue("trop lent", System.nanoTime() - t0 < 5_000_000_000L)
        assertEquals(n, s.taille)
    }
}
