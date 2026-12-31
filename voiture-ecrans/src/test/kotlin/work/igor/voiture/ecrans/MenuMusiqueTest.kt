package work.igor.voiture.ecrans

import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.voiture.ecrans.musique.ActionMusique
import work.igor.voiture.ecrans.musique.ContenuOuvert
import work.igor.voiture.ecrans.musique.EtatMusique
import work.igor.voiture.ecrans.musique.ListeMusique
import work.igor.voiture.ecrans.musique.Rayon
import work.igor.voiture.ecrans.musique.ReglesMenu
import work.igor.voiture.ecrans.musique.VueMusique
import work.igor.voiture.ecrans.musique.agit
import work.igor.voiture.ecrans.musique.ajoute
import work.igor.voiture.ecrans.musique.motDe
import work.igor.voiture.ecrans.musique.suis
import work.igor.voiture.ecrans.musique.suivi
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.LectureVue
import work.igor.voiture.musique.TypeMusique

/** Le menu à trois points, le cœur, les podcasts suivis et le lecteur qui se range, sans écran. */
class MenuMusiqueTest {
    private class Site(val reponse: (String) -> Answer) : Porte {
        val vu = mutableListOf<String>()
        override suspend fun appel(method: String, path: String, body: ByteArray?): Answer { val d = path.substringAfter("/lecteur") + body?.decodeToString().orEmpty(); vu += d; return reponse(d) }
    }
    private val titre = ElementMusique("deezer://track/1", TypeMusique.Titre, "Onde", "Camille", dureeS = 200, image = "i1")
    private val liste = ElementMusique("igor://playlist/aaaaaaaaaaaa", TypeMusique.Playlist, "Route")
    private val podcast = ElementMusique("deezer://podcast/7", TypeMusique.Podcast, "Le jazz", propose = true)

    @Test fun `ce que le menu offre selon ce qu'il porte`() {
        assertEquals(listOf(ActionMusique.Apres, ActionMusique.Mix, ActionMusique.Playlist, ActionMusique.Artiste), ReglesMenu.actions(titre, null, null))
        assertEquals("ce qui joue s'aime", listOf(ActionMusique.Mix, ActionMusique.Playlist, ActionMusique.Aimer, ActionMusique.Artiste), ReglesMenu.actions(titre, null, titre))
        assertTrue(ActionMusique.Retirer in ReglesMenu.actions(titre, liste, null))
        assertFalse("seule une playlist d'Igor se change", ActionMusique.Retirer in ReglesMenu.actions(titre, liste.copy(uri = "deezer://playlist/1"), null))
        assertEquals(listOf(ActionMusique.Supprimer), ReglesMenu.actions(liste, null, null)); assertTrue(ReglesMenu.actions(podcast, null, null).isEmpty())
        assertTrue(ReglesMenu.actions(titre.copy(uri = ""), null, null).isEmpty())
        assertEquals("Playlist du 31 décembre", ReglesMenu.nomDuJour(LocalDate.of(2026, 12, 31))); assertEquals("Playlist du 1er mai", ReglesMenu.nomDuJour(LocalDate.of(2026, 5, 1)))
    }

    @Test fun `ajouter a une playlist, en creer une, deja dedans`() = runBlocking {
        val deezer = """{"uri":"deezer://playlist/1","type":"playlist","nom":"D"}"""; val igor = """{"uri":"${liste.uri}","type":"playlist","nom":"Route"}"""
        var refus = false; val s = Site { if (it.startsWith("/bib")) Answer(200, """{"elements":[$igor,$deezer]}""") else if (refus) Answer(409, """{"error":"deja"}""") else Answer(200, """{"ok":true}""") }
        val c = ClientMusique { s }; val e = EtatMusique()
        e.menu.ouvre(titre); e.agit(c, ActionMusique.Playlist); assertTrue(e.menu.choix); assertEquals("seules celles d'Igor", listOf(liste.uri), e.menu.playlists!!.map { it.uri })
        e.ajoute(c, liste); assertNull(e.menu.element); assertEquals("Ajouté à « Route »", e.avis)
        assertTrue(s.vu.any { it == """/playlists{"uri":"${liste.uri}","titre":{"uri":"deezer://track/1","nom":"Onde","artiste":"Camille","duree":200,"image":"i1"}}""" })
        e.menu.ouvre(titre); e.ajoute(c, null, "  Soir "); assertTrue(s.vu.any { it.startsWith("""/playlists{"nom":"Soir","titre":""") }); assertEquals("Ajouté à « Soir »", e.avis)
        refus = true; e.menu.ouvre(titre); e.ajoute(c, liste); assertEquals("Déjà dans cette playlist.", e.avis)
    }

    @Test fun `retirer un titre, supprimer la playlist`() = runBlocking {
        val s = Site { if (it.startsWith("/bib")) Answer(200, """{"elements":[]}""") else Answer(200, """{"ok":true}""") }; val c = ClientMusique { s }; val e = EtatMusique(VueMusique.Bibliotheque)
        e.ouvre(liste); e.ouvert = ContenuOuvert(liste, ListeMusique.Elements(listOf(titre, titre.copy(uri = "deezer://track/2"))), 2, 2)
        e.menu.ouvre(titre); e.agit(c, ActionMusique.Retirer); assertEquals(listOf("deezer://track/2"), (e.ouvert!!.liste as ListeMusique.Elements).elements.map { it.uri }); assertEquals(1, e.ouvert!!.total)
        e.menu.ouvre(liste); e.agit(c, ActionMusique.Supprimer); assertEquals("un second appui est demandé", "Confirmer", e.motDe(ActionMusique.Supprimer)); assertTrue(s.vu.none { "supprimer" in it }); e.agit(c, ActionMusique.Supprimer); assertNull(e.ouvert); assertEquals("Playlist supprimée", e.avis); assertEquals(ListeMusique.Elements(emptyList()), e.rayons[Rayon.Playlists])
    }

    @Test fun `le coeur se remplit apres l'ajout, et n'est pas redemande`() = runBlocking {
        val s = Site { Answer(200, """{"ok":true}""") }; val c = ClientMusique { s }; val e = EtatMusique()
        e.pose(LectureVue("l", EtatLecture.Lecture, "Onde", courant = titre), 0); assertFalse(e.gardee); assertEquals("Ajouter aux favoris", e.motCoeur)
        e.favori(c); assertTrue(e.gardee); assertEquals("Dans les favoris", e.motCoeur); e.favori(c); assertEquals(1, s.vu.size)
        e.pose(LectureVue("l", EtatLecture.Lecture, "Autre", courant = titre.copy(uri = "deezer://track/3")), 0); assertFalse(e.gardee)
        // Igor le dit lui-même.
        e.pose(LectureVue("l", EtatLecture.Lecture, "Autre", courant = titre.copy(uri = "deezer://track/3", favori = true)), 0); assertTrue(e.gardee)
        // Un refus laisse le cœur vide.
        val f = EtatMusique(); f.pose(LectureVue("l", EtatLecture.Lecture, "Onde", courant = titre), 0); f.favori(ClientMusique { Site { Answer(409, "{}") } }); assertFalse(f.gardee)
    }

    @Test fun `suivre un podcast, un refus le defait`() = runBlocking {
        val s = Site { if (it.startsWith("/bib")) Answer(200, """{"elements":[{"uri":"${podcast.uri}","type":"podcast","nom":"Le jazz","favori":true}]}""") else Answer(200, "{}") }; val e = EtatMusique()
        assertFalse(e.suivi(podcast)); e.suis(ClientMusique { s }, podcast); assertTrue(e.suivi(podcast)); assertEquals("Podcast suivi", e.avis); assertTrue(s.vu[0].startsWith("/podcasts{\"uri\":\"${podcast.uri}\",\"nom\":\"Le jazz\""))
        e.suis(ClientMusique { Site { Answer(502, "{}") } }, podcast); assertTrue(e.suivi(podcast))
        e.suis(ClientMusique { s }, podcast); assertFalse(e.suivi(podcast)); assertTrue(s.vu.any { "\"retirer\":true" in it })
    }

    @Test fun `voir l'artiste d'un titre`() = runBlocking {
        val s = Site { Answer(200, """{"artistes":[{"uri":"a://2","type":"artist","nom":"Camille B"},{"uri":"a://1","type":"artist","nom":"camille"}]}""") }; val e = EtatMusique()
        e.menu.ouvre(titre); e.agit(ClientMusique { s }, ActionMusique.Artiste); assertEquals("a://1", e.artiste!!.element.uri)
        e.fermeDessus(); e.menu.ouvre(titre); e.agit(ClientMusique { Site { Answer(200, "{}") } }, ActionMusique.Artiste); assertNull(e.artiste); assertEquals("Artiste introuvable", e.avis)
    }

    @Test fun `le lecteur range rend la page d'avant, playlist et recherche comprises`() {
        val e = EtatMusique(VueMusique.Bibliotheque); e.ouvre(liste); e.montre(VueMusique.Lecture); assertNull(e.dessus)
        e.range(); assertEquals(VueMusique.Bibliotheque, e.vue); assertEquals(liste, e.dessusDe)
        e.ouvreRecherche("camille"); e.ouvre(liste); e.montre(VueMusique.Lecture); assertFalse(e.recherche); e.montre(VueMusique.Lecture)
        e.range(); assertTrue(e.recherche); assertEquals("camille", e.texte); assertEquals(liste, e.dessusDe)
        val f = EtatMusique(VueMusique.Lecture); f.range(); assertEquals(VueMusique.Bibliotheque, f.vue)
    }

    @Test fun `le retour ferme le menu pas a pas`() {
        val e = EtatMusique(); e.menu.ouvre(titre); e.menu.choix = true; e.menu.nom = ""
        assertTrue(e.retour()); assertNull(e.menu.nom); assertTrue(e.retour()); assertFalse(e.menu.choix); assertTrue(e.retour()); assertNull(e.menu.element); assertFalse(e.retour())
    }
}
