package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** L'ordre « ecran » du cœur lit aussi « veille » (le bouton du mur). */
class EcranOrdreTest {
    @Test fun `the screen order reads standby too`() {
        assertEquals(EcranOrdre.VEILLE, EcranOrdre.lis("veille"))
        assertEquals(EcranOrdre.ALLUME, EcranOrdre.lis("on"))
        assertEquals(EcranOrdre.ETEINT, EcranOrdre.lis("off"))
        assertNull(EcranOrdre.lis("demi"))
    }
}
