package work.igor.voiture.ecrans.lanceurs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.ecrans.ApplicationVue
import work.igor.voiture.ecrans.GenreApplication

class BarreLanceursTest {
    private val nav = ApplicationVue("org.exemple.nav", "Navigation", GenreApplication.Navigation, raccourci = true)
    private val musique = ApplicationVue("org.exemple.musique", "Musique", GenreApplication.Musique, raccourci = true)
    private val radio = ApplicationVue("org.exemple.radio", "Radio", GenreApplication.Radio, raccourci = true)
    private val video = ApplicationVue("org.exemple.video", "Vidéo", GenreApplication.Video)
    private val apps = listOf(nav, musique, radio, video)

    private val tel = Lanceur.Ecran(EcranLanceur.Telephone)
    private fun a(x: ApplicationVue) = Lanceur.Application(x.id)

    @Test fun `par defaut - le telephone puis les raccourcis, comme avant`() {
        val b = BarreLanceurs.parDefaut(apps)
        assertEquals(listOf(tel, a(nav), a(musique), a(radio), null, null), b.places)
        // Cinq raccourcis au plus après le téléphone.
        val beaucoup = List(9) { ApplicationVue("org.x.a$it", "A$it", GenreApplication.Musique, raccourci = true) }
        assertEquals(6, BarreLanceurs.parDefaut(beaucoup).places.count { it != null })
    }

    @Test fun `ecrire puis relire - les places vides restent vides`() {
        val b = BarreLanceurs(listOf(tel, null, a(nav), null, Lanceur.Ecran(EcranLanceur.Carnet), a(video)))
        val mot = BarreLanceurs.ecrit(b)
        assertEquals("1;e:telephone;;a:org.exemple.nav;;e:carnet;a:org.exemple.video", mot)
        assertEquals(b, BarreLanceurs.lit(mot))
    }

    @Test fun `relire un texte abime - rien de dangereux, rien en double, toujours 6 places`() {
        assertNull(BarreLanceurs.lit(null))
        assertNull(BarreLanceurs.lit(""))
        assertNull(BarreLanceurs.lit("2;e:telephone"))
        val b = BarreLanceurs.lit("1;e:telephone;e:telephone;a:../../etc;x:y;a:org.ok.app;e:inconnu;a:org.ok.app;e:carnet")!!
        assertEquals(listOf(tel, null, null, null, Lanceur.Application("org.ok.app"), null), b.places)
        assertEquals(6, BarreLanceurs.lit("1;e:carnet")!!.places.size)
    }

    @Test fun `ajouter - a la premiere place vide, jamais en double, rien si c'est plein`() {
        val b = BarreLanceurs(listOf(tel, null, a(nav), null, null, null))
        val b2 = b.ajoute(a(video))
        assertEquals(a(video), b2.places[1])
        assertSame(b2, b2.ajoute(a(video)))
        val pleine = BarreLanceurs(List(6) { Lanceur.Application("org.x.a$it") })
        assertTrue(pleine.pleine)
        assertSame(pleine, pleine.ajoute(a(video)))
    }

    @Test fun `mettre a une place - remplace, et quitte son ancienne place`() {
        val b = BarreLanceurs(listOf(tel, a(nav), a(musique), null, null, null))
        assertEquals(listOf(tel, a(video), a(musique), null, null, null), b.place(1, a(video)).places)
        assertEquals(listOf(tel, null, a(musique), a(nav), null, null), b.place(3, a(nav)).places)
        assertSame(b, b.place(9, a(video)))
    }

    @Test fun `avancer, reculer, retirer`() {
        val b = BarreLanceurs(listOf(tel, a(nav), a(musique), null, null, null))
        assertEquals(listOf(a(nav), tel, a(musique), null, null, null), b.avance(1).places)
        assertSame(b, b.avance(0))
        assertEquals(listOf(tel, a(musique), a(nav), null, null, null), b.recule(1).places)
        assertSame(b, b.recule(5))
        assertEquals(listOf(tel, null, a(musique), null, null, null), b.retire(1).places)
        assertEquals(1, b.ou(a(nav)))
        assertEquals(-1, b.ou(a(video)))
    }

    @Test fun `un toucher dans le catalogue - remplace la place choisie, sinon ajoute ou retire`() {
        val b = BarreLanceurs(listOf(tel, a(nav), null, null, null, null))
        assertEquals(listOf(tel, a(video), null, null, null, null), b.touche(a(video), choisie = 1).places)
        assertEquals(listOf(tel, a(nav), a(video), null, null, null), b.touche(a(video), choisie = null).places)
        assertEquals(listOf(tel, null, null, null, null, null), b.touche(a(nav), choisie = null).places)
    }

    @Test fun `ce qui se montre sur Route - les places vides et les applications desinstallees disparaissent`() {
        val b = BarreLanceurs(listOf(tel, null, a(nav), Lanceur.Application("org.partie.app"), null, a(video)))
        val v = b.visibles(apps)
        assertEquals(listOf("Téléphone", "Navigation", "Vidéo"), v.map { it.nom })
        assertEquals(GenreApplication.Video, v.last().genre)
    }

    @Test fun `le catalogue - les ecrans d'Igor puis les applications, filtrees par genre`() {
        val tout = Catalogue.entrees(apps, FiltreLanceurs.Tous)
        assertEquals(EcranLanceur.entries.size + apps.size, tout.size)
        assertEquals(listOf("Musique", "Radio"), Catalogue.entrees(apps, FiltreLanceurs.Musique).map { it.nom })
        assertTrue(Catalogue.entrees(apps, FiltreLanceurs.Igor).all { it.lanceur is Lanceur.Ecran })
        // Les filtres sans aucune application ne sont pas proposés.
        assertEquals(listOf(FiltreLanceurs.Tous, FiltreLanceurs.Igor, FiltreLanceurs.Musique, FiltreLanceurs.Navigation, FiltreLanceurs.Video), Catalogue.filtres(apps))
    }
}
