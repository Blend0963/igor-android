package work.igor.telephone.voiture

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte

/** Les sommes du badge : jamais comptées deux fois, jamais perdues sans réseau. Sommes inventées. */
class PeageBadgeTest {
    private val m = HashMap<String, String>()
    private fun file() = PeageBadge.File(m::get) { k, v -> m[k] = v }
    private val T = 1_790_000_000_000L

    @Test fun `la meme notification et la meme somme refaite ne comptent qu une fois`() {
        val p = file().ajoute("cle", 12.4, T)!!
        assertTrue(Regex("[0-9a-f]{32}").matches(p.id))
        assertNull(file().ajoute("cle", 12.4, T)); assertNull(file().ajoute("autre", 12.4, T + 60_000))
        assertNotNull(file().ajoute("cle", 6.3, T + 60_000)); assertNotNull(file().ajoute("cle", 12.4, T + 3_600_000))
        assertEquals(3, file().attendent.size)
    }

    @Test fun `sans reseau elles attendent, puis partent une seule fois`() = runBlocking {
        file().ajoute("cle", 12.4, T); file().ajoute("cle", 6.3, T)
        file().envoie { _, _, _ -> error("hors ligne") }; assertEquals(2, file().attendent.size)
        val corps = ArrayList<String>()
        val porte = Porte { _, _, b -> corps += b!!.decodeToString(); Answer(200, """{"ok":true}""") }
        file().envoie(porte); file().envoie(porte)
        assertEquals(2, corps.size); assertTrue("\"eur\":12.40" in corps[0]); assertTrue(file().attendent.isEmpty())
        assertNull(file().ajoute("cle", 12.4, T))
    }
}
