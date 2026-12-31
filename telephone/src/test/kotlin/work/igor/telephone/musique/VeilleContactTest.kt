package work.igor.telephone.musique

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VeilleContactTest {
    @Test fun `la derniere lecture ne vaut qu'une minute, et pour le meme demarrage`() {
        assertTrue(VeilleContact.recent("4;1000", "4", 60_000))
        assertFalse(VeilleContact.recent("4;1000", "4", 61_000))
        assertFalse(VeilleContact.recent("4;1000", "5", 2_000))
        assertFalse(VeilleContact.recent("4;9000", "4", 2_000))
        for (g in listOf(null, "", "4", "4;x")) assertFalse(VeilleContact.recent(g, "4", 2_000))
    }
}
