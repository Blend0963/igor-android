// Igor Connect (AGPL-3.0, voir LICENSE) : les essais des notifications du téléphone sur la montre.
package work.igor.connect.montre

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.connect.contrat.Appel
import work.igor.connect.contrat.Demande
import work.igor.connect.contrat.EtatAppel
import work.igor.connect.contrat.Notifier
import work.igor.connect.contrat.SorteDemande

class NotificationsTest {
    private val maintenant = 1_796_500_000_000L

    private suspend fun TestScope.ouvrir(montre: FausseMontre): Pair<Session, Notifications> {
        val session = Session(montre, { maintenant }, SessionTest.RangementMemoire(), backgroundScope)
        session.ouvrir()
        return session to Notifications(session)
    }

    private fun message(id: String, vararg reponses: String) = Notifier(
        id = id, app = "org.exemple.messagerie", titre = "Camille", texte = "On se retrouve à 18 h ?",
        reponses = reponses.toList(), quand = maintenant,
    )

    @Test
    fun `apres l abonnement la notification part avec son titre et son texte`() = runTest {
        val montre = FausseMontre()
        val (_, notifs) = ouvrir(montre)
        montre.abonner()
       runCurrent()
        runCurrent()
        assertTrue(montre.abonnementConfirme)
        notifs.notifier(message("n1", "Oui", "Non"))
        runCurrent()
        assertEquals(1, montre.misesAJour.size)
        assertEquals(0, montre.misesAJour[0].first) // ADD
        val n = montre.notifications.values.single()
        assertEquals("Camille", n.titre)
        assertEquals("On se retrouve à 18 h ?", n.texte)
        // Les réponses deviennent des actions personnalisées (codes 1, 2…), puis « Effacer » (98).
        assertEquals(listOf(1 to "Oui", 2 to "Non", 98 to "Effacer"), n.actions)
    }

    @Test
    fun `rien ne part avant l abonnement puis tout part`() = runTest {
        val montre = FausseMontre()
        val (_, notifs) = ouvrir(montre)
        notifs.notifier(message("n1"))
        notifs.notifier(message("n2"))
        notifs.retirer("n1")
        runCurrent()
        assertTrue(montre.trames(5033).isEmpty())
        montre.abonner()
       runCurrent()
        runCurrent()
        assertEquals(1, montre.notifications.size)
        assertEquals(1, montre.misesAJour.size)
    }

    @Test
    fun `avant l abonnement seules les 20 plus recentes sont gardees`() = runTest {
        val montre = FausseMontre()
        montre.lireNotifications = false
        val (_, notifs) = ouvrir(montre)
        for (i in 1..25) notifs.notifier(message("n$i"))
        montre.abonner()
       runCurrent()
        runCurrent()
        assertEquals(20, montre.misesAJour.size)
        assertEquals(20, montre.misesAJour.map { it.second }.toSet().size)
    }

    @Test
    fun `une notification modifiee garde son identifiant`() = runTest {
        val montre = FausseMontre()
        val (_, notifs) = ouvrir(montre)
        montre.abonner()
        runCurrent()
        notifs.notifier(message("n1"))
        notifs.notifier(message("n1").copy(texte = "Finalement 19 h"))
        runCurrent()
        assertEquals(listOf(0, 1), montre.misesAJour.map { it.first }) // ADD puis MODIFY
        assertEquals(1, montre.misesAJour.map { it.second }.toSet().size)
        assertEquals("Finalement 19 h", montre.notifications.values.single().texte)
    }

    @Test
    fun `retirer enleve la notification de la montre`() = runTest {
        val montre = FausseMontre()
        val (_, notifs) = ouvrir(montre)
        montre.abonner()
        runCurrent()
        notifs.notifier(message("n1"))
        runCurrent()
        notifs.retirer("n1")
        runCurrent()
        assertEquals(2, montre.misesAJour.last().first) // REMOVE
        assertTrue(montre.notifications.isEmpty())
    }

    @Test
    fun `la reponse 2 choisie sur la montre devient une demande`() = runTest {
        val montre = FausseMontre()
        val (_, notifs) = ouvrir(montre)
        montre.abonner()
        runCurrent()
        notifs.notifier(message("n1", "Oui", "Non", "J'arrive"))
        runCurrent()
        val demande = async(start = CoroutineStart.UNDISPATCHED) { notifs.demandes.first() }
        val id = montre.notifications.keys.single()
        montre.agir(id, 2) // CUSTOM_ACTION_2
        runCurrent()
        assertEquals(Demande(SorteDemande.Reponse, "n1", "2", "Non"), demande.await())
    }

    @Test
    fun `une action sans reponse attachee ne vise jamais une autre notification`() = runTest {
        val montre = FausseMontre()
        montre.lireNotifications = false
        val (_, notifs) = ouvrir(montre)
        montre.abonner()
        runCurrent()
        // La notification 1 a deux réponses ; la 257e n'en a aucune : son numéro brut, 257, vaut (1 shl 8) | 1.
        notifs.notifier(message("n1", "Oui", "Non"))
        for (i in 2..257) notifs.notifier(message("n$i"))
        runCurrent()
        val demande = async(start = CoroutineStart.UNDISPATCHED) { notifs.demandes.first() }
        montre.agir(257, 1) // CUSTOM_ACTION_1 sur la 257e, qui n'a pas d'action personnalisée
        runCurrent()
        // Rien n'est parti pour la 257e : la première demande reçue est celle, réelle, de la notification 1 (remise à
        // jour, car Gadgetbridge ne garde que les 64 dernières).
        notifs.notifier(message("n1", "Oui", "Non"))
        runCurrent()
        montre.agir(1, 1)
        runCurrent()
        assertEquals(Demande(SorteDemande.Reponse, "n1", "1", "Oui"), demande.await())
    }

    @Test
    fun `effacer sur la montre devient un rejet`() = runTest {
        val montre = FausseMontre()
        val (_, notifs) = ouvrir(montre)
        montre.abonner()
        runCurrent()
        notifs.notifier(message("n1", "Oui"))
        runCurrent()
        val demande = async(start = CoroutineStart.UNDISPATCHED) { notifs.demandes.first() }
        montre.agir(montre.notifications.keys.single(), 98) // DISMISS_NOTIFICATION
        runCurrent()
        assertEquals(Demande(SorteDemande.Rejet, "n1"), demande.await())
    }

    @Test
    fun `un appel sonne puis la montre le rejette ou l accepte`() = runTest {
        val montre = FausseMontre()
        val (_, notifs) = ouvrir(montre)
        montre.abonner()
        runCurrent()
        notifs.appel(Appel(EtatAppel.Sonne, "Dominique"))
        runCurrent()
        val n = montre.notifications.values.single()
        assertEquals("Dominique", n.titre)
        assertEquals(listOf(94, 97, 96), n.actions.map { it.first }) // répondre, rejeter, accepter
        val demandes = async(start = CoroutineStart.UNDISPATCHED) { notifs.demandes.take(2).toList() }
        montre.agir(n.id, 97) // REJECT_INCOMING_CALL
        montre.agir(n.id, 96) // ACCEPT_INCOMING_CALL
        runCurrent()
        assertEquals(
            listOf(Demande(SorteDemande.AppelRejete), Demande(SorteDemande.AppelAccepte)),
            demandes.await(),
        )
        notifs.appel(Appel(EtatAppel.Fini))
        runCurrent()
        assertEquals(2, montre.misesAJour.last().first) // REMOVE
    }

    @Test
    fun `un appel inconnu s affiche sans nom`() = runTest {
        val montre = FausseMontre()
        val (_, notifs) = ouvrir(montre)
        montre.abonner()
        runCurrent()
        notifs.appel(Appel(EtatAppel.Sonne))
        runCurrent()
        assertEquals("Inconnu", montre.notifications.values.single().titre)
    }
}
