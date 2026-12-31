package work.igor.telephone.musique

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.telephone.page205.musique.GesteVignette
import work.igor.telephone.page205.musique.ReglesVignette
import work.igor.voiture.ecrans.musique.EtatMusique
import work.igor.voiture.ecrans.musique.VueMusique

class VignetteTest {
    @Test fun `ce que decide la vignette lachee`() {
        fun d(cote: Boolean, dx: Float = 0f, dy: Float = 0f, vx: Float = 0f, vy: Float = 0f) = ReglesVignette.decide(cote, dx, dy, vx, vy)
        assertEquals(GesteVignette.Suivant, d(true, dx = -.4f)); assertEquals(GesteVignette.Precedent, d(true, dx = .4f)); assertEquals(GesteVignette.Ranger, d(false, dy = .4f))
        assertEquals("trop court", GesteVignette.Rien, d(true, dx = -.1f)); assertEquals("un lancer bref suffit", GesteVignette.Suivant, d(true, dx = -.1f, vx = -1500f))
        assertEquals("ramené d'un lancer, il est annulé", GesteVignette.Rien, d(true, dx = -.4f, vx = 1500f)); assertEquals(GesteVignette.Rien, d(false, dy = .1f)); assertEquals(GesteVignette.Ranger, d(false, dy = .1f, vy = 1500f))
        assertEquals("un geste de côté ne range pas", GesteVignette.Rien, d(true, dy = .9f))
    }

    @Test fun `le lecteur se range sur la page d'ou l'on vient`() {
        val e = EtatMusique(); val p = EtatPartout(null, null); p.montre(e, PageMusiqueTel.Bibliotheque); p.montre(e, PageMusiqueTel.Lecture)
        // Les paroles s'ouvrent depuis Lecture : elles ne sont pas une page d'avant.
        p.montre(e, PageMusiqueTel.Paroles); p.montre(e, PageMusiqueTel.Lecture); p.range(e); assertEquals(PageMusiqueTel.Bibliotheque, p.page); assertEquals(VueMusique.Bibliotheque, e.vue)
        p.montre(e, PageMusiqueTel.Ecouter); p.montre(e, PageMusiqueTel.Lecture); p.range(e); assertEquals(PageMusiqueTel.Ecouter, p.page)
    }

    @Test fun `l'autoradio joue chez lui, sans nommer d'enceinte`() = runBlocking {
        val vu = mutableListOf<String>(); var code = 200
        val c = work.igor.voiture.musique.ClientMusique { object : work.igor.commun.Porte { override suspend fun appel(method: String, path: String, body: ByteArray?): work.igor.commun.Answer { vu += path + body?.decodeToString().orEmpty(); return work.igor.commun.Answer(code, "{}") } } }
        assertNull(OuvrirAvecIgor.joueIci(c, OuvrirAvecIgor.titre("3135556", null, null)!!))
        assertEquals(1, vu.count { "/jouer" in it }); org.junit.Assert.assertFalse("$vu", vu.any { "\"lecteur\"" in it })
        code = 502; org.junit.Assert.assertNotNull(OuvrirAvecIgor.joueIci(c, OuvrirAvecIgor.titre("3135556", null, null)!!))
    }

    @Test fun `ouvrir avec Igor - le numero, sinon une recherche, sinon aucun`() {
        assertEquals("deezer://track/3135556", OuvrirAvecIgor.titre("3135556", "Onde", "Camille")!!.uri)
        val x = OuvrirAvecIgor.titre("12a", " Onde ", "Camille")!!; assertEquals("", x.uri); assertEquals("Camille Onde", OuvrirAvecIgor.recherche(x))
        val d = OuvrirAvecIgor.Demande(x, 1_000); assertEquals(listOf(true, false), listOf(d.fraiche(20_000), d.fraiche(3_600_000)))
        assertNull(OuvrirAvecIgor.titre(null, " ", "Camille"))
    }
}
