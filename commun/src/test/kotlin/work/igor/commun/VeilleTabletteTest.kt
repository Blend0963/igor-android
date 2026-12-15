package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La veille de la tablette (lot 2, point 7) : allumée tant que la maison est éveillée, puis [delai] après le dernier contact. */
class VeilleTabletteTest {
    private val min = 60_000L

    @Test fun `awake house, the screen stays on`() {
        val v = VeilleTablette(5 * min)
        assertTrue(v.garderAllume(0))
        assertTrue(v.garderAllume(1_000 * min))
        assertNull(v.prochainExamen(0))
    }

    @Test fun `off order, the screen goes out at once when nobody touched it lately`() {
        val v = VeilleTablette(5 * min)
        v.ordre(EcranOrdre.ETEINT, 100 * min)
        assertFalse(v.garderAllume(100 * min))
    }

    @Test fun `off order, a recent touch keeps it on for the delay`() {
        val v = VeilleTablette(5 * min)
        v.contact(98 * min)
        v.ordre(EcranOrdre.ETEINT, 100 * min)
        assertTrue(v.garderAllume(100 * min))
        assertEquals(3 * min, v.prochainExamen(100 * min))
        assertFalse(v.garderAllume(103 * min))
        // Un toucher pendant que la maison dort : de nouveau le délai, puis la veille.
        v.contact(110 * min)
        assertTrue(v.garderAllume(114 * min))
        assertFalse(v.garderAllume(115 * min))
        assertFalse(v.maisonEveillee)
    }

    @Test fun `on order wakes the house`() {
        val v = VeilleTablette(5 * min)
        v.ordre(EcranOrdre.ETEINT, 0)
        v.ordre(EcranOrdre.ALLUME, 10 * min)
        assertTrue(v.maisonEveillee)
        assertTrue(v.garderAllume(1_000 * min))
    }

    @Test fun `standby order, a touch wakes it for good`() {
        val v = VeilleTablette(5 * min)
        v.ordre(EcranOrdre.VEILLE, 0)
        assertFalse(v.garderAllume(0))
        v.contact(20 * min)
        assertTrue(v.maisonEveillee)
        assertTrue(v.garderAllume(1_000 * min))
    }

    @Test fun `the screen order reads standby too`() {
        assertEquals(EcranOrdre.VEILLE, EcranOrdre.lis("veille"))
        assertEquals(EcranOrdre.ALLUME, EcranOrdre.lis("on"))
        assertEquals(EcranOrdre.ETEINT, EcranOrdre.lis("off"))
        assertNull(EcranOrdre.lis("demi"))
    }
}
