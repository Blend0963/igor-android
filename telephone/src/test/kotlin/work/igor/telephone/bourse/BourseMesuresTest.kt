package work.igor.telephone.bourse

import org.junit.Assert.assertEquals
import org.junit.Test

/** La courbe de la Bourse suit la largeur (19 décembre : proportions sur le pliant ouvert et en écran partagé). */
class BourseMesuresTest {
    @Test fun `la courbe garde ses proportions selon la largeur`() {
        assertEquals(160f, BourseMesures.hauteurCourbe(300f), 0.01f)   // écran partagé, écran extérieur
        assertEquals(180f, BourseMesures.hauteurCourbe(400f), 0.01f)   // téléphone
        assertEquals(292.5f, BourseMesures.hauteurCourbe(650f), 0.01f) // pliant ouvert
        assertEquals(300f, BourseMesures.hauteurCourbe(1200f), 0.01f)  // tablette
    }
}
