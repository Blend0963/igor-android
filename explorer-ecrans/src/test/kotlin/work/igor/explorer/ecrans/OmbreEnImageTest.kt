package work.igor.explorer.ecrans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.explorer.ecrans.sport.OmbreEnImage

/** Les ombres d'Igor Sport posées en image : une seule image pour toutes les pièces d'un même rayon. */
class OmbreEnImageTest {
    private fun relief(l: Int, h: Int) = OmbreEnImage.coupe(l, h, 12f, 27f, 0f, 60f)

    @Test fun `deux cartes de tailles differentes partagent la meme image`() {
        assertEquals(relief(1000, 220), relief(700, 400)); assertEquals(relief(220, 1000), relief(400, 700))
        assertTrue(relief(1000, 220).petite < 220)
    }

    @Test fun `l'arrondi et le fondu restent entiers de chaque cote du point etire`() {
        for (d in listOf(12f, -9f, 0f)) for (rayon in listOf(20f, 60f)) for (etendue in listOf(0f, -30f)) {
            val k = OmbreEnImage.coupe(1000, 600, d, 90f, etendue, rayon)
            assertTrue(k.point >= rayon); assertTrue(k.petite - k.point - 1 >= rayon)
            assertTrue(k.point >= d - etendue + 90f); assertTrue(k.petite - k.point - 1 >= -d - etendue + 90f)
        }
    }

    @Test fun `une petite piece n'est pas etiree`() = assertEquals(OmbreEnImage.Coupe(90, -1), relief(90, 90))
}
