// Igor Connect (AGPL-3.0, voir LICENSE) : les notifications gardées pendant l'absence de la montre.
package work.igor.connect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.connect.contrat.Notifier

class FileNotificationsTest {
    private var maintenant = 1_796_500_000_000L
    private fun n(i: Int) = Notifier("n$i", "org.exemple", "Titre $i", "Texte", emptyList(), maintenant)

    @Test
    fun `20 au plus, les plus anciennes partent`() {
        val f = FileNotifications { maintenant }
        (1..25).forEach { f.garder(n(it)) }
        assertEquals(20, f.taille())
        assertEquals((6..25).map { "n$it" }, f.vider().map { it.id })
    }

    @Test
    fun `celles de plus de 2 h ne partent pas`() {
        val f = FileNotifications { maintenant }
        f.garder(n(1))
        maintenant += 90 * 60_000L
        f.garder(n(2))
        maintenant += 31 * 60_000L
        assertEquals(listOf("n2"), f.vider().map { it.id })
    }

    @Test
    fun `une notification retiree ne part pas`() {
        val f = FileNotifications { maintenant }
        f.garder(n(1)); f.garder(n(2))
        assertTrue(f.retirer("n1"))
        assertFalse(f.retirer("n9"))
        assertEquals(listOf("n2"), f.vider().map { it.id })
    }

    @Test
    fun `vider vide la file, et le meme identifiant remplace l ancien`() {
        val f = FileNotifications { maintenant }
        f.garder(n(1)); f.garder(n(2)); f.garder(n(1).copy(titre = "Nouveau"))
        assertEquals(listOf("n2", "n1"), f.vider().map { it.id })
        assertEquals(0, f.taille())
        assertTrue(f.vider().isEmpty())
    }
}
