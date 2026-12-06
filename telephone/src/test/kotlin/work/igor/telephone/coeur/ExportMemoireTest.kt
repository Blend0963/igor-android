package work.igor.telephone.coeur

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** L'export de la mémoire part dans une intention : borné, pour ne jamais dépasser ce qu'Android transporte. */
class ExportMemoireTest {
    @Test fun `un export court part tel quel`() {
        assertEquals("Faits : 2\n- a\n- b", ExportMemoire.borne("Faits : 2\n- a\n- b"))
    }

    @Test fun `un export trop long est coupe, avec la mention`() {
        val t = ExportMemoire.borne("x".repeat(250_000))
        assertTrue(t.length <= ExportMemoire.MAX)
        assertTrue(t.endsWith(ExportMemoire.TRONQUE))
        assertEquals(ExportMemoire.MAX, ExportMemoire.borne("y".repeat(ExportMemoire.MAX)).length)
    }
}
