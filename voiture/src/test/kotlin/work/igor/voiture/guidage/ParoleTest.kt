package work.igor.voiture.guidage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.guidage.PhraseTrame
import work.igor.commun.guidage.SortePhrase

/** La voix : une fois par phrase, l'âge, les trois crans, les annonces. */
class ParoleTest {
    private val t0 = 9_000_000L
    private fun trame(seq: Long, id: Long?, sorte: SortePhrase = SortePhrase.Virage, texte: String = "Dans 400 mètres, tournez à droite") =
        Trames.guidee(seq).copy(dire = id?.let { PhraseTrame(it, sorte, texte) })
    /** Une parole qui a déjà reçu sa première trame (celle-là n'est jamais dite). */
    private fun parole() = Parole().also { assertNull(it.entend(trame(0, 1), t0, t0, ModeVoix.TOUT)) }

    @Test fun `the first frame's sentence is an old one, never said`() {
        val p = Parole()
        assertNull(p.entend(trame(1, 86), t0, t0, ModeVoix.TOUT))
        assertNull(p.entend(trame(2, 86), t0 + 2000, t0 + 2000, ModeVoix.TOUT))
        assertEquals("Tournez à droite", p.entend(trame(3, 87, texte = " Tournez à droite "), t0 + 4000, t0 + 4000, ModeVoix.TOUT)!!.texte)
        // Sans phrase dans la première trame, la suivante est neuve.
        val q = Parole()
        assertNull(q.entend(trame(1, null), t0, t0, ModeVoix.TOUT))
        assertEquals(PhraseADire("Dans 400 mètres, tournez à droite", SortePhrase.Virage, OrigineParole.Telephone), q.entend(trame(2, 5), t0, t0, ModeVoix.TOUT))
    }

    @Test fun `a sentence is said once, whatever frames repeat it`() {
        val p = parole()
        assertEquals("Dans 400 mètres, tournez à droite", p.entend(trame(1, 87), t0, t0, ModeVoix.TOUT)!!.texte)
        assertNull(p.entend(trame(2, 87), t0 + 2000, t0 + 2000, ModeVoix.TOUT))
        assertNull(p.entend(trame(3, null), t0 + 4000, t0 + 4000, ModeVoix.TOUT))
        assertEquals(SortePhrase.Alerte, p.entend(trame(4, 88, SortePhrase.Alerte, "Radar fixe à 500 mètres"), t0 + 6000, t0 + 6000, ModeVoix.TOUT)!!.sorte)
    }

    @Test fun `a turn older than eight seconds is not said, an alert has thirty`() {
        val p = parole()
        assertNull(p.entend(trame(1, 87), t0, t0 + 8001, ModeVoix.TOUT))
        // Écartée pour de bon : jamais redite.
        assertNull(p.entend(trame(2, 87), t0 + 9000, t0 + 9000, ModeVoix.TOUT))
        assertEquals("Tournez", p.entend(trame(3, 88, texte = "Tournez"), t0, t0 + 8000, ModeVoix.TOUT)!!.texte)
        assertEquals("Radar", p.entend(trame(4, 89, SortePhrase.Alerte, "Radar"), t0, t0 + 29_000, ModeVoix.TOUT)!!.texte)
        assertNull(p.entend(trame(5, 90, SortePhrase.Info, "Nouvel itinéraire"), t0, t0 + 31_000, ModeVoix.TOUT))
        val dite = PhraseADire("Tournez", SortePhrase.Virage, OrigineParole.Telephone)
        assertEquals(true, p.encoreBonne(dite, t0, t0 + 5000)); assertEquals(false, p.encoreBonne(dite, t0, t0 + 9000))
    }

    @Test fun `the age counts the wait on the phone before the frame left`() {
        // La trame part du téléphone à 1 000 (son heure) ; la phrase y était née plus tôt.
        fun ne(id: Long, a: Long?, sorte: SortePhrase = SortePhrase.Virage) = Trames.guidee(id).copy(dire = PhraseTrame(id, sorte, "Tournez à droite", a))
        val p = parole()
        // Née 5 s avant la trame, reçue il y a 4 s : 9 s, trop vieille pour un virage.
        assertNull(p.entend(ne(1, -4_000), t0, t0 + 4_000, ModeVoix.TOUT))
        // Née 1 s avant : 5 s, encore bonne ; et l'attente derrière une autre phrase compte aussi.
        val dite = p.entend(ne(2, 0), t0, t0 + 4_000, ModeVoix.TOUT)!!
        assertEquals(1_000, dite.avanceMs)
        assertEquals(true, p.encoreBonne(dite, t0, t0 + 7_000)); assertEquals(false, p.encoreBonne(dite, t0, t0 + 7_100))
        // Sans naissance, ou une naissance « après » la trame (horloge bizarre) : l'âge part de la réception.
        assertEquals(0, p.entend(ne(3, null), t0, t0 + 7_000, ModeVoix.TOUT)!!.avanceMs)
        assertEquals(0, p.entend(ne(4, 50_000), t0, t0 + 7_000, ModeVoix.TOUT)!!.avanceMs)
        // Une alerte née 25 s avant la trame, reçue il y a 6 s : 31 s, plus dite.
        assertNull(p.entend(ne(5, -24_000, SortePhrase.Alerte), t0, t0 + 6_000, ModeVoix.TOUT))
    }

    @Test fun `three notches, all, alerts only, mute`() {
        val p = parole()
        assertNull(p.entend(trame(1, 2), t0, t0, ModeVoix.ALERTES))
        assertEquals("Radar", p.entend(trame(2, 3, SortePhrase.Alerte, "Radar"), t0, t0, ModeVoix.ALERTES)!!.texte)
        assertEquals("Étape atteinte", p.entend(trame(3, 4, SortePhrase.Info, "Étape atteinte"), t0, t0, ModeVoix.ALERTES)!!.texte)
        assertNull(p.entend(trame(4, 5, SortePhrase.Alerte, "Radar"), t0, t0, ModeVoix.MUET))
        assertNull(p.entend(trame(5, 6), t0, t0, ModeVoix.MUET))
        // Le muet levé : la phrase tue ne revient pas.
        assertNull(p.entend(trame(6, 6), t0, t0, ModeVoix.TOUT))
    }

    @Test fun `the house's announcements, once, unless muted or turned off`() {
        val p = Parole()
        assertEquals(PhraseADire("Le portail est ouvert", SortePhrase.Info, OrigineParole.Maison), p.maison(" Le portail est ouvert ", t0, t0, ModeVoix.TOUT, true))
        assertNull(p.maison("Le portail est ouvert", t0, t0 + 1000, ModeVoix.TOUT, true))
        assertEquals("Le portail est ouvert", p.maison("Le portail est ouvert", t0 + 60_000, t0 + 60_000, ModeVoix.ALERTES, true)!!.texte)
        assertNull(p.maison("Autre", t0, t0, ModeVoix.MUET, true)); assertNull(p.maison("Encore", t0, t0, ModeVoix.TOUT, false)); assertNull(p.maison("Vieille", t0, t0 + 31_000, ModeVoix.TOUT, true))
    }

    @Test fun `Igor's own words follow the announcements switch, the relay's turns follow the voice`() {
        val p = Parole()
        assertEquals("Le téléphone ne guide plus.", p.igor("Le téléphone ne guide plus.", true)!!.texte); assertNull(p.igor("Le téléphone ne guide plus.", false))
        val virage = PhraseRelais("Tournez à droite", SorteRelais.Virage)
        assertEquals(PhraseADire("Tournez à droite", SortePhrase.Virage, OrigineParole.Relais), p.relais(virage, ModeVoix.TOUT, false))
        assertNull(p.relais(virage, ModeVoix.MUET, true)); assertNull(p.relais(virage, ModeVoix.ALERTES, true))
        val reprise = PhraseRelais("Le téléphone ne guide plus. Je reprends le guidage vers Maison.", SorteRelais.Reprise)
        assertEquals(OrigineParole.Igor, p.relais(reprise, ModeVoix.MUET, true)!!.origine); assertNull(p.relais(reprise, ModeVoix.TOUT, false))
        assertEquals("Vous êtes arrivé", p.relais(PhraseRelais("Vous êtes arrivé", SorteRelais.Arrivee), ModeVoix.MUET, false)!!.texte)
    }
}
