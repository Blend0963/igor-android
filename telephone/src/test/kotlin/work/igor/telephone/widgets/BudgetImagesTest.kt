package work.igor.telephone.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MAX = 26_805_312L

class BudgetImagesTest {
    // Le cas du 21 décembre : un grand widget sur un téléphone pliable, quatre tailles à composer.
    private val pliable = listOf(380f to 470f, 600f to 470f, 380f to 470f, 600f to 300f)

    @Test fun `un petit widget garde la finesse de l'ecran`() {
        val e = BudgetImages.echelles(2.625f, listOf(250f to 180f), pages = 5, maxOctets = MAX)
        assertEquals(2.625f, e.principale, 0.001f)
        // (23 décembre : la Bourse n'est plus bornée à 2 ; elle prend la finesse de l'écran quand la place est là.)
        assertEquals(2.625f, e.bourse, 0.001f)
        assertEquals(2f, BudgetImages.echelles(2f, listOf(250f to 180f), pages = 0, maxOctets = MAX).principale, 0.001f)
    }

    // Retour du 21 décembre (soir) : « très flou ». La phrase et la météo restent nettes ; la Bourse cède d'abord.
    @Test fun `un grand widget pliable garde la phrase nette et reste sous la limite`() {
        val e = BudgetImages.echelles(2.625f, pliable, pages = 5, maxOctets = MAX)
        assertTrue("phrase et météo : ${e.principale}", e.principale >= 2.2f)
        assertTrue("bourse au moins à son plancher : ${e.bourse}", e.bourse >= BudgetImages.PLANCHER_BOURSE)
        val octets = BudgetImages.octets(e, pliable, pages = 5)
        assertTrue("$octets octets pour $MAX permis", octets <= MAX * BudgetImages.PART)
    }

    @Test fun `sans bourse la phrase prend toute la place`() {
        val e = BudgetImages.echelles(2.625f, pliable, pages = 0, maxOctets = MAX)
        assertEquals(2.625f, e.principale, 0.001f)
    }

    @Test fun `la bande Bourse est comptee a sa propre echelle`() {
        val sans = BudgetImages.octets(BudgetImages.Echelles(2f, 2f), listOf(380f to 470f), pages = 0)
        val avec = BudgetImages.octets(BudgetImages.Echelles(2f, 2f), listOf(380f to 470f), pages = 5)
        val avecBasse = BudgetImages.octets(BudgetImages.Echelles(2f, 1f), listOf(380f to 470f), pages = 5)
        assertTrue(avec > avecBasse && avecBasse > sans)
    }

    @Test fun `limite inconnue ou tailles absentes ne cassent rien`() {
        assertEquals(3f, BudgetImages.echelles(3f, emptyList(), pages = 5, maxOctets = MAX).principale, 0.001f)
        assertEquals(3f, BudgetImages.echelles(3f, pliable, pages = 5, maxOctets = 0L).principale, 0.001f)
        // Un écran minuscule : jamais en dessous des planchers (mieux vaut une image un peu floue que pas de widget).
        val e = BudgetImages.echelles(3f, pliable, pages = 5, maxOctets = 1_000_000L)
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
        val e = BudgetImages.echelles(2.625f, pliable, pages = 5, maxOctets = plie)
        assertTrue("phrase et météo : ${e.principale}", e.principale >= 2.2f)
    }

    // Retour du 23 décembre 2026 (« le widget est toujours flou ») : l'image d'un widget est dessinée au pixel de l'écran.
    // Écrans réels : 1080 × 2400 à 2,0 ; 1080 × 2400 à 2,625 ; 1080 × 2340 à 3,0 ; 1440 × 3120 à 3,5.
    private val ecrans = listOf(2.0f to (1080 to 2400), 2.625f to (1080 to 2400), 3.0f to (1080 to 2340), 3.5f to (1440 to 3120))
    // Les tailles d'un widget 4 × 2, 4 × 4 et 4 × 5 : portrait et paysage, comme Android les annonce.
    private val widgets = listOf(listOf(330f to 180f, 640f to 110f), listOf(340f to 390f, 660f to 200f), listOf(373f to 451f, 720f to 230f))

    @Test fun `la phrase et la meteo sont dessinees a la finesse exacte de l'ecran`() {
        for ((densite, ecran) in ecrans) for (t in widgets) for (pages in listOf(0, 2, 5)) {
            val limite = BudgetImages.limite(listOf(ecran))
            val e = BudgetImages.echelles(densite, t, pages, limite)
            assertEquals("densité $densite, widget ${t.first()}, $pages pages", densite, e.principale, 0f)
            assertTrue("la Bourse ne descend pas sous son plancher : ${e.bourse}", e.bourse >= BudgetImages.PLANCHER_BOURSE)
            assertTrue("toujours sous la limite d'Android", BudgetImages.octets(e, t, pages) <= limite * BudgetImages.PART)
        }
    }

    @Test fun `sans bourse ou avec peu de valeurs, tout est a la finesse de l'ecran`() {
        // (Un widget 4 × 5 avec la Bourse : ses pages cèdent un peu sur les écrans à 3,0, la phrase et la météo jamais.)
        for ((densite, ecran) in ecrans) for (t in widgets.take(2)) for (pages in listOf(0, 1)) {
            val e = BudgetImages.echelles(densite, t, pages, BudgetImages.limite(listOf(ecran)))
            assertEquals(densite, e.principale, 0f)
            assertEquals(densite, e.bourse, 0f)
        }
    }

    @Test fun `l'image fait la taille en pixels de sa boite, jamais un pixel de plus`() {
        for (densite in listOf(2.0f, 2.625f, 3.0f, 3.5f)) for (dp in listOf(1f, 22f, 46f, 84.5f, 322f, 355f, 373.3f, 451f)) {
            val px = TailleImage.pixels(dp, densite)
            // La boîte que pose Android pour [dp] : arrondie au pixel le plus proche. L'image y tient sans être réduite ni agrandie.
            val boite = (dp * densite + 0.5f).toInt()
            assertTrue("$dp dp à $densite : $px px pour une boîte de $boite", px == boite || px == boite - 1)
            assertTrue(px >= 1)
        }
        assertEquals(979, TailleImage.pixels(373f, 2.625f))
        assertEquals(1050, TailleImage.pixels(350f, 3.0f))
        assertEquals(700, TailleImage.pixels(350f, 2.0f))
    }

    @Test fun `une image a la finesse de l'ecran est posee sans etre etiree`() {
        assertTrue(TailleImage.exacte(2.625f, 2.625f))
        assertTrue(TailleImage.exacte(3.5f, 3.5f))
        // Réduite par la mémoire permise : elle doit être agrandie pour remplir sa boîte (et le widget le sait).
        assertFalse(TailleImage.exacte(2.1f, 2.625f))
    }

    @Test fun `un ecran tres dense n'est plus plafonne a 2,5`() {
        assertEquals(3f, BudgetImages.echelles(3f, listOf(250f to 180f), pages = 0, maxOctets = MAX).principale, 0.001f)
    }
}
