package work.igor.telephone.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MAX = 26_805_312L

class BudgetImagesTest {
    // Le cas du 21 décembre : un grand widget sur un téléphone pliable, quatre tailles à composer.
    private val pliable = listOf(380f to 470f, 600f to 470f, 380f to 470f, 600f to 300f)

    @Test fun `un petit widget garde la finesse de l'ecran`() {
        val e = BudgetImages.echelles(2.625f, listOf(250f to 180f), bourse = true, maxOctets = MAX)
        assertEquals(2.5f, e.principale, 0.001f)
        assertEquals(2f, e.bourse, 0.001f)
        assertEquals(2f, BudgetImages.echelles(2f, listOf(250f to 180f), bourse = false, maxOctets = MAX).principale, 0.001f)
    }

    // Retour du 21 décembre (soir) : « très flou ». La phrase et la météo restent nettes ; la Bourse cède d'abord.
    @Test fun `un grand widget pliable garde la phrase nette et reste sous la limite`() {
        val e = BudgetImages.echelles(2.625f, pliable, bourse = true, maxOctets = MAX)
        assertTrue("phrase et météo : ${e.principale}", e.principale >= 2.2f)
        assertTrue("bourse au moins à son plancher : ${e.bourse}", e.bourse >= BudgetImages.PLANCHER_BOURSE)
        val octets = BudgetImages.octets(e, pliable, bourse = true)
        assertTrue("$octets octets pour $MAX permis", octets <= MAX * BudgetImages.PART)
    }

    @Test fun `sans bourse la phrase prend toute la place`() {
        val e = BudgetImages.echelles(2.625f, pliable, bourse = false, maxOctets = MAX)
        assertEquals(2.5f, e.principale, 0.001f)
    }

    @Test fun `la bande Bourse est comptee a sa propre echelle`() {
        val sans = BudgetImages.octets(BudgetImages.Echelles(2f, 2f), listOf(380f to 470f), bourse = false)
        val avec = BudgetImages.octets(BudgetImages.Echelles(2f, 2f), listOf(380f to 470f), bourse = true)
        val avecBasse = BudgetImages.octets(BudgetImages.Echelles(2f, 1f), listOf(380f to 470f), bourse = true)
        assertTrue(avec > avecBasse && avecBasse > sans)
    }

    @Test fun `limite inconnue ou tailles absentes ne cassent rien`() {
        assertEquals(2.5f, BudgetImages.echelles(3f, emptyList(), bourse = true, maxOctets = MAX).principale, 0.001f)
        assertEquals(2.5f, BudgetImages.echelles(3f, pliable, bourse = true, maxOctets = 0L).principale, 0.001f)
        // Un écran minuscule : jamais en dessous des planchers (mieux vaut une image un peu floue que pas de widget).
        val e = BudgetImages.echelles(3f, pliable, bourse = true, maxOctets = 1_000_000L)
        assertEquals(BudgetImages.PLANCHER, e.principale, 0.001f)
        assertEquals(BudgetImages.PLANCHER, e.bourse, 0.001f)
    }
}
