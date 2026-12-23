package work.igor.explorer.ecrans.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Eclairage
import work.igor.theme.Teintes
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Croquis 179 : le verre fumé des volets et de la barre du bas, selon le fond de carte. */
class VerreVoletTest {
    private fun contraste(a: Color, b: Color): Float { val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f; return max(x, y) / min(x, y) }

    @Test fun `le verre suit le fond de carte`() {
        assertEquals(FondDeCarte.JOUR, FondDeCarte.de(Eclairage.JOUR, false))
        assertEquals(FondDeCarte.JOUR, FondDeCarte.de(Eclairage.AUBE, false))
        assertEquals(FondDeCarte.NUIT, FondDeCarte.de(Eclairage.CREPUSCULE, false))
        assertEquals(FondDeCarte.NUIT, FondDeCarte.de(Eclairage.NUIT, false))
        assertEquals(FondDeCarte.NUIT, FondDeCarte.de(null, false))
        for (e in Eclairage.entries) assertEquals(FondDeCarte.SATELLITE, FondDeCarte.de(e, true))
    }

    @Test fun `sur sa carte, la plaque a la clarté du croquis en gris neutre, du haut du volet au bas de la barre`() {
        for (f in listOf(VerreVolet.FORCE_FLOU, VerreVolet.FORCE_NET)) for ((part, voulu) in listOf(0f to Color(68, 68, 68), 1f to Color(52, 52, 52))) {
            val vu = VerreVolet.JOUR.voile(part, f).compositeOver(VerreVolet.JOUR.carte)
            for ((a, b) in listOf(vu.red to voulu.red, vu.green to voulu.green, vu.blue to voulu.blue)) assertTrue("$vu au lieu de $voulu", abs(a - b) < 0.006f)
        }
    }

    @Test fun `l'ecriture se lit partout, quelle que soit la carte derriere`() {
        // Les couleurs les plus claires et les plus sombres de chaque fond (routes, parcs, eau, étiquettes).
        val cartes = mapOf(
            FondDeCarte.JOUR to listOf(Color.White, Color(247, 245, 242), Color(196, 232, 190), Color(168, 218, 245), Color(120, 124, 160)),
            FondDeCarte.NUIT to listOf(Color(20, 26, 46), Color(29, 38, 64), Color(70, 84, 120), Color(110, 120, 150)),
            FondDeCarte.SATELLITE to listOf(Color(12, 18, 14), Color(46, 50, 38), Color(150, 145, 130), Color(200, 198, 190)),
        )
        for ((fond, derriere) in cartes) {
            val v = VerreVolet.de(fond)
            for (c in derriere) for (part in listOf(0f, VerreVolet.COUTURE, 1f)) {
                val plaque = v.voile(part, VerreVolet.FORCE_FLOU).compositeOver(c)
                for ((nom, encre) in listOf("texte" to Teintes.texte, "pâle" to v.pale, "sourd" to v.sourd)) {
                    val k = contraste(encre, plaque)
                    assertTrue("$fond, $nom sur $c à $part : $k", k >= 4.5f)
                }
            }
            for (tuile in listOf(v.tuileHaut, v.tuileBas)) for (encre in listOf(v.pale, v.sourd, Teintes.rougeClair)) assertTrue("$fond, tuile : ${contraste(encre, tuile)}", contraste(encre, tuile) >= 4.5f)
        }
    }

    @Test fun `de nuit, le verre est plus sombre, et la nuit le teinte a travers`() {
        val n = VerreVolet.NUIT
        assertTrue(n.haut.luminance() < VerreVolet.JOUR.bas.luminance())
        val vu = n.voile(0f, VerreVolet.FORCE_FLOU).compositeOver(Color(29, 38, 64))
        assertTrue("un peu de bleu passe : $vu", vu.blue - vu.red in 0.01f..0.04f)
    }

    @Test fun `la matiere du verre est un gris neutre`() {
        for (v in listOf(VerreVolet.JOUR, VerreVolet.NUIT, VerreVolet.SATELLITE)) for (c in listOf(v.haut, v.bas, v.tuileHaut, v.tuileBas, v.creux)) {
            assertEquals(c.red, c.green, 0f); assertEquals(c.red, c.blue, 0f)
        }
    }
}
