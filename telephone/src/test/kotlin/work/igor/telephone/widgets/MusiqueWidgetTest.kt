package work.igor.telephone.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.EnceintePartout
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.GenreEnceinte
import work.igor.voiture.musique.SelectionVue
import work.igor.voiture.musique.TypeMusique
import work.igor.voiture.musique.VuePartout

/** Croquis 243 : ce que les widgets montrent de la musique, sans Android ni réseau. Titres et artistes inventés. */
class MusiqueWidgetTest {
    private val voiture = EnceintePartout(GenreEnceinte.Voiture, "Autoradio", "media_player.auto", EtatLecture.Lecture, false, true, "Les Marées lentes", "Nora Vasseur", null, 232, 84, "v1")
    private val telephone = EnceintePartout(GenreEnceinte.Telephone, "Téléphone", "media_player.tel", EtatLecture.Pause, true, true, "Les Marées lentes", "Nora Vasseur", null, 232, 84, "v1")
    private fun vue(x: EnceintePartout?) = VuePartout(listOfNotNull(x), x, null)
    private fun element(n: String, t: TypeMusique = TypeMusique.Titre) = ElementMusique("deezer://${t.mot}/$n", t, n)

    @Test fun `ce qui joue ailleurs, avec le nom de l'appareil`() {
        val m = ReglesMusiqueWidget.de(vue(voiture), 1_000)!!
        assertEquals("Autoradio", m.lieu); assertTrue(m.joue); assertEquals("media_player.auto", m.lecteur)
        assertEquals("Ce téléphone", ReglesMusiqueWidget.de(vue(telephone), 0)!!.lieu)
        assertNull(ReglesMusiqueWidget.de(vue(null), 0)); assertNull(ReglesMusiqueWidget.de(null, 0))
        assertNull(ReglesMusiqueWidget.de(vue(voiture.copy(etat = EtatLecture.Arret)), 0))
        assertNull(ReglesMusiqueWidget.de(vue(voiture.copy(titre = null)), 0))
    }

    @Test fun `la position avance quand ca joue, s arrete a la fin et en pause`() {
        val m = ReglesMusiqueWidget.de(vue(voiture), 10_000)!!
        assertEquals(94, m.position(20_000)); assertEquals(232, m.position(10_000_000)); assertEquals(84, m.copy(joue = false).position(20_000))
        assertEquals(84 / 232f, m.avancee(10_000)!!, .001f)
        // Une radio : pas de barre.
        assertNull(m.copy(dureeS = null).avancee(10_000)); assertNull(m.copy(dureeS = 0).avancee(10_000))
    }

    @Test fun `ce que joue ce telephone passe devant, sa pause jamais devant une musique d ailleurs`() {
        val ailleurs = ReglesMusiqueWidget.de(vue(voiture), 0)
        val l = MusiqueLocaleVue(true, "Vers la digue", "Atelier Six", 200, 12, "media_player.tel")
        val m = ReglesMusiqueWidget.avecLocal(ailleurs, l, 5)!!
        assertEquals("Vers la digue", m.titre); assertTrue(m.ici); assertNull(m.pochette)
        assertEquals(ailleurs, ReglesMusiqueWidget.avecLocal(ailleurs, l.copy(joue = false), 5))
        assertEquals("Vers la digue", ReglesMusiqueWidget.avecLocal(null, l.copy(joue = false), 5)!!.titre)
        assertEquals(ailleurs, ReglesMusiqueWidget.avecLocal(ailleurs, null, 5))
        // Le même titre garde sa pochette.
        assertEquals("v1", ReglesMusiqueWidget.avecLocal(ReglesMusiqueWidget.de(vue(telephone), 0), l.copy(titre = "Les Marées lentes"), 5)!!.pochette)
    }

    @Test fun `la carte du widget Igor s en va une demi-heure apres la pause`() {
        val joue = ReglesMusiqueWidget.de(vue(voiture), 0)!!
        val t = 10_000_000L
        val pause = ReglesMusiqueWidget.suite(joue, joue.copy(joue = false), t)!!
        assertEquals(t, pause.pauseA)
        assertEquals(t, ReglesMusiqueWidget.suite(pause, joue.copy(joue = false), t + 5_000)!!.pauseA)
        assertEquals(pause, ReglesMusiqueWidget.dansIgor(pause, t + 29 * 60_000)); assertNull(ReglesMusiqueWidget.dansIgor(pause, t + 31 * 60_000))
        assertEquals(joue, ReglesMusiqueWidget.dansIgor(joue, t)); assertNull(ReglesMusiqueWidget.dansIgor(null, t))
        // Trouvée déjà en pause : on ne sait pas depuis quand, elle ne prend pas la place.
        assertNull(ReglesMusiqueWidget.dansIgor(ReglesMusiqueWidget.suite(null, joue.copy(joue = false), t), t))
    }

    @Test fun `la file et le favori restent avec leur titre, pas avec le suivant`() {
        val su = ReglesMusiqueWidget.de(vue(voiture), 0)!!.copy(courant = element("a"), suite = listOf(element("b")))
        val lu = ReglesMusiqueWidget.de(vue(voiture), 9)!!
        assertEquals(su.suite, ReglesMusiqueWidget.suite(su, lu, 9)!!.suite); assertEquals(su.courant, ReglesMusiqueWidget.suite(su, lu, 9)!!.courant)
        assertTrue(ReglesMusiqueWidget.suite(su, lu.copy(titre = "Quatre heures"), 9)!!.suite.isEmpty())
    }

    @Test fun `les quatre tailles du croquis`() {
        assertEquals(FormatMusique.LIGNE, ReglesMusiqueWidget.format(346f, 92f)); assertEquals(FormatMusique.CARRE, ReglesMusiqueWidget.format(166f, 166f))
        assertEquals(FormatMusique.MOYEN, ReglesMusiqueWidget.format(346f, 176f)); assertEquals(FormatMusique.GRAND, ReglesMusiqueWidget.format(346f, 428f))
    }

    @Test fun `les raccourcis melangent playlists, selections et dernieres ecoutes, sans doublon`() {
        val p = listOf("Trajet du soir", "Matin", "Pluie").map { element(it, TypeMusique.Playlist) }
        val r = ReglesMusiqueWidget.raccourcis(p, listOf(SelectionVue("mois", "Le mois en musique", null, 40)), listOf(element("Vers la digue"), element("Vers la digue"), element("Quatre heures")))
        assertEquals(listOf("Trajet du soir", "Matin", "Le mois en musique", "Vers la digue", "Pluie", "Quatre heures"), r.map { it.nom })
        assertEquals("s:mois", r[2].id)
        assertEquals(8, ReglesMusiqueWidget.raccourcis(List(20) { element("$it", TypeMusique.Playlist) }, emptyList(), emptyList()).size)
        assertTrue(ReglesMusiqueWidget.raccourcis(emptyList(), emptyList(), emptyList()).isEmpty())
    }

    @Test fun `la copie gardee se relit telle quelle, une copie abimee ne vaut rien`() {
        val m = ReglesMusiqueWidget.de(vue(voiture), 77)!!.copy(courant = element("a").copy(favori = true), suite = listOf(element("b").copy(artiste = "Atelier Six", image = "img")), pauseA = 5)
        val e = EtatMusiqueWidget(musique = m, raccourcis = listOf(RaccourciMusique("Matin", "i", element("Matin", TypeMusique.Playlist).copy(image = "i")), RaccourciMusique("Le mois", cle = "mois")))
        assertEquals(e, ReglesMusiqueWidget.lis(ReglesMusiqueWidget.ecris(e)))
        assertNull(ReglesMusiqueWidget.lis("{")); assertNull(ReglesMusiqueWidget.lis(null)); assertNull(ReglesMusiqueWidget.lis("{\"musique\":{\"genre\":\"x\"}}"))
    }

    @Test fun `un lecteur de la maison ne fait relire que s il change de titre ou d etat`() {
        val v = VeilleLecteurs()
        assertFalse(v.change("media_player.a", "idle", null, null, null))
        assertTrue(v.change("media_player.a", "playing", "Les Marées lentes", "Nora Vasseur", null))
        // Le volume, la position : le même titre, rien à relire.
        assertFalse(v.change("media_player.a", "playing", "Les Marées lentes", "Nora Vasseur", null))
        assertTrue(v.change("media_player.a", "paused", "Les Marées lentes", "Nora Vasseur", null))
        // Jamais vu, et c'est celui qui est montré : il vient peut-être de s'arrêter.
        assertTrue(v.change("media_player.b", "off", null, null, "media_player.b"))
        assertTrue(v.change("media_player.c", "playing", "Quatre heures", null, null))
    }
}
