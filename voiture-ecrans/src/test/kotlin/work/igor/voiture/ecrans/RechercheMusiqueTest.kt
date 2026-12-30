package work.igor.voiture.ecrans

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.voiture.ecrans.musique.EtatArtiste
import work.igor.voiture.ecrans.musique.EtatMusique
import work.igor.voiture.ecrans.musique.GroupeMusique
import work.igor.voiture.ecrans.musique.ListeMusique
import work.igor.voiture.ecrans.musique.Rayon
import work.igor.voiture.ecrans.musique.ReglesRecherche
import work.igor.voiture.ecrans.musique.VueMusique
import work.igor.voiture.ecrans.musique.nom
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.TypeMusique

/** La recherche groupée et la page d'artiste (croquis 240), sans écran. */
class RechercheMusiqueTest {
    private class Site(val reponse: suspend (String) -> Answer) : Porte {
        val vu = mutableListOf<String>()
        override suspend fun appel(method: String, path: String, body: ByteArray?): Answer { vu += path.substringAfter("/lecteur") + body?.decodeToString().orEmpty(); return reponse(path) }
    }
    private class SansImage : Porte, work.igor.commun.PorteOctets {
        val vu = java.util.concurrent.CopyOnWriteArrayList<String>()
        override suspend fun appel(method: String, path: String, body: ByteArray?) = Answer(502, "{}")
        override suspend fun octets(path: String): work.igor.commun.BinaryAnswer { vu += path; return work.igor.commun.BinaryAnswer(502, null, ByteArray(0)) }
    }
    private fun x(t: TypeMusique, n: String) = """{"uri":"x://${t.mot}/$n","type":"${t.mot}","nom":"$n"}"""
    private val camille = ElementMusique("x://artist/Camille", TypeMusique.Artiste, "Camille", image = "i1")
    private val trouvees = """{"titres":[${x(TypeMusique.Titre, "T")}],"albums":[],"artistes":[${x(TypeMusique.Artiste, "Camille")}],"playlists":[],"radios":[${x(TypeMusique.Radio, "R")}],"podcasts":[${x(TypeMusique.Podcast, "P")}],"premier":${x(TypeMusique.Artiste, "Camille")},"meilleurs":[${x(TypeMusique.Titre, "M")}]}"""

    @Test fun `une seule recherche, quel que soit l'onglet - jamais de genre dans la demande`() = runBlocking {
        val s = Site { Answer(200, trouvees) }; val c = ClientMusique { s }
        for (r in listOf(Rayon.Radios, Rayon.Albums, Rayon.Podcasts)) { val e = EtatMusique(VueMusique.Bibliotheque, r); e.ouvreRecherche("camille"); e.litRecherche(c) }
        val v = EtatMusique(VueMusique.Radios); v.ouvreRecherche("camille"); v.litRecherche(c)
        assertEquals(List(4) { "/chercher?q=camille" }, s.vu)
    }

    @Test fun `le meilleur resultat, puis les groupes dans l'ordre, sans groupe vide`() = runBlocking {
        val e = EtatMusique(); e.ouvreRecherche("camille"); e.litRecherche(ClientMusique { Site { Answer(200, trouvees) } })
        val r = e.groupes!!; assertEquals("Camille", r.premier!!.nom)
        assertEquals(listOf("Meilleurs titres" to listOf("M"), "Artistes" to listOf("Camille"), "Radios et podcasts" to listOf("R", "P")), ReglesRecherche.groupes(r).map { (n, l) -> r.nom(n) to l.map { it.nom } })
        // Le premier n'est pas un artiste : « Titres ».
        val t = r.copy(premier = r.titres[0], meilleurs = emptyList()); assertEquals("Titres" to listOf("T"), ReglesRecherche.groupes(t)[0].let { (g, l) -> t.nom(g) to l.map { it.nom } })
    }

    @Test fun `tout afficher - le genre seul, les meilleurs titres ouvrent l'artiste, le retour revient aux groupes`() = runBlocking {
        val s = Site { Answer(200, trouvees) }; val c = ClientMusique { s }; val e = EtatMusique(); e.ouvreRecherche("camille"); e.clavierOuvert = false; e.litRecherche(c); s.vu.clear()
        e.afficheTout(GroupeMusique.Antennes); e.litRecherche(c)
        assertEquals(listOf("/chercher?q=camille&type=radio", "/chercher?q=camille&type=podcast"), s.vu); assertEquals(listOf("R", "P"), (e.resultats as ListeMusique.Elements).elements.map { it.nom })
        assertTrue(e.retour()); assertNull(e.groupe); assertTrue(e.recherche); assertTrue(e.groupes != null)
        e.afficheTout(GroupeMusique.Titres); assertNull(e.groupe); assertEquals("Camille", e.artiste!!.element.nom)
    }

    @Test fun `une reponse en retard d'une saisie d'avant est ignoree, une seule lettre ne demande rien`() = runBlocking {
        val attend = CompletableDeferred<Unit>(); val s = Site { if ("q=ca&" in "$it&") attend.await(); Answer(200, if ("q=ca&" in "$it&") """{"titres":[${x(TypeMusique.Titre, "vieux")}]}""" else trouvees) }; val c = ClientMusique { s }
        val e = EtatMusique(); e.ouvreRecherche(); e.ecrit("c"); e.litRecherche(c); assertTrue(s.vu.isEmpty())
        e.ecrit("ca"); val a = async { e.litRecherche(c) }; yield(); e.ecrit("camille"); e.litRecherche(c); attend.complete(Unit); a.await()
        assertEquals("T", e.groupes!!.titres[0].nom)
        // Le champ vidé reste ouvert ; ce qui était trouvé s'en va.
        e.ecrit(""); assertTrue(e.recherche); assertNull(e.groupes)
    }

    @Test fun `la page d'artiste - son nom part avec la demande, la presentation vient apres et son echec ne se voit pas`() = runBlocking {
        var apropos = Answer(502, "{}")
        val s = Site { if ("/apropos" in it) apropos else Answer(200, """{"uri":"x","nom":"Camille","image":"i9","meilleurs":[${x(TypeMusique.Titre, "M")}],"albums":[{"uri":"x://album/1","type":"album","nom":"A","annee":"2023"}],"singles":[],"apparitions":[],"proches":[${x(TypeMusique.Artiste, "Autre")}]}""") }
        val c = ClientMusique { s }; val a = EtatArtiste(camille); assertEquals("i1", a.image)
        a.lit(c); assertEquals(listOf("/artiste?uri=x%3A%2F%2Fartist%2FCamille&nom=Camille", "/apropos?uri=x%3A%2F%2Fartist%2FCamille&nom=Camille"), s.vu)
        assertEquals("2023", a.vue!!.albums[0].annee); assertEquals("i9", a.image); assertEquals("1 album", a.sous); assertNull(a.refus); assertNull(a.apropos)
        // Revenue à l'écran : la page n'est pas relue, la présentation manquée l'est.
        apropos = Answer(200, """{"texte":"Un texte.\nDeux.","source":"Wikipédia"}"""); a.lit(c); assertEquals(3, s.vu.size); assertEquals("Un texte.\nDeux.", a.apropos)
        a.lit(c); assertEquals(3, s.vu.size)
    }

    @Test fun `un artiste encore en preparation - ce qui est la se montre, le reste est redemande`() = runBlocking {
        var n = 0
        fun page(encours: Boolean, albums: String) = Answer(200, """{"nom":"Camille","meilleurs":[],"albums":[$albums],"encours":$encours}""")
        // Un échec de passage, entre deux, n'efface rien.
        val s = Site { if ("/apropos" in it) Answer(200, "{}") else when (n++) { 0 -> page(true, ""); 1 -> page(true, x(TypeMusique.Album, "A")); 2 -> Answer(502, "{}"); else -> page(false, x(TypeMusique.Album, "A") + "," + x(TypeMusique.Album, "B")) } }
        val a = EtatArtiste(camille); val l = async { a.lit(ClientMusique { s }, 40) }
        kotlinx.coroutines.delay(20); assertTrue(a.prepare); l.await()
        assertEquals(listOf("A", "B"), a.vue!!.albums.map { it.nom }); assertFalse(a.prepare); assertNull(a.refus)
        assertEquals(4, s.vu.count { "/artiste" in it }); assertEquals(1, s.vu.count { "/apropos" in it })
        a.lit(ClientMusique { s }, 40); assertEquals(4, s.vu.count { "/artiste" in it })
    }

    @Test fun `un artiste jamais pret - la page garde ce qu'elle a et n'attend plus`() = runBlocking {
        val s = Site { if ("/apropos" in it) Answer(200, "{}") else Answer(200, """{"nom":"Camille","albums":[${x(TypeMusique.Album, "A")}],"encours":true}""") }
        val a = EtatArtiste(camille); a.lit(ClientMusique { s }, 20, 90); assertFalse(a.prepare); assertEquals(1, a.vue!!.albums.size); assertTrue(s.vu.size in 3..8)
    }

    @Test fun `les episodes - jamais deux fois le meme, et une page sans nouveau est la fin`() = runBlocking {
        fun page(noms: List<String>) = Answer(200, """{"elements":[${noms.joinToString(",") { x(TypeMusique.Episode, it) }}],"total":9}""")
        val s = Site { page(if ("depuis=" !in it) listOf("1", "2", "2") else if ("depuis=3" in it) listOf("2", "3") else listOf("1", "3")) }; val c = ClientMusique { s }
        val e = EtatMusique(VueMusique.Bibliotheque); e.ouvre(ElementMusique("x://podcast/P", TypeMusique.Podcast, "P")); e.litContenu(c)
        fun noms() = (e.ouvert!!.liste as ListeMusique.Elements).elements.map { it.nom }
        assertEquals(listOf("1", "2"), noms()); e.litSuite(c); assertEquals(listOf("1", "2", "3"), noms()); assertTrue(e.ouvert!!.suite)
        e.litSuite(c); assertEquals(listOf("1", "2", "3"), noms()); assertFalse(e.ouvert!!.suite)
        // Une playlist, elle, peut porter deux fois le même titre.
        val p = EtatMusique(VueMusique.Bibliotheque); p.ouvre(ElementMusique("x://playlist/P", TypeMusique.Playlist, "P")); p.litContenu(c); assertEquals(3, (p.ouvert!!.liste as ListeMusique.Elements).elements.size)
    }

    @Test fun `une image manquee n'est pas acquise - redemandee tant qu'elle est a l'ecran, et quand elle y revient`() = kotlinx.coroutines.test.runTest {
        val e = EtatMusique(); val s = SansImage(); val c = ClientMusique { s }
        suspend fun attend(n: Int) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { kotlinx.coroutines.withTimeout(10_000) { while (s.vu.size < n) kotlinx.coroutines.delay(5) } }
        val j = launch { e.suisImage(c, "abc") }; attend(3); assertTrue(e.images.isEmpty()); assertTrue(testScheduler.currentTime >= 20_000); j.cancel(); j.join()
        val avant = s.vu.size; val k = launch { e.suisImage(c, "abc") }; attend(avant + 1); k.cancel()
    }

    @Test fun `un artiste introuvable le dit, sans presentation`() = runBlocking {
        val s = Site { Answer(404, """{"error":"introuvable"}""") }; val a = EtatArtiste(camille); a.lit(ClientMusique { s })
        assertEquals("Artiste introuvable.", a.refus); assertEquals(1, s.vu.size)
    }

    @Test fun `d'un artiste a l'autre, le retour rend la page d'avant telle quelle, puis la recherche`() {
        val e = EtatMusique(VueMusique.Bibliotheque); e.ouvreRecherche("camille"); e.clavierOuvert = false
        e.ouvre(camille); val a = e.artiste!!; e.ouvre(camille.copy(uri = "x://artist/2", nom = "Autre")); e.ouvre(ElementMusique("x://album/1", TypeMusique.Album, "A"))
        assertEquals("A", e.ouvert!!.element.nom); assertNull(e.artiste)
        assertTrue(e.retour()); assertEquals("Autre", e.artiste!!.element.nom); assertTrue(e.retour()); assertSame(a, e.artiste)
        assertTrue(e.retour()); assertNull(e.dessus); assertTrue(e.recherche); assertEquals("camille", e.texte)
        e.ouvre(camille); e.montre(VueMusique.Lecture); assertNull(e.dessus); assertFalse(e.recherche)
    }

    @Test fun `le clavier de l'autoradio se replie quand la recherche est lancee`() {
        val e = EtatMusique(VueMusique.Lecture); e.ouvreRecherche("camille"); assertTrue(e.clavierOuvert)
        e.touche(work.igor.theme.clavier.Touche.Valider); assertFalse(e.clavierOuvert); assertTrue(e.recherche); assertEquals("camille", e.texte)
    }
}
