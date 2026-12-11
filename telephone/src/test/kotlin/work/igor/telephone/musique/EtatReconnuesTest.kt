package work.igor.telephone.musique

import org.junit.Assert.assertEquals
import org.junit.Test
import work.igor.commun.SiteException
import work.igor.commun.musique.AppareilReconnu
import work.igor.commun.musique.ClientReconnues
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

    // ----- Après « Jouer sur … » -----

    private val avant = EtatReconnues(liste = listOf(r("a"), r("b")))

    @Test fun `lecture lancee, la liste ne bouge pas, le bandeau nomme le lecteur`() {
        val (e, mot) = avant.apresJouer("a", "Enceinte du salon", null)
        assertEquals(avant, e)
        assertEquals("Lecture lancée sur Enceinte du salon", mot)
    }

    @Test fun `musique inconnue, la ligne est retiree localement`() {
        val x = SiteException(404, ClientReconnues.DEJA_PARTIE, "musique inconnue")
        val (e, mot) = avant.apresJouer("a", "Enceinte du salon", x)
        assertEquals(listOf("b"), e.liste!!.map { it.id })
        assertEquals(setOf("a"), e.retirees)
        assertEquals(listOf("b"), e.visibles().map { it.id })
        assertEquals(ClientReconnues.DEJA_PARTIE, mot)
    }

    @Test fun `site ancien ou autre refus, rien n'est efface, le refus est dit`() {
        val cas = listOf(
            SiteException(404, ClientReconnues.JOUER_PAS_ENCORE, "not found") to ClientReconnues.JOUER_PAS_ENCORE,
            SiteException(403, ClientReconnues.LECTEUR_REFUSE, "not allowed") to ClientReconnues.LECTEUR_REFUSE,
            SiteException(429, "Trop de demandes : réessayez dans une minute.") to "Trop de demandes : réessayez dans une minute.",
            SiteException(502, ClientReconnues.MAISON_INJOIGNABLE, "maison injoignable") to ClientReconnues.MAISON_INJOIGNABLE,
            java.io.IOException("x") to "Le site ne répond pas.",
        )
        for ((x, attendu) in cas) {
            val (e, mot) = avant.apresJouer("a", "Enceinte du salon", x)
            assertEquals(avant, e)
            assertEquals(attendu, mot)
        }
    }
}
