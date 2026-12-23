package work.igor.liaison

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.liaison.ResultatLiaison
import work.igor.compagnon.Bloc
import work.igor.compagnon.Genre

/** Ce que dit l'écran de Liaison, selon l'état du téléphone (croquis 185). */
class EcranLiaisonTest {
    private val pret = EtatLiaison(igor = true, bluetooth = true, proximite = true)
    private fun tete(e: EtatLiaison) = ecranLiaison(e).first() as Bloc.Tete
    private fun lignes(e: EtatLiaison) = (ecranLiaison(e).first { it is Bloc.Etats } as Bloc.Etats).lignes
    private fun boutons(e: EtatLiaison) = ecranLiaison(e).filterIsInstance<Bloc.Bouton>()

    @Test fun `ready - green, only the trial button`() {
        assertEquals("Prête", tete(pret).etat); assertTrue(tete(pret).bien)
        assertEquals(listOf(ESSAI), boutons(pret).map { it.geste })
        assertTrue(lignes(pret).all { it.bien })
    }

    @Test fun `bluetooth off is not a fault of Liaison - it is there to turn it on`() {
        val e = pret.copy(bluetooth = false)
        assertTrue(tete(e).bien)
        assertEquals("Éteint", lignes(e)[1].valeur); assertFalse(lignes(e)[1].bien)
    }

    @Test fun `missing permission - amber, and the button that opens it comes first`() {
        val e = pret.copy(proximite = false)
        assertEquals("Il manque une autorisation", tete(e).etat); assertFalse(tete(e).bien)
        assertEquals(listOf(AUTORISATIONS, ESSAI), boutons(e).map { it.geste })
        assertEquals(Genre.Principal, boutons(e).first().genre)
    }

    @Test fun `below Android 12 the nearby permission does not exist - no line`() {
        val e = pret.copy(proximite = null)
        assertTrue(tete(e).bien)
        assertEquals(listOf("Igor", "Bluetooth"), lignes(e).map { it.nom })
    }

    @Test fun `Igor absent, or from another publication - and how to repair it`() {
        assertEquals("Igor est absente de ce téléphone", tete(pret.copy(igor = null)).etat)
        val autre = pret.copy(igor = false)
        assertEquals("Igor n'est pas autorisée", tete(autre).etat)
        assertTrue(ecranLiaison(autre).any { it is Bloc.Texte && it.alerte && "même signature" in it.texte })
    }

    @Test fun `last order and trial result`() {
        val e = pret.copy(dernier = DernierOrdre("Se connecter à la voiture", ResultatLiaison.NonAppaire, "08:12"), essai = "Essai : accepté.")
        val l = ecranLiaison(e).filterIsInstance<Bloc.Etats>()[1].lignes
        assertEquals("08:12", l[0].valeur)
        assertEquals("La voiture n'est pas appairée à ce téléphone", l[1].valeur); assertFalse(l[1].bien)
        assertTrue(ecranLiaison(e).last() == Bloc.Texte("Essai : accepté.", alerte = true))
    }
}
