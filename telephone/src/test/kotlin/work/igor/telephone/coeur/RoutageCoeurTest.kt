package work.igor.telephone.coeur

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.commun.Ouvre
import work.igor.telephone.ONGLET_AGENDA
import work.igor.telephone.ONGLET_NOTES
import work.igor.telephone.Ouverture

/** 21 déc. : l'écran d'Igor garde Fils, Mémoire, Rappels et Coûts ; Agenda et Notes s'ouvrent dans les onglets du tableau. */
class RoutageCoeurTest {
    @Test fun lAdministrateurVoitFilsMemoireRappelsCouts() =
        assertEquals(listOf(OngletCoeur.FILS, OngletCoeur.MEMOIRE, OngletCoeur.RAPPELS, OngletCoeur.COUTS), OngletCoeur.visibles(true))

    @Test fun lesAutresNeVoientQueLesFils() = assertEquals(listOf(OngletCoeur.FILS), OngletCoeur.visibles(false))

    @Test fun uneNoteVaALOngletNotes() {
        val o = Ouverture(Ouvre.Note("n1"), false)
        assertEquals(ONGLET_NOTES, DemandesCoeur.page(o, admin = false))
        assertEquals(ONGLET_NOTES, DemandesCoeur.page(o, admin = true))
    }

    @Test fun lAgendaVaALOngletAgendaPourLAdministrateurSeulement() {
        val o = Ouverture(null, nouveau = true)
        assertEquals(ONGLET_AGENDA, DemandesCoeur.page(o, admin = true))
        assertNull(DemandesCoeur.page(o, admin = false))
    }

    @Test fun laNavigationEstConsommeeAPart() {
        val d = DemandesCoeur()
        val o = work.igor.telephone.OuvertureDemandee(Ouverture(Ouvre.Note("n1"), false))
        d.demander(o)
        d.servie(o)
        assertEquals(o, d.aMontrer)
        d.montree(o)
        assertNull(d.aMontrer)
    }
}
