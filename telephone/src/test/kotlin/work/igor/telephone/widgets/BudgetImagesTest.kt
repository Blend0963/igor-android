package work.igor.telephone.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MAX = 26_805_312L

class BudgetImagesTest {
    // Le cas du 21 décembre : un grand widget sur un téléphone pliable, quatre tailles à composer.
    private val pliable = listOf(380f to 470f, 600f to 470f, 380f to 470f, 600f to 300f)

    @Test fun `un petit widget garde la finesse de l'ecran`() {
        assertEquals(2.5f, BudgetImages.echelle(2.625f, listOf(250f to 180f), bourse = false, maxOctets = MAX), 0.001f)
        assertEquals(2f, BudgetImages.echelle(2f, listOf(250f to 180f), bourse = false, maxOctets = MAX), 0.001f)
    }

    @Test fun `un grand widget a plusieurs tailles reste sous la limite d'Android`() {
        val e = BudgetImages.echelle(2.625f, pliable, bourse = true, maxOctets = MAX)
        assertTrue("échelle $e", e < 2.5f)
        assertTrue("au-dessus du plancher : $e", e >= BudgetImages.PLANCHER)
        val octets = BudgetImages.octets(e, pliable, bourse = true)
        assertTrue("$octets octets pour $MAX permis", octets <= MAX * BudgetImages.PART)
    }

    @Test fun `la bande Bourse compte ses pages`() {
        val sans = BudgetImages.octets(2f, listOf(380f to 470f), bourse = false)
        val avec = BudgetImages.octets(2f, listOf(380f to 470f), bourse = true)
        assertTrue(avec > sans)
    }

    @Test fun `limite inconnue ou tailles absentes ne cassent rien`() {
        assertEquals(2.5f, BudgetImages.echelle(3f, emptyList(), bourse = true, maxOctets = MAX), 0.001f)
        assertEquals(2.5f, BudgetImages.echelle(3f, pliable, bourse = true, maxOctets = 0L), 0.001f)
        // Un écran minuscule : jamais en dessous du plancher (mieux vaut une image un peu floue que pas de widget).
        assertEquals(BudgetImages.PLANCHER, BudgetImages.echelle(3f, pliable, bourse = true, maxOctets = 1_000_000L), 0.001f)
    }
}
