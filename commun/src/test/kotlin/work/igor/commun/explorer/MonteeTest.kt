package work.igor.commun.explorer

import org.junit.Assert.assertEquals
import org.junit.Test
import work.igor.commun.liaison.OrdreLiaison
import work.igor.commun.liaison.ResultatLiaison

/**
 * La montée en voiture : posé sur le socle (chargeur sans fil) ET (la voiture tourne OU l'autoradio est en ligne) →
 * le Bluetooth allumé, puis la connexion à l'appareil de la voiture ; une seule chaîne par montée sur le socle.
 */
class MonteeTest {
    private val base = EntreesMontee(voulu = true, surSocle = false, voitureEnMarche = false, autoradioEnLigne = false,
        bluetooth = true, connecte = false, liaison = true)

    private fun m() = MonteeVoiture()

    @Test fun `nothing until the phone is on the dock AND the car runs or the head unit is online`() {
        val m = m()
        assertEquals(emptyList<GesteMontee>(), m.etat(base.copy(surSocle = true), 0))
        assertEquals(emptyList<GesteMontee>(), m.etat(base.copy(autoradioEnLigne = true), 1_000))
        assertEquals(emptyList<GesteMontee>(), m.etat(base.copy(voitureEnMarche = true), 2_000))
        assertEquals(listOf(GesteMontee.Connecte), m.etat(base.copy(surSocle = true, autoradioEnLigne = true), 3_000))
        assertEquals(PhaseMontee.Connexion, m.phase)
    }

    @Test fun `the car running is enough too (an old site sends no head unit event)`() {
        val m = m()
        assertEquals(listOf(GesteMontee.Connecte), m.etat(base.copy(surSocle = true, voitureEnMarche = true), 0))
    }

    @Test fun `the setting off, or no car device chosen (voulu false), does nothing`() {
        val m = m()
        assertEquals(emptyList<GesteMontee>(), m.etat(base.copy(voulu = false, surSocle = true, voitureEnMarche = true, bluetooth = false), 0))
        assertEquals(PhaseMontee.Repos, m.phase)
    }

    @Test fun `Bluetooth off - Liaison switches it on, then connects once it is on`() {
        val m = m()
        val e = base.copy(surSocle = true, voitureEnMarche = true, bluetooth = false)
        assertEquals(listOf(GesteMontee.Allume), m.etat(e, 0))
        assertEquals(PhaseMontee.Allumage, m.phase)
        assertEquals(emptyList<GesteMontee>(), m.resultat(OrdreLiaison.Allume, ResultatLiaison.Ok, 200))
        assertEquals(listOf(GesteMontee.Connecte), m.etat(e.copy(bluetooth = true), 2_000))
        // La connexion arrive : dans la voiture.
        assertEquals(emptyList<GesteMontee>(), m.etat(e.copy(bluetooth = true, connecte = true), 5_000))
        assertEquals(PhaseMontee.Connecte, m.phase)
    }

    @Test fun `already connected to the car - nothing at all`() {
        val m = m()
        assertEquals(emptyList<GesteMontee>(), m.etat(base.copy(surSocle = true, voitureEnMarche = true, connecte = true), 0))
        assertEquals(PhaseMontee.Connecte, m.phase)
        // Déconnecté ensuite sur le socle (l'utilisateur, la voiture) : pas de nouvelle chaîne.
        assertEquals(emptyList<GesteMontee>(), m.etat(base.copy(surSocle = true, voitureEnMarche = true), 1_000))
        assertEquals(emptyList<GesteMontee>(), m.tic(10 * 60_000))
    }

    @Test fun `no connection within 30 s - a second try 10 s later, then the notification`() {
        val m = m()
        val e = base.copy(surSocle = true, autoradioEnLigne = true)
        assertEquals(listOf(GesteMontee.Connecte), m.etat(e, 0))
        assertEquals(emptyList<GesteMontee>(), m.tic(MonteeVoiture.ATTENTE_MS - 1))
        assertEquals(emptyList<GesteMontee>(), m.tic(MonteeVoiture.ATTENTE_MS))
        assertEquals(PhaseMontee.Pause, m.phase)
        val second = MonteeVoiture.ATTENTE_MS + MonteeVoiture.ENTRE_ESSAIS_MS
        assertEquals(listOf(GesteMontee.Connecte), m.tic(second))
        assertEquals(listOf(GesteMontee.NonConnecte), m.tic(second + MonteeVoiture.ATTENTE_MS))
        assertEquals(PhaseMontee.Echec, m.phase)
        // Plus rien ensuite : pas de boucle.
        assertEquals(emptyList<GesteMontee>(), m.tic(second + 10 * MonteeVoiture.ATTENTE_MS))
        assertEquals(emptyList<GesteMontee>(), m.etat(e, second + 11 * MonteeVoiture.ATTENTE_MS))
    }

    @Test fun `the car connects after the notification - it is taken back`() {
        val m = m()
        val e = base.copy(surSocle = true, autoradioEnLigne = true)
        m.etat(e, 0)
        m.resultat(OrdreLiaison.Connecte, ResultatLiaison.NonAppaire, 100)
        assertEquals(PhaseMontee.Echec, m.phase)
        assertEquals(listOf(GesteMontee.Efface), m.etat(e.copy(connecte = true), 60_000))
        assertEquals(PhaseMontee.Connecte, m.phase)
    }

    @Test fun `not paired or unknown - no retry, the notification at once`() {
        for (r in listOf(ResultatLiaison.NonAppaire, ResultatLiaison.Inconnu)) {
            val m = m()
            m.etat(base.copy(surSocle = true, autoradioEnLigne = true), 0)
            assertEquals(r.mot, listOf(GesteMontee.NonConnecte), m.resultat(OrdreLiaison.Connecte, r, 100))
            assertEquals(emptyList<GesteMontee>(), m.tic(10 * 60_000))
        }
    }

    @Test fun `connection refused by Android - Android may still connect by itself, so wait for the delay`() {
        val m = m()
        m.etat(base.copy(surSocle = true, autoradioEnLigne = true), 0)
        assertEquals(emptyList<GesteMontee>(), m.resultat(OrdreLiaison.Connecte, ResultatLiaison.ConnexionRefusee, 100))
        assertEquals(PhaseMontee.Connexion, m.phase)
    }

    @Test fun `Liaison refuses to switch Bluetooth on - Android's own request, by a notification`() {
        val m = m()
        val e = base.copy(surSocle = true, voitureEnMarche = true, bluetooth = false)
        m.etat(e, 0)
        assertEquals(listOf(GesteMontee.DemandeAllumage), m.resultat(OrdreLiaison.Allume, ResultatLiaison.BluetoothRefuse, 100))
        assertEquals(PhaseMontee.DemandeUtilisateur, m.phase)
        // La personne l'allume : la notification part, la connexion est demandée.
        assertEquals(listOf(GesteMontee.Efface, GesteMontee.Connecte), m.etat(e.copy(bluetooth = true), 20_000))
    }

    @Test fun `Bluetooth still off after the delay - Android's own request`() {
        val m = m()
        m.etat(base.copy(surSocle = true, voitureEnMarche = true, bluetooth = false), 0)
        assertEquals(listOf(GesteMontee.DemandeAllumage), m.tic(MonteeVoiture.ALLUMAGE_MS))
        // Personne ne répond : abandonné sans bruit.
        assertEquals(listOf(GesteMontee.Efface), m.tic(MonteeVoiture.ALLUMAGE_MS + MonteeVoiture.DEMANDE_MS))
        assertEquals(PhaseMontee.Echec, m.phase)
    }

    @Test fun `without Liaison - Android's request to switch on, then Android's own connection, then the notification`() {
        val m = m()
        val e = base.copy(surSocle = true, voitureEnMarche = true, bluetooth = false, liaison = false)
        assertEquals(listOf(GesteMontee.DemandeAllumage), m.etat(e, 0))
        assertEquals(listOf(GesteMontee.Efface), m.etat(e.copy(bluetooth = true), 5_000))
        assertEquals(PhaseMontee.Attente, m.phase)
        assertEquals(emptyList<GesteMontee>(), m.tic(5_000 + MonteeVoiture.ATTENTE_MS))
        assertEquals(emptyList<GesteMontee>(), m.tic(5_000 + MonteeVoiture.ATTENTE_MS + MonteeVoiture.ENTRE_ESSAIS_MS))
        assertEquals(listOf(GesteMontee.NonConnecte), m.tic(5_000 + 2 * MonteeVoiture.ATTENTE_MS + MonteeVoiture.ENTRE_ESSAIS_MS))
    }

    @Test fun `without Liaison, Bluetooth on - only wait for Android's connection`() {
        val m = m()
        assertEquals(emptyList<GesteMontee>(), m.etat(base.copy(surSocle = true, voitureEnMarche = true, liaison = false), 0))
        assertEquals(PhaseMontee.Attente, m.phase)
    }

    @Test fun `Bluetooth switched off by the person once connected - not switched on again before the next time on the dock`() {
        val m = m()
        val e = base.copy(surSocle = true, voitureEnMarche = true)
        m.etat(e, 0)
        m.etat(e.copy(connecte = true), 3_000)
        assertEquals(emptyList<GesteMontee>(), m.etat(e.copy(bluetooth = false), 600_000))
        // Le téléphone glisse un instant hors du socle : ce n'est pas une nouvelle montée.
        assertEquals(emptyList<GesteMontee>(), m.etat(e.copy(bluetooth = false, surSocle = false), 601_000))
        assertEquals(emptyList<GesteMontee>(), m.etat(e.copy(bluetooth = false), 601_000 + MonteeVoiture.QUITTE_MS - 1))
        // Vraiment quitté, puis reposé : une nouvelle montée.
        assertEquals(emptyList<GesteMontee>(), m.etat(e.copy(bluetooth = false, surSocle = false), 700_000))
        assertEquals(emptyList<GesteMontee>(), m.tic(700_000 + MonteeVoiture.QUITTE_MS))
        assertEquals(listOf(GesteMontee.Allume), m.etat(e.copy(bluetooth = false), 800_000))
    }

    @Test fun `Bluetooth switched off by the person during the chain - respected, no notification`() {
        val m = m()
        val e = base.copy(surSocle = true, voitureEnMarche = true)
        m.etat(e, 0)
        assertEquals(emptyList<GesteMontee>(), m.etat(e.copy(bluetooth = false), 2_000))
        assertEquals(PhaseMontee.Echec, m.phase)
        assertEquals(emptyList<GesteMontee>(), m.tic(10 * 60_000))
    }

    @Test fun `taken off the dock during the chain - abandoned, notifications taken back, and a new chain when put back`() {
        val m = m()
        val e = base.copy(surSocle = true, voitureEnMarche = true, bluetooth = false)
        m.etat(e, 0)
        m.resultat(OrdreLiaison.Allume, ResultatLiaison.BluetoothRefuse, 100)
        assertEquals(listOf(GesteMontee.Efface), m.etat(e.copy(surSocle = false), 1_000))
        assertEquals(PhaseMontee.Repos, m.phase)
        assertEquals(listOf(GesteMontee.Allume), m.etat(e, 2_000))
    }

    @Test fun `the notifications are taken back when the phone has really left the dock`() {
        val m = m()
        val e = base.copy(surSocle = true, autoradioEnLigne = true)
        m.etat(e, 0)
        m.resultat(OrdreLiaison.Connecte, ResultatLiaison.NonAppaire, 100)
        assertEquals(emptyList<GesteMontee>(), m.etat(e.copy(surSocle = false), 1_000))
        assertEquals(listOf(GesteMontee.Efface), m.tic(1_000 + MonteeVoiture.QUITTE_MS))
        assertEquals(PhaseMontee.Repos, m.phase)
    }

    @Test fun `a result for an order no longer awaited changes nothing`() {
        val m = m()
        assertEquals(emptyList<GesteMontee>(), m.resultat(OrdreLiaison.Connecte, ResultatLiaison.NonAppaire, 0))
        assertEquals(PhaseMontee.Repos, m.phase)
        m.etat(base.copy(surSocle = true, voitureEnMarche = true, bluetooth = false), 0)
        assertEquals(emptyList<GesteMontee>(), m.resultat(OrdreLiaison.Connecte, ResultatLiaison.NonAppaire, 10))
        assertEquals(PhaseMontee.Allumage, m.phase)
    }

    @Test fun `ce qui manque pour allumer le Bluetooth se lit en une ligne`() {
        org.junit.Assert.assertEquals("sur le socle · autoradio hors ligne", MonteeVoiture.resume(true, voiture = false, autoradio = false, lienIgor = true))
        org.junit.Assert.assertEquals("sur le socle · Igor hors ligne", MonteeVoiture.resume(true, voiture = false, autoradio = true, lienIgor = false))
        org.junit.Assert.assertEquals("hors du socle · autoradio en ligne", MonteeVoiture.resume(false, voiture = true, autoradio = true, lienIgor = true))
    }
}
