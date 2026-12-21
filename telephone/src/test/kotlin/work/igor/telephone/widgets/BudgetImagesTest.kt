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
        assertEquals(2.625f, e.principale, 0.001f)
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
        assertEquals(2.56f, e.principale, 0.01f)
    }

    @Test fun `la bande Bourse est comptee a sa propre echelle`() {
        val sans = BudgetImages.octets(BudgetImages.Echelles(2f, 2f), listOf(380f to 470f), bourse = false)
        val avec = BudgetImages.octets(BudgetImages.Echelles(2f, 2f), listOf(380f to 470f), bourse = true)
        val avecBasse = BudgetImages.octets(BudgetImages.Echelles(2f, 1f), listOf(380f to 470f), bourse = true)
        assertTrue(avec > avecBasse && avecBasse > sans)
    }

    @Test fun `limite inconnue ou tailles absentes ne cassent rien`() {
        assertEquals(3f, BudgetImages.echelles(3f, emptyList(), bourse = true, maxOctets = MAX).principale, 0.001f)
        assertEquals(3f, BudgetImages.echelles(3f, pliable, bourse = true, maxOctets = 0L).principale, 0.001f)
        // Un écran minuscule : jamais en dessous des planchers (mieux vaut une image un peu floue que pas de widget).
        val e = BudgetImages.echelles(3f, pliable, bourse = true, maxOctets = 1_000_000L)
        assertEquals(BudgetImages.PLANCHER, e.principale, 0.001f)
        assertEquals(BudgetImages.PLANCHER, e.bourse, 0.001f)
    }

    // Retour du 21 décembre (nuit) : encore flou, téléphone plié. Android compte sa limite sur le PLUS GRAND écran
    // (26 805 312 = 6 × 2076 × 2152, l'écran intérieur) ; l'écran extérieur ne doit pas réduire le budget.
    @Test fun `la limite est celle du plus grand ecran connu`() {
        assertEquals(MAX, BudgetImages.limite(listOf(1080 to 2424, 2076 to 2152)))
        assertEquals(MAX, BudgetImages.limite(listOf(1080 to 2424), dejaVue = MAX))
        assertEquals(6L * 1080 * 2424, BudgetImages.limite(listOf(1080 to 2424)))
        assertEquals(0L, BudgetImages.limite(emptyList()))
    }

    @Test fun `plie, la phrase et la meteo restent nettes`() {
        val plie = BudgetImages.limite(listOf(1080 to 2424, 2076 to 2152))
        val e = BudgetImages.echelles(2.625f, pliable, bourse = true, maxOctets = plie)
        assertTrue("phrase et météo : ${e.principale}", e.principale >= 2.2f)
    }

    @Test fun `un ecran tres dense n'est plus plafonne a 2,5`() {
        assertEquals(3f, BudgetImages.echelles(3f, listOf(250f to 180f), bourse = false, maxOctets = MAX).principale, 0.001f)
    }
}
