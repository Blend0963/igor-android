package work.igor.telephone.musique

import org.junit.Assert.assertEquals
import org.junit.Test
import work.igor.commun.musique.AppareilReconnu
import work.igor.commun.musique.Reconnue

/** Ce que la carte et la page montrent : sans les lignes balayées (en attente de « Annuler ») ni supprimées. */
class EtatReconnuesTest {
    private fun r(id: String) = Reconnue(id, 0, "T", "A", null, null, null, AppareilReconnu.TELEPHONE, 1)

    @Test fun `les lignes balayees et supprimees ne se montrent pas`() {
        val e = EtatReconnues(liste = listOf(r("a"), r("b"), r("c")), masques = setOf("b"), retirees = setOf("c"))
        assertEquals(listOf("a"), e.visibles().map { it.id })
        // La page applique le même masque à sa propre liste (recherche, filtre).
        assertEquals(listOf("d"), e.visibles(listOf(r("b"), r("d"))).map { it.id })
        assertEquals(emptyList<Reconnue>(), EtatReconnues().visibles())
    }
}
