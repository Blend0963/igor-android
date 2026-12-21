package work.igor.telephone.coeur

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.telephone.Ouverture
import work.igor.telephone.OuvertureDemandee
import work.igor.commun.Ouvre

/** Bug du 21 déc. : « Discussions » ramenait sur l'Agenda, parce qu'une ouverture d'agenda déjà servie restait en attente. */
class DemandesCoeurTest {
    private val agenda = OuvertureDemandee(Ouverture(null, nouveau = true))

    @Test fun uneOuvertureServieNeSeRejouePas() {
        val d = DemandesCoeur()
        d.demander(agenda)
        assertEquals(agenda, d.enAttente)
        d.servie(agenda)
        assertNull(d.enAttente)
    }

    @Test fun discussionsOublieUneOuvertureEnAttente() {
        val d = DemandesCoeur()
        d.demander(agenda)
        d.ouvrirFils()
        assertNull(d.enAttente)
    }

    @Test fun uneAncienneOuvertureServieNEfacePasLaNouvelle() {
        val d = DemandesCoeur()
        val note = OuvertureDemandee(Ouverture(Ouvre.Note("n1"), false))
        d.demander(agenda)
        d.demander(note)
        d.servie(agenda)
        assertEquals(note, d.enAttente)
    }
}
