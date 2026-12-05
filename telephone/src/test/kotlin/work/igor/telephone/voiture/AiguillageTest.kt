package work.igor.telephone.voiture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.ecrans.ChampMoteur
import work.igor.voiture.ecrans.CommandeMusique
import work.igor.voiture.ecrans.EcranSysteme
import work.igor.voiture.ecrans.GesteAutoradio
import work.igor.voiture.ecrans.GesteCarnet
import work.igor.voiture.ecrans.Interrupteur
import work.igor.voiture.envoi.Geste

/** Où mène chaque geste des écrans de l'autoradio : il aboutit, ou il est sans effet et dit pourquoi. */
class AiguillageTest {
    private val c = Contexte(
        appaire = true, adaptateurs = setOf("a1", "a2"), adaptateurChoisi = true,
        connues = setOf(0x04, 0x05, 0x0C, 0x0D), rapides = setOf(0x0C, 0x0D, 0x99), applications = setOf("org.exemple.cartes"),
    )

    private fun sansEffet(g: GesteAutoradio, contexte: Contexte = c): String {
        val s = Aiguillage.suit(g, contexte)
        assertTrue("attendu sans effet : $s", s is Suite.SansEffet)
        return (s as Suite.SansEffet).raison.also { assertTrue(it.isNotBlank()) }
    }

    @Test fun `the reading and the faults go to the car`() {
        assertEquals(Suite.Demarrer, Aiguillage.suit(GesteAutoradio.DemarrerLecture, c))
        assertEquals(Suite.Arreter, Aiguillage.suit(GesteAutoradio.ArreterLecture, c))
        assertEquals(Suite.Effacer, Aiguillage.suit(GesteAutoradio.EffacerDefauts, c))
        assertEquals(Suite.Relire, Aiguillage.suit(GesteAutoradio.RelireDefauts, c))
        assertEquals(Suite.Rescanner, Aiguillage.suit(GesteAutoradio.Rescanner, c))
        assertEquals(Suite.Chercher, Aiguillage.suit(GesteAutoradio.RechercherAdaptateurs, c))
    }

    @Test fun `everything about the car works unpaired`() {
        val seul = c.copy(appaire = false)
        assertEquals(Suite.Demarrer, Aiguillage.suit(GesteAutoradio.DemarrerLecture, seul))
        assertEquals(Suite.Effacer, Aiguillage.suit(GesteAutoradio.EffacerDefauts, seul))
        assertEquals(Suite.Adaptateur("a2"), Aiguillage.suit(GesteAutoradio.ChoisirAdaptateur("a2"), seul))
        // Un geste du carnet attend dans la file : il partira après l'appairage
        assertEquals(Suite.Carnet(Geste.Plein), Aiguillage.suit(GesteAutoradio.Carnet(GesteCarnet.Plein), seul))
    }

    @Test fun `what needs Igor says so when the device is not paired`() {
        val seul = c.copy(appaire = false)
        sansEffet(GesteAutoradio.EnvoyerMaintenant, seul)
        // La musique peut jouer sur l'autoradio même : suivie sans appairage (Autoradio choisit la session)
        assertEquals(Suite.Musique(CommandeMusique.Suivant), Aiguillage.suit(GesteAutoradio.Musique(CommandeMusique.Suivant), seul))
        sansEffet(GesteAutoradio.OuvrirTelephone, seul)
        sansEffet(GesteAutoradio.OublierAppareil, seul)
        assertEquals(Suite.Envoyer, Aiguillage.suit(GesteAutoradio.EnvoyerMaintenant, c))
        assertEquals(Suite.Musique(CommandeMusique.Suivant), Aiguillage.suit(GesteAutoradio.Musique(CommandeMusique.Suivant), c))
        assertEquals(Suite.Telephone, Aiguillage.suit(GesteAutoradio.OuvrirTelephone, c))
        assertEquals(Suite.Oublier, Aiguillage.suit(GesteAutoradio.OublierAppareil, c))
    }

    @Test fun `the adapter - only one of the list, and a trial needs one chosen`() {
        assertEquals(Suite.Adaptateur("a1"), Aiguillage.suit(GesteAutoradio.ChoisirAdaptateur("a1"), c))
        sansEffet(GesteAutoradio.ChoisirAdaptateur("inconnu"))
        assertEquals(Suite.Essayer, Aiguillage.suit(GesteAutoradio.EssayerLiaison, c))
        sansEffet(GesteAutoradio.EssayerLiaison, c.copy(adaptateurChoisi = false))
    }

    @Test fun `the protocol - automatic, a known number, never an unknown one`() {
        assertEquals(Suite.Protocole(null), Aiguillage.suit(GesteAutoradio.ChoisirProtocole(null), c))
        assertEquals(Suite.Protocole("ISO_14230_KWP_FAST"), Aiguillage.suit(GesteAutoradio.ChoisirProtocole(5), c))
        sansEffet(GesteAutoradio.ChoisirProtocole(42))
    }

    @Test fun `a measure moves between fast and slow, ten fast ones at most`() {
        // 0x99 était « rapide » dans la mémoire sans être connue de la voiture : elle ne compte pas et s'en va
        assertEquals(Suite.Mesures(rapides = setOf(0x0C, 0x0D, 0x05), lentes = setOf(0x04)), Aiguillage.suit(GesteAutoradio.MesureRapide(0x05, true), c))
        assertEquals(Suite.Mesures(rapides = setOf(0x0D), lentes = setOf(0x04, 0x05, 0x0C)), Aiguillage.suit(GesteAutoradio.MesureRapide(0x0C, false), c))
        sansEffet(GesteAutoradio.MesureRapide(0x77, true))
        val plein = (1..12).toSet()
        val dix = c.copy(connues = plein, rapides = (1..10).toSet())
        sansEffet(GesteAutoradio.MesureRapide(11, true), dix)
        // En retirer une reste possible
        assertEquals(Suite.Mesures((2..10).toSet(), setOf(1, 11, 12)), Aiguillage.suit(GesteAutoradio.MesureRapide(1, false), dix))
    }

    @Test fun `a code is ignored only if it looks like one`() {
        assertEquals(Suite.Ignorer("P0101", true), Aiguillage.suit(GesteAutoradio.IgnorerCode("P0101", true), c))
        assertEquals(Suite.Ignorer("P0101", false), Aiguillage.suit(GesteAutoradio.IgnorerCode("P0101", false), c))
        sansEffet(GesteAutoradio.IgnorerCode("n'importe quoi", true))
    }

    @Test fun `every switch is followed, the home screen of the car radio included`() {
        for (i in Interrupteur.entries) assertEquals(Suite.Regler(i, true), Aiguillage.suit(GesteAutoradio.Regler(i, true), c))
        assertEquals(Suite.Regler(Interrupteur.EcranAccueil, false), Aiguillage.suit(GesteAutoradio.Regler(Interrupteur.EcranAccueil, false), c))
        // La sortie vers le lanceur d'origine marche toujours, même sans appairage
        assertEquals(Suite.AncienAccueil, Aiguillage.suit(GesteAutoradio.AncienAccueil, c.copy(appaire = false)))
    }

    @Test fun `every gesture of the logbook has its word in the contract`() {
        for (g in GesteCarnet.entries) {
            val s = Aiguillage.suit(GesteAutoradio.Carnet(g), c)
            assertEquals(g.mot, (s as Suite.Carnet).geste.mot)
        }
    }

    @Test fun `only a listed application is opened, and Android's screens are a closed list`() {
        assertEquals(Suite.Application("org.exemple.cartes"), Aiguillage.suit(GesteAutoradio.OuvrirApplication("org.exemple.cartes"), c))
        sansEffet(GesteAutoradio.OuvrirApplication("org.exemple.ailleurs"))
        for (e in EcranSysteme.entries) assertEquals(Suite.Systeme(e), Aiguillage.suit(GesteAutoradio.Systeme(e), c))
    }

    @Test fun `les chiffres du moteur se reglent dans leurs bornes, et Igor les reprend`() {
        assertEquals(Suite.ChiffreMoteur(ChampMoteur.Chevaux, 150), Aiguillage.suit(GesteAutoradio.ChiffreMoteur(ChampMoteur.Chevaux, 150), c))
        assertEquals(Suite.ChiffreMoteur(ChampMoteur.Couple, null), Aiguillage.suit(GesteAutoradio.ChiffreMoteur(ChampMoteur.Couple, null), c))
        sansEffet(GesteAutoradio.ChiffreMoteur(ChampMoteur.Chevaux, 5000))
        sansEffet(GesteAutoradio.ChiffreMoteur(ChampMoteur.RegimeCouple, 50))
        assertEquals(Suite.ReprendreChiffres, Aiguillage.suit(GesteAutoradio.ReprendreChiffresIgor, c.copy(appaire = false)))
    }
}
