package work.igor.telephone.widgets

import app.cash.paparazzi.Paparazzi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.commun.meteo.HeureMoment
import work.igor.commun.meteo.LieuMeteoMoment
import work.igor.commun.meteo.MeteoMoment

/**
 * Retour du 23 décembre 2026 : « le widget est toujours flou ». Les VRAIES images du widget (dessinées par [Dessin], avec
 * le moteur graphique d'Android) font exactement les pixels de leur boîte sur l'écran, à 2,0, 2,625, 3,0 et 3,5, pour
 * plusieurs tailles de widget : Android les pose alors sans les rééchantillonner.
 */
class WidgetNetTest {
    @get:Rule val paparazzi = Paparazzi()

    private val meteo = MeteoMoment(5.0, "Couvert", LieuMeteoMoment.MAISON, (9..20).map { HeureMoment(it, 6.0, 0.0, code = 3, jour = true) }, 7.0, null)
    private val densites = listOf(2.0f, 2.625f, 3.0f, 3.5f)
    // La largeur et la hauteur (dp) de widgets 4 × 2, 4 × 4, 4 × 5 et d'un widget large.
    private val tailles = listOf(330f to 180f, 340f to 390f, 373.3f to 451.4f, 392f to 474f, 660f to 200f)

    /** La boîte qu'Android pose pour [dp] : arrondie au pixel le plus proche. */
    private fun boite(dp: Float, d: Float) = (dp * d + 0.5f).toInt()

    @Test fun `la bande meteo fait les pixels de sa boite`() {
        for (d in densites) for ((l, h) in tailles) {
            val dessin = Dessin(paparazzi.context, densite = d)
            assertTrue(dessin.exacte)
            val largeur = l - 18f
            val hauteur = RepartitionVivant.METEO + 8f + (h - 180f) / 10f
            val b = dessin.bande(meteo, largeur, hauteur)
            assertEquals("largeur à $d pour $l dp", TailleImage.pixels(largeur, d), b.width)
            assertEquals("hauteur à $d pour $h dp", TailleImage.pixels(hauteur, d), b.height)
            assertTrue(b.width <= boite(largeur, d) && b.width >= boite(largeur, d) - 1)
            assertTrue(b.height <= boite(hauteur, d) && b.height >= boite(hauteur, d) - 1)
        }
    }

    @Test fun `la phrase fait les pixels de sa boite, en largeur comme en hauteur`() {
        val phrase = "Vous écoutez France Info Hi-Fi dans le salon. Premier rendez-vous à 10:30, Camille passe à midi."
        for (d in densites) for ((l, _) in tailles) {
            val dessin = Dessin(paparazzi.context, densite = d)
            val largeur = l - 18f - S.MARGES
            val b = dessin.phrase(phrase, "France Info", Dessin.ROUGE, largeur, 3)
            assertEquals(TailleImage.pixels(largeur, d), b.width)
            // Le widget donne à la boîte la hauteur de l'image, en dp : Android retrouve les mêmes pixels.
            val boiteDp = b.height / dessin.echelle
            assertEquals("hauteur à $d", b.height, boite(boiteDp, d))
        }
    }

    @Test fun `une page de la Bourse est a la finesse de l'ecran, plus a 2`() {
        for (d in densites) {
            val dessin = Dessin(paparazzi.context, densite = d)
            assertTrue(dessin.bourseExacte)
            val b = dessin.pageBourse("Camille Industries", "102,70 EUR", "−1,25 %", false, listOf(1.0, 2.0, 1.5, 1.2), 0, 4, 284f, 98f)
            assertEquals(TailleImage.pixels(284f, d), b.width)
            assertEquals(TailleImage.pixels(98f, d), b.height)
        }
    }

    @Test fun `reduite par la memoire, une image le dit et sera ajustee a sa boite`() {
        val dessin = Dessin(paparazzi.context, densite = 2.625f, imposee = BudgetImages.Echelles(2.625f, 1.6f))
        assertTrue(dessin.exacte)
        assertTrue(!dessin.bourseExacte)
        assertEquals(TailleImage.pixels(284f, 1.6f), dessin.pageBourse("X", "1", "0 %", null, emptyList(), 0, 1, 284f, 98f).width)
    }
}
