package work.igor.voiture.ecrans

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import work.igor.commun.Answer
import work.igor.commun.BinaryAnswer
import work.igor.commun.Porte
import work.igor.commun.PorteOctets
import work.igor.voiture.ecrans.musique.ListeMusique
import work.igor.voiture.ecrans.musique.Rayon
import work.igor.voiture.ecrans.musique.SourceRadio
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

    @Test fun `les enceintes - un appui deplace, un refus est ecrit, le retour ferme la page`() = runBlocking {
        var la = "telephone"; var ok = true
        fun x(g: String) = """{"genre":"$g","nom":"$g","lecteur":"mp.$g","etat":"${if (g == la) "lecture" else "arret"}","ici":${g == "voiture"},"present":true,"titre":${if (g == la) "\"T\"" else "null"}}"""
        val s = Site { p -> if ("/deplacer" in p) { if (ok) { la = "voiture"; Answer(200, """{"ok":true,"lecteur":"mp.voiture"}""") } else Answer(409, """{"error":"absente"}""") } else Answer(200, """{"enceintes":[${x("telephone")},${x("voiture")}],"joue":${if (la == "telephone") 0 else 1},"proposer":null,"suite":"proposer","arret":null,"paroles":false}""") }
        val c = work.igor.voiture.musique.ClientPartout { s }; val m = EtatMusique(); m.enceintes = true; val e = m.partout
        e.lit(c); val auto = e.vue!!.ici!!; assertEquals("Continuer ici", e.sous(auto).first)
        ok = false; e.deplace(c, auto); assertEquals("L'appareil est éteint ou hors ligne." to true, e.sous(auto)); assertNull(e.vers)
        ok = true; e.deplace(c, auto); assertNull(e.refus); assertEquals("En lecture", e.sous(e.vue!!.ici!!).first)
        assertTrue(s.vu.any { "\"vers\":\"voiture\"" in it && "\"de\":\"telephone\"" in it && "\"lecture\":true" in it })
        assertTrue(m.retour()); assertFalse(m.enceintes); assertFalse(m.retour())
    }

    @Test fun `deplacer une musique en pause ne la relance pas, sauf la continuer ici`() = runBlocking {
        val s = Site { Answer(409, """{"error":"remplace"}""") }; val c = work.igor.voiture.musique.ClientPartout { s }; val e = work.igor.voiture.ecrans.musique.EtatEnceintes()
        fun x(g: work.igor.voiture.musique.GenreEnceinte, etat: EtatLecture = EtatLecture.Arret, ici: Boolean = false) = work.igor.voiture.musique.EnceintePartout(g, g.mot, "mp.${g.mot}", etat, ici, true)
        val tel = x(work.igor.voiture.musique.GenreEnceinte.Telephone, EtatLecture.Pause); val auto = x(work.igor.voiture.musique.GenreEnceinte.Voiture, ici = true); val maison = x(work.igor.voiture.musique.GenreEnceinte.Maison)
        fun lecture() = Regex("\"lecture\":(true|false)").find(s.vu.last())?.groupValues?.get(1)
        e.vue = work.igor.voiture.musique.VuePartout(listOf(tel, auto, maison), tel, null)
        e.deplace(c, maison); assertEquals("false", lecture()); e.deplace(c, auto); assertEquals("true", lecture())
        e.vue = e.vue!!.copy(joue = tel.copy(etat = EtatLecture.Lecture)); e.deplace(c, maison); assertEquals("true", lecture())
        // Un geste plus récent l'emporte : ce n'est pas un refus à montrer.
        assertNull(e.refus)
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

    @Test fun `une image perdue est redemandee une fois, trois secondes apres`() = runBlocking {
        val s = Site(ratees = 1) { Answer(200, "{}") }; EtatMusique().litImage(ClientMusique { s }, "abc")
        assertEquals(2, s.vu.size)
    }

    @Test fun `une longue playlist se prepare - redemandee toutes les deux secondes, jamais une panne, puis la suite`() = kotlinx.coroutines.test.runTest {
        var n = 0
        fun page(de: Int, a: Int) = """{"titre":"Longue route","total":450,"elements":[${(de until a).joinToString(",") { """{"uri":"library://track/$it","type":"track","nom":"T$it"}""" }}]}"""
        val s = Site { p -> Answer(200, if (n++ < 3) """{"titre":"","elements":[],"total":0,"encours":true}""" else if ("depuis=200" in p) page(200, 400) else if ("depuis=400" in p) page(400, 450) else page(0, 200)) }
        val c = ClientMusique { s }; val e = EtatMusique(); e.ouvre(liste)
        val lit = launch { e.litContenu(c) }; testScheduler.advanceTimeBy(5_000); assertEquals(ListeMusique.EnCours, e.ouvert!!.liste); lit.join(); assertEquals(4, n)
        fun noms() = (e.ouvert!!.liste as ListeMusique.Elements).elements.map { it.nom }
        assertEquals(200, noms().size); assertTrue(e.ouvert!!.suite); assertEquals("450 titres", ReglesMusique.combien(e.ouvert))
        e.litSuite(c); assertEquals(400, noms().size); e.litSuite(c); assertEquals((0 until 450).map { "T$it" }, noms()); assertFalse(e.ouvert!!.suite)
        val fait = s.vu.size; e.litSuite(c); assertEquals(fait, s.vu.size)
    }

    @Test fun `une liste jamais prete le dit au bout de quatre-vingt-dix secondes, une suite refusee laisse ce qui est la`() = kotlinx.coroutines.test.runTest {
        var r = Answer(200, """{"titre":"","elements":[],"total":0,"encours":true}"""); val c = ClientMusique { Site { r } }; val e = EtatMusique(); e.ouvre(liste); e.litContenu(c)
        assertTrue("préparation" in (e.ouvert!!.liste as ListeMusique.Refus).phrase); assertEquals(90_000L, testScheduler.currentTime)
        val un = ElementMusique("library://track/1", TypeMusique.Titre, "Un"); r = Answer(502, "{}")
        e.ouvert = work.igor.voiture.ecrans.musique.ContenuOuvert(liste, ListeMusique.Elements(listOf(un)), 1, 5); e.litSuite(c)
        assertEquals(listOf(un), (e.ouvert!!.liste as ListeMusique.Elements).elements); assertTrue(e.ouvert!!.suite); assertFalse(e.ouvert!!.suiteEnCours); assertEquals("Music Assistant est hors ligne.", e.avis)
    }

    @Test fun `lancer une longue playlist - elle se prepare, ce n'est pas un refus`() = runBlocking {
        val e = EtatMusique(); e.joue(ClientMusique { Site { Answer(200, """{"ok":true,"encours":true}""") } }, liste); assertEquals("Liste en préparation : la musique suivra", e.avis)
        assertEquals("28 décembre 2026", ReglesMusique.jour("2026-12-28")); assertEquals("1er mai 2026", ReglesMusique.jour("2026-05-01")); assertNull(ReglesMusique.jour("2026-13-40"))
        val p = ElementMusique("x://podcast/1", TypeMusique.Podcast, "Nuits"); assertEquals("1 épisode", ReglesMusique.combien(work.igor.voiture.ecrans.musique.ContenuOuvert(p, ListeMusique.Elements(listOf(p.copy(type = TypeMusique.Episode))), 1, 1)))
    }

    private fun radio(uri: String, nom: String) = ElementMusique(uri, TypeMusique.Radio, nom)
    private val trouvees = """{"titres":[],"radios":[{"uri":"radiobrowser://radio/a","type":"radio","nom":"Onde A"},{"uri":"deezer--x://radio/1","type":"radio","nom":"Onde B"}],"podcasts":[{"uri":"deezer--x://podcast/3","type":"podcast","nom":"Le jazz"}]}"""

    @Test fun `les radios se cherchent seules, par source`() = runBlocking {
        val s = Site { Answer(200, trouvees) }; val e = EtatMusique(); e.montre(VueMusique.Radios); e.ouvreRecherche("onde"); e.source = SourceRadio.RadioBrowser
        e.litRecherche(ClientMusique { s }); assertTrue(s.vu.single().endsWith("q=onde&type=radio"))
        assertEquals(listOf("Onde A"), (e.trouves as ListeMusique.Elements).elements.map { it.nom })
        e.source = SourceRadio.Deezer; assertEquals(listOf("Onde B"), (e.trouves as ListeMusique.Elements).elements.map { it.nom })
        e.fermeRecherche(); assertEquals(SourceRadio.Mes, e.source); assertEquals(VueMusique.Radios, e.vue)
    }

    @Test fun `un podcast se trouve et s'ouvre sur ses episodes`() = runBlocking {
        val s = Site { Answer(200, trouvees) }; val e = EtatMusique(); e.montre(VueMusique.Bibliotheque); e.ouvreRecherche("jazz"); e.genre = TypeMusique.Podcast
        e.litRecherche(ClientMusique { s }); assertTrue(s.vu.single().endsWith("&type=podcast"))
        val p = (e.trouves as ListeMusique.Elements).elements.single()
        assertEquals("Le jazz", p.nom); assertTrue(ReglesMusique.sOuvre(p)); assertFalse(ReglesMusique.sOuvre(p.copy(type = TypeMusique.Episode))); assertEquals(ModeJouer.Remplacer, ReglesMusique.mode(p))
        e.choisitGenre(null); assertEquals(ListeMusique.EnCours, e.resultats); e.litRecherche(ClientMusique { s }); assertEquals(3, (e.trouves as ListeMusique.Elements).elements.size)
    }

    @Test fun `une station s'ajoute, se retire, et revient si Igor refuse`() = runBlocking {
        var code = 200; val s = Site { Answer(code, "{}") }; val c = ClientMusique { s }; val e = EtatMusique(); val x = radio("radiobrowser://radio/a", "Onde A").copy(image = "i1")
        e.station(c, x); assertTrue(e.estFavorite(x)); assertEquals("/stations{\"uri\":\"radiobrowser://radio/a\",\"nom\":\"Onde A\",\"image\":\"i1\"}", s.vu.last())
        code = 502; e.station(c, x); assertTrue(e.estFavorite(x)); assertEquals("Music Assistant est hors ligne.", e.avis)
        code = 200; e.station(c, x); assertFalse(e.estFavorite(x)); assertTrue("\"retirer\":true" in s.vu.last())
        // Le cœur de la lecture : une radio qui joue va dans les stations.
        e.pose(LectureVue("a", EtatLecture.Lecture, "t", courant = x), 0); e.favori(c); assertTrue(e.estFavorite(x))
        // Celles de la bibliothèque suivent, sans doublon.
        e.rayons[Rayon.Radios] = ListeMusique.Elements(listOf(radio("library://radio/4", "onde a"), radio("library://radio/5", "Onde C")))
        assertEquals(listOf("Onde A", "Onde C"), (e.mesStations as ListeMusique.Elements).elements.map { it.nom })
    }

    @Test fun `une liste partie avant un ajout ne l'efface pas, un refus ne touche que sa station`() = runBlocking {
        val x = radio("radiobrowser://radio/a", "Onde A"); val y = radio("radiobrowser://radio/b", "Onde B")
        val e = EtatMusique(); lateinit var c: ClientMusique
        val bon = ClientMusique { Site { Answer(200, """{"stations":[]}""") } }
        // Pendant la lecture de la liste, une station s'ajoute : la liste dépassée est redemandée, les autres stations reviennent.
        var n = 0; fun st(u: String, nom: String) = """{"uri":"$u","type":"radio","nom":"$nom"}"""
        c = ClientMusique { Site { if (n++ == 0) { runBlocking { e.station(bon, x) }; Answer(200, """{"stations":[${st(y.uri, y.nom)}]}""") } else Answer(200, """{"stations":[${st(x.uri, x.nom)},${st(y.uri, y.nom)}]}""") } }
        e.litStations(c); assertEquals(2, n); assertEquals(listOf(x.uri, y.uri), e.favorites.map { it.uri })
        // La même station, redonnée sous l'adresse de la bibliothèque : reconnue, et retirée sous la sienne.
        val s = Site { Answer(200, "{}") }; val z = radio("library://radio/9", "onde a"); assertTrue(e.estFavorite(z)); e.station(ClientMusique { s }, z)
        assertTrue(x.uri in s.vu.single()); assertEquals(listOf(y.uri), e.favorites.map { it.uri })
        // Pendant un ajout refusé, un autre réussit.
        val d = ClientMusique { Site { e.favorites = listOf(x, y); Answer(502, "{}") } }
        e.station(d, radio("radiobrowser://radio/c", "Onde C")); assertEquals(listOf(x, y), e.favorites)
    }

    @Test fun `le son coupe ailleurs revient, le coeur dit ce qu'il fait`() = runBlocking {
        var etat = """{"lecteur":"a","etat":{"etat":"lecture","muet":true,"volume":0},"lecteurs":[]}"""
        val s = Site { Answer(200, etat) }; val e = EtatMusique(); val x = radio("radiobrowser://radio/a", "Onde A")
        val coupe = LectureVue("a", EtatLecture.Lecture, "t", volume = 0, muet = true, courant = x)
        // Déjà rétabli depuis une autre pièce : la bascule n'est pas envoyée, elle le recouperait.
        etat = etat.replace("true", "false").replace("\"volume\":0", "\"volume\":60"); e.pose(coupe, 0); e.retablitSon(ClientMusique { s }); assertEquals(1, s.vu.size)
        etat = """{"lecteur":"a","etat":{"etat":"lecture","muet":true,"volume":0},"lecteurs":[]}"""; s.vu.clear(); e.pose(coupe, 0); e.retablitSon(ClientMusique { s })
        assertEquals(3, s.vu.size); assertEquals(100, e.lecture!!.volume); assertFalse(e.lecture!!.muet)
        e.pose(coupe, 0); assertEquals("Ajouter aux favoris", e.motCoeur); e.favorites = listOf(x); assertEquals("Retirer de mes stations", e.motCoeur)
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
