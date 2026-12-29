package work.igor.voiture.ecrans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.ecrans.musique.CommandeLecteur
import work.igor.voiture.ecrans.musique.EtatMusique
import work.igor.voiture.ecrans.musique.ReglesMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.LectureVue
import work.igor.voiture.musique.ModeJouer
import work.igor.voiture.musique.Repetition
import work.igor.voiture.musique.TypeMusique
import work.igor.voiture.tunnel.EtatTunnel

class ReglesTunnelTest {
    private val deezer = GesteAutoradio.OuvrirApplication("d"); private val dsp = GesteAutoradio.OuvrirApplication("s")
    private fun r(e: EtatTunnel) = ReglagesAutoradio(applications = listOf(ApplicationVue("d", "Deezer", GenreApplication.Musique, internet = true), ApplicationVue("s", "DSP", GenreApplication.Son)), tunnel = TunnelVu(e))
    private val waze = GesteAutoradio.Waze("https://waze.com/ul")

    @Test fun `dans le tunnel, une application d'Internet avertit et propose d'en sortir`() {
        for (e in EtatTunnel.entries) {
            val ferme = e != EtatTunnel.Absent && e != EtatTunnel.Direct
            assertEquals(e.name, ferme, ReglesTunnel.question(deezer, r(e)) != null)
            assertEquals(e.name, ferme, ReglesTunnel.question(waze, r(e)) != null)
            assertNull(ReglesTunnel.question(dsp, r(e)))
        }
        val etat = EtatEcrans()
        assertNull(etat.demande(deezer, Jeu.LECTURE, r(EtatTunnel.Connecte)))
        assertEquals(deezer, etat.confirmation?.autre?.geste)
        assertEquals(GesteTunnel.EnDirect(deezer), etat.confirme(Jeu.LECTURE, 0))
        etat.demande(deezer, Jeu.LECTURE, r(EtatTunnel.Connecte)); assertEquals(deezer, etat.prendAutre()); assertNull(etat.confirmation)
        // Hors du tunnel : comme avant, sans question.
        assertEquals(waze, etat.demande(waze, Jeu.LECTURE, r(EtatTunnel.Direct)))
    }

    @Test fun `la page Musique - position, commandes et retour`() {
        val l = LectureVue("x", EtatLecture.Lecture, dureeS = 100, positionS = 90, volume = 98)
        assertEquals(95, ReglesMusique.position(l, 0, 5_400)); assertEquals(100, ReglesMusique.position(l, 0, 60_000))
        assertEquals(90, ReglesMusique.position(l.copy(etat = EtatLecture.Pause), 0, 60_000))
        assertEquals(100, ReglesMusique.attendu(l, CommandeLecteur.Plus).volume)
        assertEquals(Repetition.Tout, ReglesMusique.attendu(l, CommandeLecteur.Repetition).repetition)
        assertEquals("1:02:05", ReglesMusique.duree(3725))
        assertEquals(ModeJouer.Remplacer, ReglesMusique.mode(ElementMusique("u", TypeMusique.Album, "n")))
        val e = EtatEcrans(); e.ouvreMusique(EtatMusique().apply { texte = "ab"; clavierOuvert = true })
        assertTrue(e.retour()); assertFalse(e.musique!!.clavierOuvert); assertTrue(e.retour()); assertEquals("", e.musique!!.texte)
        assertTrue(e.retour()); assertNull(e.musique)
    }

    @Test fun `Retour referme la page Telephone au lieu de quitter Igor`() {
        val e = EtatEcrans()
        assertFalse(e.aRefermer)
        e.ouvreTelephone(); assertTrue(e.aRefermer)
        e.retour(); assertEquals(null, e.appels); assertFalse(e.aRefermer)
    }
}
