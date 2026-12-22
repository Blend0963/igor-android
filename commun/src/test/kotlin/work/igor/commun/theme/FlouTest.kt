package work.igor.commun.theme

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FlouTest {
    private val noir = 0xFF000000.toInt()
    private val blanc = 0xFFFFFFFF.toInt()
    private fun rouge(p: Int) = p shr 16 and 0xFF
    private fun vert(p: Int) = p shr 8 and 0xFF
    private fun bleu(p: Int) = p and 0xFF

    @Test fun `une image unie reste unie`() {
        val uni = 0xFF4A7BC2.toInt()
        val p = IntArray(40 * 30) { uni }
        Flou(40, 30).floute(p, rayon = 4, saturation = 1f)
        assertTrue(p.all { it == uni })
    }

    @Test fun `un gris uni reste le meme gris quand on sature`() {
        val gris = 0xFF808080.toInt()
        val p = IntArray(20 * 20) { gris }
        Flou(20, 20).floute(p, rayon = 3, saturation = 1.4f)
        assertTrue(p.all { it == gris })
    }

    @Test fun `un point blanc s'etale symetriquement et garde sa lumiere`() {
        val l = 41; val h = 41
        val p = IntArray(l * h) { noir }
        p[20 * l + 20] = blanc
        Flou(l, h).floute(p, rayon = 3, saturation = 1f)
        // Symétrie gauche-droite, haut-bas et par la diagonale.
        for (y in 0 until h) for (x in 0 until l) {
            assertEquals(p[y * l + x], p[y * l + (l - 1 - x)])
            assertEquals(p[y * l + x], p[(h - 1 - y) * l + x])
            assertEquals(p[y * l + x], p[x * l + y])
        }
        // Il s'est étalé : le centre n'est plus blanc, ses voisins ne sont plus noirs, et le centre reste le plus clair.
        assertTrue(rouge(p[20 * l + 20]) in 1..254)
        assertTrue(rouge(p[20 * l + 23]) > 0)
        assertTrue(p.all { rouge(it) <= rouge(p[20 * l + 20]) })
        // Trois passes de rayon 3 : rien au-delà de 9 pixels du point.
        assertEquals(noir, p[20 * l + 30])
        // La lumière se conserve, à l'arrondi près (un demi-niveau par pixel touché au plus).
        val somme = p.sumOf { rouge(it) }
        assertTrue("somme $somme", kotlin.math.abs(somme - 255) <= 19 * 19 / 2)
        assertTrue("somme $somme", kotlin.math.abs(somme - 255) <= 40)
    }

    @Test fun `le rayon zero ne change rien`() {
        val p = IntArray(12 * 7) { 0xFF000000.toInt() or (it * 2654435761L).toInt().and(0xFFFFFF) }
        val avant = p.copyOf()
        Flou(12, 7).floute(p, rayon = 0, saturation = 1f)
        assertArrayEquals(avant, p)
    }

    @Test fun `les bords ne debordent pas`() {
        // Une colonne blanche collée au bord gauche : elle ne ressort ni à droite ni sur la ligne d'à côté.
        val l = 30; val h = 10
        val p = IntArray(l * h) { if (it % l == 0) blanc else noir }
        Flou(l, h).floute(p, rayon = 2, saturation = 1f)
        for (y in 0 until h) {
            assertEquals(noir, p[y * l + l - 1])
            assertTrue(rouge(p[y * l]) > rouge(p[y * l + 3]))
        }
        // Toutes les lignes sont pareilles (la colonne est unie de haut en bas : le bord répète son pixel).
        for (y in 1 until h) for (x in 0 until l) assertEquals(p[x], p[y * l + x])
    }

    @Test fun `l'alpha reste opaque et les couleurs restent dans leurs bornes`() {
        val p = IntArray(16 * 16) { if (it % 3 == 0) 0x00FF0000 else 0x8000FFFF.toInt() }
        Flou(16, 16).floute(p, rayon = 2, saturation = 1.4f)
        assertTrue(p.all { it ushr 24 == 0xFF })
    }

    @Test fun `saturer ecarte les couleurs de leur gris`() {
        val p = IntArray(4) { 0xFF8060A0.toInt() }
        Flou(2, 2).floute(p, rayon = 0, saturation = 1.4f)
        val c = p[0]
        // Le canal le plus fort monte, le plus faible descend ; la teinte ne s'inverse pas.
        assertTrue(bleu(c) > 0xA0); assertTrue(vert(c) < 0x60); assertTrue(bleu(c) > rouge(c) && rouge(c) > vert(c))
    }

    @Test fun `le rayon qui vaut un flou gaussien`() {
        // Trois boîtes de rayon r valent un flou gaussien d'écart-type racine(((2r+1)² - 1) / 4).
        assertEquals(0, Flou.rayonPour(0.0))
        assertEquals(2, Flou.rayonPour(2.25))
        assertEquals(6, Flou.rayonPour(6.2))
        assertEquals(1, Flou.rayonPour(0.9))
    }
}
