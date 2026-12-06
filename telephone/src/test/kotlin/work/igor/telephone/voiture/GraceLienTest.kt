package work.igor.telephone.voiture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.LinkStatus
import work.igor.voiture.ecrans.EtatLien

/** Le délai de grâce du lien : une coupure courte ne se voit pas, une vraie panne se voit au bout de 20 s. */
class GraceLienTest {
    private val t0 = 1_000_000L

    private fun enDirect() = GraceLien().also { assertEquals(EtatLien.EnDirect, it.lien(t0, true, LinkStatus.Connected, null, 0)) }

    @Test fun `a short cut of the stream is not shown`() {
        val g = enDirect()
        assertEquals(EtatLien.EnDirect, g.lien(t0 + 1_000, true, LinkStatus.Waiting, null, 0))
        assertTrue(g.enGrace(t0 + 1_000))
        assertEquals(EtatLien.EnDirect, g.lien(t0 + 5_000, true, LinkStatus.Connecting, null, 0))
        assertEquals(EtatLien.EnDirect, g.lien(t0 + 19_999, true, LinkStatus.Waiting, null, 0))
        // Le flux revient : rien ne s'est vu, la coupure est oubliée.
        assertEquals(EtatLien.EnDirect, g.lien(t0 + 20_500, true, LinkStatus.Connected, null, 0))
        assertNull(g.coupeDepuis)
        assertFalse(g.enGrace(t0 + 20_500))
    }

    @Test fun `twenty seconds of continuous cut is a real outage, and the return is immediate`() {
        val g = enDirect()
        g.lien(t0 + 1_000, true, LinkStatus.Waiting, null, 0)
        assertEquals(EtatLien.HorsLigne, g.lien(t0 + 21_000, true, LinkStatus.Waiting, null, 0))
        assertEquals(t0 + 1_000, g.coupeDepuis)
        assertEquals(EtatLien.HorsLigne, g.lien(t0 + 600_000, true, LinkStatus.Connecting, null, 0))
        assertEquals(EtatLien.EnDirect, g.lien(t0 + 600_001, true, LinkStatus.Connected, null, 0))
        // Une nouvelle coupure courte a de nouveau sa grâce.
        assertEquals(EtatLien.EnDirect, g.lien(t0 + 610_000, true, LinkStatus.Waiting, null, 0))
    }

    @Test fun `one failed send no longer beats an open stream, two in a row for 20 s do`() {
        val g = enDirect()
        assertEquals(EtatLien.EnDirect, g.lien(t0 + 1_000, true, LinkStatus.Connected, false, 1))
        assertEquals(EtatLien.EnDirect, g.lien(t0 + 2_000, true, LinkStatus.Connected, false, 2))
        assertEquals(EtatLien.EnDirect, g.lien(t0 + 21_000, true, LinkStatus.Connected, false, 15))
        assertEquals(EtatLien.HorsLigne, g.lien(t0 + 22_001, true, LinkStatus.Connected, false, 16))
        // Un envoi qui passe : en direct tout de suite.
        assertEquals(EtatLien.EnDirect, g.lien(t0 + 23_000, true, LinkStatus.Connected, true, 0))
    }

    @Test fun `a send that arrives keeps the link alive without the stream`() {
        val g = GraceLien()
        assertEquals(EtatLien.EnDirect, g.lien(t0, true, LinkStatus.Off, true, 0))
        assertEquals(EtatLien.EnDirect, g.lien(t0 + 60_000, true, LinkStatus.Waiting, true, 0))
    }

    @Test fun `nothing is held before the first connection, nor after a refusal, nor unpaired`() {
        val g = GraceLien()
        assertEquals(EtatLien.HorsLigne, g.lien(t0, true, LinkStatus.Connecting, null, 0))
        val r = enDirect()
        assertEquals(EtatLien.HorsLigne, r.lien(t0 + 1_000, true, LinkStatus.Refused, null, 0))
        assertEquals(EtatLien.NonAppaire, r.lien(t0 + 2_000, false, LinkStatus.Connected, true, 0))
        // Ré-appairé : comme au démarrage.
        assertEquals(EtatLien.HorsLigne, r.lien(t0 + 3_000, true, LinkStatus.Connecting, null, 0))
    }

    @Test fun `the phone's silence only runs while the stream is open`() {
        assertEquals(30_000L, GraceLien.silenceTelephone(t0 + 30_000, t0, null))
        // Le flux rouvert il y a 5 s après une longue coupure : 5 s de silence, pas 200.
        assertEquals(5_000L, GraceLien.silenceTelephone(t0 + 200_000, t0, t0 + 195_000))
        assertEquals(10_000L, GraceLien.silenceTelephone(t0 + 210_000, t0 + 200_000, t0 + 195_000))
    }
}
