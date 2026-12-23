package work.igor.telephone

import org.junit.Assert.assertEquals
import org.junit.Test

/** L'écran de démarrage d'Android s'efface en un fondu court ; aucun si les animations sont supprimées. */
class FonduDemarrageTest {
    @Test fun `le fondu dure 300 ms, et rien si les animations sont supprimees`() {
        assertEquals(300L, dureeFondu(reduit = false))
        assertEquals(0L, dureeFondu(reduit = true))
    }
}
