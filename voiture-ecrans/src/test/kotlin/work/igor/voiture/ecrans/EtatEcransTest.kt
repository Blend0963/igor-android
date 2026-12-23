package work.igor.voiture.ecrans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EtatEcransTest {
    private val t = Jeu.MAINTENANT

    @Test fun `effacer demande une confirmation et ne part qu'apres`() {
        val e = EtatEcrans(Onglet.Diagnostic)
        assertNull(e.demande(GesteAutoradio.EffacerDefauts, Jeu.CONTACT))
        assertNotNull(e.confirmation); assertEquals(EtatEffacement.Repos, e.effacement)
        e.annule()
        assertNull(e.confirmation); assertNull(e.confirme(Jeu.CONTACT, t))
        e.demande(GesteAutoradio.EffacerDefauts, Jeu.CONTACT)
        assertEquals(GesteAutoradio.EffacerDefauts, e.confirme(Jeu.CONTACT, t))
        assertEquals(EtatEffacement.EnCours(t, null), e.effacement); assertNull(e.confirmation)
    }

    @Test fun `moteur tournant effacer est refuse sans confirmation`() {
        val e = EtatEcrans(Onglet.Diagnostic)
        assertNull(e.demande(GesteAutoradio.EffacerDefauts, Jeu.LECTURE))
        assertNull(e.confirmation); assertTrue(e.refus!!.contains("moteur tourne"))
    }

    @Test fun `le moteur demarre pendant la confirmation rien ne part`() {
        val e = EtatEcrans(Onglet.Diagnostic)
        e.demande(GesteAutoradio.EffacerDefauts, Jeu.CONTACT)
        assertNull(e.confirme(Jeu.LECTURE, t))
        assertEquals(EtatEffacement.Repos, e.effacement); assertNotNull(e.refus)
    }

    @Test fun `pendant un effacement une deuxieme demande ne fait rien`() {
        val e = EtatEcrans(Onglet.Diagnostic)
        e.demande(GesteAutoradio.EffacerDefauts, Jeu.CONTACT); e.confirme(Jeu.CONTACT, t)
        assertNull(e.demande(GesteAutoradio.EffacerDefauts, Jeu.CONTACT)); assertNull(e.confirmation)
    }

    @Test fun `l'effacement suit le compte rendu de la voiture`() {
        val e = EtatEcrans(Onglet.Diagnostic)
        e.demande(GesteAutoradio.EffacerDefauts, Jeu.CONTACT); e.confirme(Jeu.CONTACT, t)
        e.recoit(Jeu.CONTACT, null, t + 1_000)
        assertTrue(e.effacement is EtatEffacement.EnCours)
        e.recoit(Jeu.efface(true, "Défauts effacés.", t + 2_000), null, t + 2_000)
        assertTrue(e.effacement is EtatEffacement.Reussi)
    }

    @Test fun `un geste du carnet et oublier l'appareil se confirment les autres partent`() {
        val e = EtatEcrans()
        assertNull(e.demande(GesteAutoradio.Carnet(GesteCarnet.Plein), Jeu.HORS_LIGNE))
        assertEquals("Plein fait ?", e.confirmation!!.titre)
        assertEquals(GesteAutoradio.Carnet(GesteCarnet.Plein), e.confirme(Jeu.HORS_LIGNE, t))
        assertNull(e.demande(GesteAutoradio.OublierAppareil, Jeu.CONTACT)); assertNotNull(e.confirmation); e.annule()
        assertNull(e.demande(GesteAutoradio.EffacerHistorique, Jeu.CONTACT))
        assertEquals("Effacer l'historique ?", e.confirmation!!.titre)
        assertEquals(GesteAutoradio.EffacerHistorique, e.confirme(Jeu.CONTACT, t))
        for (g in listOf(GesteAutoradio.RelireDefauts, GesteAutoradio.Rescanner, GesteAutoradio.EnvoyerMaintenant, GesteAutoradio.ChoisirProtocole(5),
            GesteAutoradio.Regler(Interrupteur.Trajets, false), GesteAutoradio.OuvrirApplication("nav"))) {
            assertEquals(g, e.demande(g, Jeu.CONTACT)); assertNull(e.confirmation)
        }
    }

    @Test fun `le retour ferme ce qui est ouvert puis remonte jusqu'a la route`() {
        val e = EtatEcrans()
        assertFalse(e.retour())
        e.ouvre(PageReglages.Envoi); e.parler = true
        assertTrue(e.retour()); assertFalse(e.parler)
        assertTrue(e.retour()); assertEquals(PageReglages.Obd, e.page)
        assertTrue(e.retour()); assertEquals(PageReglages.Accueil, e.page)
        assertTrue(e.retour()); assertEquals(Onglet.Route, e.onglet)
        e.plus = true
        assertTrue(e.retour()); assertFalse(e.plus); assertFalse(e.retour())
    }

    @Test fun `changer d'onglet ferme plus et revient a l'accueil des reglages`() {
        val e = EtatEcrans()
        e.ouvre(PageReglages.Gps); e.va(Onglet.Route); e.plus = true; e.va(Onglet.Reglages)
        assertFalse(e.plus); assertEquals(PageReglages.Accueil, e.page)
        assertTrue(PageReglages.Envoi.dansObd); assertTrue(PageReglages.Obd.dansObd); assertFalse(PageReglages.Gps.dansObd)
    }

    @Test fun `les courbes ne s'allongent qu'en lecture`() {
        val e = EtatEcrans()
        e.recoit(Jeu.LECTURE, Jeu.MOTEUR, t)
        assertEquals(1, e.historique.serie(Pids.REGIME).size); assertEquals(1, e.historique.serie(HistoriqueMesures.PUISSANCE).size)
        // Le turbo relatif : 162 kPa absolus moins 101,3 kPa (sans baromètre)
        assertEquals(0.607, e.historique.serie(HistoriqueMesures.TURBO_BAR).single().second, 0.001)
        val avant = e.trace
        e.recoit(Jeu.LECTURE, Jeu.MOTEUR, t + 1_000)   // la même lecture : rien de plus
        e.recoit(Jeu.COUPEE, Jeu.MOTEUR, t + 2_000)
        assertEquals(avant, e.trace); assertEquals(1, e.historique.serie(Pids.REGIME).size)
    }

    @Test fun `le retour ferme Chercher puis Stations avant de quitter l'onglet`() {
        val e = EtatEcrans(Onglet.Carnet)
        e.ouvreChercher(work.igor.voiture.guidage.SorteRecherche.Etape)
        org.junit.Assert.assertNotNull(e.chercher)
        e.ouvreStations(true, work.igor.voiture.ecrans.route.Carburant.Gazole)
        org.junit.Assert.assertNull("une seule fenêtre à la fois", e.chercher)
        org.junit.Assert.assertTrue(e.retour())
        org.junit.Assert.assertNull(e.stations)
        assertEquals(Onglet.Carnet, e.onglet)
        org.junit.Assert.assertTrue(e.retour())
        assertEquals(Onglet.Route, e.onglet)
    }

    @Test fun `changer d'onglet ferme les fenetres`() {
        val e = EtatEcrans()
        e.ouvreChercher(work.igor.voiture.guidage.SorteRecherche.Destination)
        e.va(Onglet.Reglages)
        org.junit.Assert.assertNull(e.chercher)
    }

    @Test fun `glisser du doigt va a l'onglet voisin`() {
        val e = EtatEcrans(Onglet.Route)
        e.glisseVers(1)
        assertEquals(Onglet.Telemetrie, e.onglet)
        e.glisseVers(4)
        assertEquals(Onglet.Reglages, e.onglet)
        assertEquals(PageReglages.Accueil, e.page)
    }

    @Test fun `glisser hors des onglets ne fait rien`() {
        val e = EtatEcrans(Onglet.Carnet)
        e.glisseVers(-1); e.glisseVers(5)
        assertEquals(Onglet.Carnet, e.onglet)
    }

    @Test fun `glisser vers l'onglet deja choisi ne ferme rien`() {
        val e = EtatEcrans(Onglet.Reglages, PageReglages.Demarrage)
        e.glisseVers(Onglet.Reglages.ordinal)
        assertEquals(PageReglages.Demarrage, e.page)
    }

    @Test fun `l'onglet de chaque page suit l'ordre du bandeau`() {
        assertEquals(Onglet.entries.indices.toList(), Onglet.entries.map { it.ordinal })
        assertEquals(Onglet.Route, Onglet.entries.first())
    }

    @Test fun `une fenetre rouverte est une autre fenetre (elle se leve de nouveau)`() {
        val e = EtatEcrans()
        assertTrue(e.fenetresOuvertes().isEmpty())
        e.ouvreEtapes(); val etapes = e.fenetresOuvertes().single()
        e.fermeFenetres(); assertTrue(e.fenetresOuvertes().isEmpty())
        e.ouvreEtapes(); assertTrue(e.fenetresOuvertes().single() !== etapes)
        e.ouvreChercher(work.igor.voiture.guidage.SorteRecherche.Destination); val c = e.fenetresOuvertes().single()
        assertTrue(c === e.chercher)
        e.ouvreChercher(work.igor.voiture.guidage.SorteRecherche.Destination); assertTrue(e.fenetresOuvertes().single() !== c)
    }
}
