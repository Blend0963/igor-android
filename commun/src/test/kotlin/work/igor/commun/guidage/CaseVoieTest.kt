package work.igor.commun.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Les flèches d'une voie dans leur case (retour du 11 décembre 2026) : la case de la même taille pour toutes, jamais
 * de flèche qui touche le bord, la flèche centrée tête comprise, le même trait et la même tête pour toutes.
 */
class CaseVoieTest {
    /** Toutes les formes seules, et les combinaisons qu'on rencontre (tout droit + gauche, gauche + demi-tour…). */
    private val voies: List<List<SensVoie>> = SensVoie.entries.map { listOf(it) } + listOf(
        listOf(SensVoie.ToutDroit, SensVoie.Gauche), listOf(SensVoie.ToutDroit, SensVoie.Droite),
        listOf(SensVoie.Gauche, SensVoie.ToutDroit, SensVoie.Droite), listOf(SensVoie.DemiTour, SensVoie.Gauche),
        listOf(SensVoie.ToutDroit, SensVoie.LegerDroite), listOf(SensVoie.LegerGauche, SensVoie.ToutDroit),
        listOf(SensVoie.FortGauche, SensVoie.Gauche), listOf(SensVoie.ToutDroit, SensVoie.FortDroite),
        listOf(SensVoie.DemiTour, SensVoie.ToutDroit, SensVoie.Droite),
    )
    private val cases = listOf(40.0 to 48.0, 30.0 to 36.0, 20.0 to 24.0, 32.0 to 38.4)

    private fun points(contour: String): List<Pair<Double, Double>> =
        Regex("-?\\d*\\.?\\d+").findAll(contour).map { it.value.toDouble() }.chunked(2).map { it[0] to it[1] }.toList()

    private fun boite(d: List<Dessin>): DoubleArray {
        val p = d.flatMap { x -> x.formes.filterIsInstance<Forme.Fleche>().flatMap { points(it.contour) } }
        return doubleArrayOf(p.minOf { it.first }, p.minOf { it.second }, p.maxOf { it.first }, p.maxOf { it.second })
    }

    @Test fun `every shape stays inside its case with the margin, never touching the edge`() {
        for ((w, h) in cases) for (v in voies) {
            val m = CaseVoie.marge(w)
            val b = boite(CaseVoie.fleches(v, w, h).map { it.second })
            assertTrue("$v $w×$h : $b", b[0] >= m - 1e-6 && b[1] >= m - 1e-6 && b[2] <= w - m + 1e-6 && b[3] <= h - m + 1e-6)
            assertTrue("une marge visible : $m", m >= 4.0 - 1e-9)
        }
    }

    @Test fun `the whole arrow is centred, head included, not its stem`() {
        for ((w, h) in cases) for (v in voies) {
            val b = boite(CaseVoie.fleches(v, w, h).map { it.second })
            assertEquals("$v $w×$h centre x", w / 2, (b[0] + b[2]) / 2, 0.05)
            assertEquals("$v $w×$h centre y", h / 2, (b[1] + b[3]) / 2, 0.05)
        }
    }

    @Test fun `one stroke and one head for every arrow of a case size`() {
        for ((w, h) in cases) {
            val f = voies.flatMap { v -> CaseVoie.fleches(v, w, h).flatMap { it.second.formes.filterIsInstance<Forme.Fleche>() } }
            assertEquals("$w×$h", 1, f.map { it.trait }.distinct().size)
            assertEquals("$w×$h", 1, f.map { it.tete }.distinct().size)
            assertEquals("$w×$h", 1, f.map { it.largeurTete }.distinct().size)
            // La même proportion qu'avant : trait 4,4, tête 8 × 14 dans la grille de 32 × 36.
            assertEquals(4.4 / 8.0, f.first().trait / f.first().tete, 1e-9)
        }
    }

    @Test fun `as large as the case allows - the same visual height or width for every shape`() {
        val w = 40.0; val h = 48.0; val m = CaseVoie.marge(w)
        for (v in voies) {
            val b = boite(CaseVoie.fleches(v, w, h).map { it.second })
            val pleineLargeur = b[2] - b[0] >= w - 2 * m - 0.2
            val pleineHauteur = b[3] - b[1] >= h - 2 * m - 0.2
            assertTrue("$v : ${b[2] - b[0]} × ${b[3] - b[1]}", pleineLargeur || pleineHauteur)
        }
        // Tourner à gauche n'est plus plus petite que tout droit : même hauteur.
        val g = boite(CaseVoie.fleches(listOf(SensVoie.Gauche), w, h).map { it.second })
        val s = boite(CaseVoie.fleches(listOf(SensVoie.ToutDroit), w, h).map { it.second })
        assertEquals(s[3] - s[1], g[3] - g[1], 0.2)
    }

    @Test fun `all arrows of a lane start from the same foot, and the left is the mirror of the right`() {
        for (v in voies) {
            val pieds = CaseVoie.fleches(v, 40.0, 48.0).map { (_, d) ->
                val p = points((d.formes.single() as Forme.Fleche).contour)
                ((p.first().first + p.last().first) / 2) to ((p.first().second + p.last().second) / 2)
            }
            if (SensVoie.DemiTour !in v) for (p in pieds) {
                assertEquals("$v", pieds.first().first, p.first, 0.05); assertEquals("$v", pieds.first().second, p.second, 0.05)
            }
        }
        val g = points((CaseVoie.fleches(listOf(SensVoie.Gauche), 40.0, 48.0).single().second.formes.single() as Forme.Fleche).contour)
        val d = points((CaseVoie.fleches(listOf(SensVoie.Droite), 40.0, 48.0).single().second.formes.single() as Forme.Fleche).contour)
        assertEquals(g.minOf { it.first }, 40.0 - d.maxOf { it.first }, 0.05)
        assertEquals(g.minOf { it.second }, d.minOf { it.second }, 0.05)
    }

    @Test fun `the drawings are in the case's own units, not mirrored, in the painting order`() {
        val l = CaseVoie.fleches(listOf(SensVoie.ToutDroit, SensVoie.Gauche), 40.0, 48.0)
        assertEquals(listOf(SensVoie.ToutDroit, SensVoie.Gauche), l.map { it.first })
        for ((_, d) in l) { assertEquals(40.0, d.largeur, 0.0); assertEquals(48.0, d.hauteur, 0.0); assertTrue(!d.miroir) }
    }
}
