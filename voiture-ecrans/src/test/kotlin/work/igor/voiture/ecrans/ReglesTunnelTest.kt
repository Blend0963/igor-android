package work.igor.voiture.ecrans

import kotlinx.coroutines.runBlocking
import work.igor.commun.Answer
import work.igor.commun.BinaryAnswer
import work.igor.commun.Porte
import work.igor.commun.PorteOctets
import work.igor.voiture.ecrans.musique.ListeMusique
import work.igor.voiture.ecrans.musique.Rayon
import work.igor.voiture.ecrans.musique.VueMusique
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ResultatsMusique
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
        val e = EtatEcrans(); e.ouvreMusique(); val m = e.musique!!
        m.montre(VueMusique.Bibliotheque); m.ouvreRecherche("ab")
        assertTrue(e.retour()); assertFalse(m.clavierOuvert); assertTrue(m.recherche)
        m.ouvre(liste); assertTrue(e.retour()); assertNull(m.ouvert); assertTrue(m.recherche)
        assertTrue(e.retour()); assertFalse(m.recherche); assertEquals("", m.texte); assertEquals(VueMusique.Bibliotheque, m.vue)
        assertTrue(e.retour()); assertNull(e.musique)
    }

    @Test fun `la page Musique - ce qui s'ouvre, ce qui joue, et la recherche melee`() {
        fun x(t: TypeMusique, n: String) = ElementMusique("x://$n", t, n)
        assertTrue(ReglesMusique.sOuvre(liste)); assertFalse(ReglesMusique.sOuvre(x(TypeMusique.Radio, "r"))); assertFalse(ReglesMusique.sOuvre(x(TypeMusique.Titre, "t")))
        val l = LectureVue("x", EtatLecture.Lecture, "Nationale 12", "Camille Untel")
        assertTrue(ReglesMusique.joue(x(TypeMusique.Titre, "nationale 12"), l)); assertFalse(ReglesMusique.joue(x(TypeMusique.Titre, "nationale 12").copy(artiste = "Autre"), l)); assertFalse(ReglesMusique.joue(x(TypeMusique.Album, "Nationale 12"), l))
        assertEquals(listOf("t1", "a1", "t2"), ReglesMusique.melange(ResultatsMusique(titres = listOf(x(TypeMusique.Titre, "t1"), x(TypeMusique.Titre, "t2")), artistes = listOf(x(TypeMusique.Artiste, "a1")))).map { it.nom })
    }

    /** Un site inventé : [reponse] par chemin ; les images ratent [ratees] fois avant d'arriver. */
    private class Site(var ratees: Int = 0, val reponse: (String) -> Answer) : Porte, PorteOctets {
        val vu = mutableListOf<String>()
        override suspend fun appel(method: String, path: String, body: ByteArray?): Answer { vu += path.substringAfter("/lecteur") + body?.decodeToString().orEmpty(); return reponse(path) }
        override suspend fun octets(path: String): BinaryAnswer { vu += path.substringAfter("/lecteur"); return if (ratees-- > 0) BinaryAnswer(502, null, ByteArray(0)) else BinaryAnswer(200, "image/png", byteArrayOf(1)) }
    }
    private val liste = ElementMusique("library://playlist/7", TypeMusique.Playlist, "Longue route")

    @Test fun `rien ne joue - la bibliotheque s'ouvre, sauf si une vue est choisie`() = runBlocking {
        val c = ClientMusique { Site { Answer(200, """{"lecteur":"a","etat":{"etat":"arret"}}""") } }
        val e = EtatMusique(); e.litLecture(c) { 0 }; assertEquals(VueMusique.Bibliotheque, e.vue)
        val f = EtatMusique(); f.montre(VueMusique.Lecture); f.litLecture(c) { 0 }; assertEquals(VueMusique.Lecture, f.vue)
    }

    @Test fun `aleatoire se pose avant de lancer la playlist, et seulement s'il change`() = runBlocking {
        val s = Site { Answer(200, "{}") }; val e = EtatMusique(); e.pose(LectureVue("a", EtatLecture.Lecture, "t"), 0)
        e.ecoute(ClientMusique { s }, liste, true)
        assertTrue("aleatoire" in s.vu[0]); assertTrue("\"mode\":\"replace\"" in s.vu[1])
        s.vu.clear(); e.ecoute(ClientMusique { s }, liste, true); assertEquals(1, s.vu.size)
    }

    @Test fun `une playlist d'un Igor d'avant - la raison est dite, elle s'ecoute quand meme`() = runBlocking {
        val s = Site { if ("/contenu" in it) Answer(404, "{}") else Answer(200, "{}") }; val e = EtatMusique(); e.ouvre(liste); e.litContenu(ClientMusique { s })
        assertEquals("Le détail demande un Igor plus récent.", (e.ouvert!!.liste as ListeMusique.Refus).phrase)
        e.ecoute(ClientMusique { s }, liste, false); assertNull(e.avis)
    }

    @Test fun `un rayon deja lu reste montre si la relecture echoue`() = runBlocking {
        var ok = true; val e = EtatMusique()
        val c = ClientMusique { Site { if (ok) Answer(200, """{"elements":[{"uri":"library://playlist/7","type":"playlist","nom":"Longue route"}]}""") else Answer(502, "{}") } }
        e.litRayon(c); ok = false; e.litRayon(c); assertEquals(listOf(liste), (e.liste as ListeMusique.Elements).elements)
        e.choisit(Rayon.Albums); e.litRayon(c); assertTrue(e.liste is ListeMusique.Refus)
    }

    @Test fun `une image perdue est redemandee, trois fois au plus`() = runBlocking {
        val s = Site(ratees = 1) { Answer(200, "{}") }; EtatMusique().litImage(ClientMusique { s }, "abc")
        assertTrue(s.vu.size in 2..3)
    }

    @Test fun `une autre enceinte n'affiche plus ce que jouait la precedente`() {
        val e = EtatMusique(); e.pose(LectureVue("a", EtatLecture.Lecture, "t"), 0); e.choisitEnceinte("b"); assertNull(e.lecture); assertEquals("b", e.enceinte)
    }

    @Test fun `Retour referme la page Telephone au lieu de quitter Igor`() {
        val e = EtatEcrans()
        assertFalse(e.aRefermer)
        e.ouvreTelephone(); assertTrue(e.aRefermer)
        e.retour(); assertEquals(null, e.appels); assertFalse(e.aRefermer)
    }
}
