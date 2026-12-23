package work.igor.telephone.widgets

import android.graphics.BitmapFactory
import app.cash.paparazzi.Paparazzi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Retour du 23 décembre 2026 : « le widget est toujours flou ». La VRAIE image du widget (la [Toile], avec le moteur
 * graphique d'Android) fait exactement les pixels de la boîte sur l'écran, quelle que soit la finesse de l'écran et la
 * taille du widget : Android la pose alors sans la rééchantillonner.
 */
class WidgetNetTest {
    @get:Rule val paparazzi = Paparazzi()

    private val densites = listOf(2.0f, 2.625f, 3.0f, 3.5f)
    // La largeur et la hauteur (dp) de widgets 2 × 2, 4 × 2, 4 × 4, 4 × 5 et d'un widget large.
    private val tailles = listOf(166f to 166f, 330f to 180f, 340f to 390f, 373.3f to 451.4f, 392f to 474f, 660f to 200f)

    /** La boîte qu'Android pose pour [dp] : arrondie au pixel le plus proche. */
    private fun boite(dp: Float, d: Float) = (dp * d + 0.5f).toInt()

    @Test fun `la toile fait les pixels de la boite, jamais un de plus`() {
        for (d in densites) for ((l, h) in tailles) {
            val b = Toile(paparazzi.context, l, h, densite = d).image
            assertTrue("largeur à $d pour $l dp", b.width in boite(l, d) - 1..boite(l, d))
            assertTrue("hauteur à $d pour $h dp", b.height in boite(h, d) - 1..boite(h, d))
        }
    }

    @Test fun `l'image part comprimee, sans rien perdre, et legere`() {
        val t = Toile(paparazzi.context, 340f, 390f, densite = 3f)
        t.carte(16f, 16f, 308f, 200f); t.texte("Il fait 10 °C", 30f, 60f, 17f)
        val png = java.io.ByteArrayOutputStream().also { t.image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val r = BitmapFactory.decodeByteArray(png, 0, png.size)
        assertEquals(t.image.width to t.image.height, r.width to r.height)
        assertEquals(t.image.getPixel(500, 300), r.getPixel(500, 300))
        assertTrue("${png.size} octets", png.size < 1_000_000)
    }
}
