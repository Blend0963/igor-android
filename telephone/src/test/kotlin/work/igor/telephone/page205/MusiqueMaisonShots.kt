package work.igor.telephone.page205

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import app.cash.paparazzi.Paparazzi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.telephone.Pliant
import work.igor.telephone.musique.MusiqueTelephone
import work.igor.telephone.musique.ReglesEnceintes
import work.igor.telephone.musique.montreLecture
import work.igor.voiture.ecrans.musique.ContenuOuvert
import work.igor.voiture.ecrans.musique.EtatMusique
import work.igor.voiture.ecrans.musique.ListeMusique
import work.igor.voiture.ecrans.musique.Rayon
import work.igor.voiture.ecrans.musique.VueMusique
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.EnceinteVue
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.LectureVue
import work.igor.voiture.musique.Repetition
import work.igor.voiture.musique.TypeMusique

/** La musique de la maison au téléphone (croquis 238) ; morceaux, enceintes et pochettes inventés. */
internal object MusiqueEssai {
    private val couleurs = listOf(0xFF241A52 to 0xFF8E6BC9, 0xFFB4483C to 0xFFF2B266, 0xFF123A48 to 0xFF5FA3AE, 0xFF2D0F2E to 0xFFE0508C, 0xFF1F4A32 to 0xFFDCE0A8, 0xFFE8E4DA to 0xFFFFFFFF)
    fun pochette(n: Int): ImageBitmap {
        val b = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888); val c = Canvas(b); val (bas, haut) = couleurs[n % couleurs.size]
        c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, 300f, haut.toInt(), bas.toInt(), Shader.TileMode.CLAMP) })
        c.drawCircle(90f + 40 * (n % 4), 150f, 50f, Paint().apply { isAntiAlias = true; color = 0xE6FFF1C8.toInt() }); c.drawRect(0f, 200f, 300f, 300f, Paint().apply { color = bas.toInt() })
        return b.asImageBitmap()
    }
    private fun titre(n: Int, nom: String, artiste: String, s: Int?) = ElementMusique("x://track/$n", TypeMusique.Titre, nom, artiste, "Un album", s, "i$n")
    val titres = listOf(
        titre(1, "Les phares dans la brume", "Groupe inventé", 214), titre(2, "Nationale 12", "Camille Untel", 187), titre(3, "Un très long titre qui n'en finit pas de se dérouler", "Orchestre des Aulnaies", 402),
        titre(4, "Pluie d'été", "Camille Untel", 199), titre(5, "Station-service", "Groupe inventé", 251), titre(6, "Retour", "Les Peupliers", 230), titre(7, "Minuit au péage", "Les Peupliers", 305), titre(8, "Val-Songe", "Orchestre", 280),
    )
    val listes = listOf("Longue route", "Dimanche", "Nuit calme", "Pluie", "Tout va vite", "Au bord de l'eau").mapIndexed { i, n -> ElementMusique("x://playlist/$i", TypeMusique.Playlist, n, image = "i${i + 1}") }
    val podcast = ElementMusique("x://podcast/1", TypeMusique.Podcast, "Les nuits de la route", "Radio inventée", image = "i4")
    val episodes = listOf("Traverser l'hiver sans quitter la nationale : récit d'un aller simple, première partie", "Le dernier péage", "Stations oubliées", "Un pont, deux rives").mapIndexed { i, n -> ElementMusique("x://podcast_episode/$i", TypeMusique.Episode, n, dureeS = 2520 + 700 * i, image = "i${i + 2}", date = "2026-12-${28 - 7 * i}") }
    val stations = listOf("radiobrowser://radio/a" to "Onde inventée", "deezer--x://radio/1" to "Radio des Peupliers", "radiobrowser://radio/b" to "Jazz de nuit").mapIndexed { i, (u, n) -> ElementMusique(u, TypeMusique.Radio, n, image = "i${i + 1}") }
    private val enceintes = listOf(EnceinteVue("media_player.a", "Séjour", EtatLecture.Lecture, listOf("media_player.a", "media_player.b")), EnceinteVue("media_player.b", "Cuisine", EtatLecture.Lecture, listOf("media_player.a", "media_player.b")), EnceinteVue("media_player.c", "Bureau", EtatLecture.Arret), EnceinteVue("media_player.d", "Voiture", EtatLecture.Indisponible))
    val joue = LectureVue("media_player.a", EtatLecture.Lecture, "Les phares dans la brume", "Groupe inventé", "Un album", 214, 71, 38, true, Repetition.Non, null, titres.drop(1), enceintes, courant = titres[0])
    fun musique(vue: VueMusique, rayon: Rayon = Rayon.Playlists, l: LectureVue? = joue, p: Int = 0, partout: work.igor.telephone.musique.EtatPartout? = null, f: EtatMusique.() -> Unit = {}) = MusiqueTelephone(EtatMusique(vue, rayon).apply {
        for (i in 1..8) images["i$i"] = pochette(i - 1)
        if (l != null) { pose(l, SuiteEssai.env.now().toInstant().toEpochMilli()); val x = pochette(p); pose(x, EtatMusique.couleurDe(x)) }
        rayons[Rayon.Playlists] = ListeMusique.Elements(listes); rayons[Rayon.Favoris] = ListeMusique.Elements(titres); recents = titres.take(5); f()
    }, null, partout).also { it.volumes["media_player.b"] = 24 }
    fun cherche(r: work.igor.voiture.musique.ResultatsMusique, mots: String, f: EtatMusique.() -> Unit = {}) = musique(VueMusique.Bibliotheque) { images.putAll(ArtistesEssai.images); ouvreRecherche(mots, clavier = false); groupes = r; f() }
    fun artiste(f: work.igor.voiture.ecrans.musique.EtatArtiste.() -> Unit) = cherche(ArtistesEssai.chezCamille, "camille") { ouvre(ArtistesEssai.camille); artiste!!.f() }
    @Composable fun Vue(m: MusiqueTelephone) = MaquetteEssai.Avec { EcranEssai.Vue("musique", SuiteEssai.env.copy(musique = m), board = SuiteEssai.board) }
    @Composable fun Seule(m: MusiqueTelephone) = MaquetteEssai.Avec { work.igor.telephone.page205.musique.MusiqueSeule(m) { SuiteEssai.env.now().toInstant().toEpochMilli() } }
    @Composable fun Feuille(m: MusiqueTelephone) = MaquetteEssai.Avec { BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF272727))) { AuxMesures(maxWidth, maxHeight) { FeuilleEnceintes(m, {}) {} } } }
    @Composable fun Menu(m: MusiqueTelephone) = MaquetteEssai.Avec { BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF272727))) { AuxMesures(maxWidth, maxHeight) { work.igor.telephone.page205.musique.MenuTelephone(work.igor.telephone.page205.musique.Gestes(m, 0) {}) } } }
}

class MusiqueMaisonShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(Pliant.EXTERIEUR))
    @Test fun musiqueLecture() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.musique(VueMusique.Lecture)) }
    /** Une pochette blanche et un long titre : tout se lit encore. */
    @Test fun musiqueClaire() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.musique(VueMusique.Lecture, l = MusiqueEssai.joue.copy(titre = MusiqueEssai.titres[2].nom, etat = EtatLecture.Pause, repetition = Repetition.Un, dureeS = null), p = 5) { avis = "Ajouté aux favoris" }) }
    @Test fun musiqueArret() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.musique(VueMusique.Lecture, l = null) { panne = "Music Assistant est hors ligne." }) }
    @Test fun musiqueBibliotheque() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.musique(VueMusique.Bibliotheque)) }
    @Test fun musiqueRadios() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.musique(VueMusique.Bibliotheque, Rayon.Radios) { recents = emptyList(); favorites = MusiqueEssai.stations.take(2); rayons[Rayon.Radios] = ListeMusique.Elements(MusiqueEssai.stations.drop(2)) }) }
    @Test fun musiqueRadiosRecherche() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.musique(VueMusique.Bibliotheque, Rayon.Radios) { ouvreRecherche("jazz", work.igor.voiture.ecrans.musique.SourceRadio.RadioBrowser, false); favorites = MusiqueEssai.stations.take(1); resultats = ListeMusique.Elements(MusiqueEssai.stations) }) }
    @Test fun musiqueFavoris() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.musique(VueMusique.Bibliotheque, Rayon.Favoris) { recents = emptyList() }) }
    // La recherche groupée et la page d'artiste (croquis 240).
    @Test fun musiqueRechercheArtiste() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.cherche(ArtistesEssai.chezCamille, "camille")) }
    @Test fun musiqueRechercheTitre() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.cherche(ArtistesEssai.unTitre, "nationale 12")) }
    @Test fun musiqueRecherchePodcast() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.cherche(ArtistesEssai.unPodcast, "jazz")) }
    @Test fun musiqueRechercheTout() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.cherche(ArtistesEssai.chezCamille, "camille") { afficheTout(work.igor.voiture.ecrans.musique.GroupeMusique.Albums); resultats = ListeMusique.Elements(ArtistesEssai.albums) }) }
    @Test fun musiqueArtiste() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.artiste { vue = ArtistesEssai.page; apropos = ArtistesEssai.TEXTE }) }
    @Test fun musiqueArtisteAlbums() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.artiste { vue = ArtistesEssai.page; apropos = ArtistesEssai.TEXTE; defile.requestScrollToItem(8) }) }
    /** L'état se fabrique avant de dessiner : refait à chaque passage, la page repartirait en fondu. */
    @Test fun musiqueArtistePropos() {
        val m = MusiqueEssai.artiste { vue = ArtistesEssai.page; apropos = ArtistesEssai.TEXTE; defile.requestScrollToItem(12) }
        // « Lire la suite » se montre une fois le texte mesuré.
        paparazzi.snapshot(androidx.compose.ui.platform.ComposeView(paparazzi.context).apply { setContent { MusiqueEssai.Vue(m) } }, offsetMillis = 500)
    }
    @Test fun musiqueArtisteToutAfficher() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.artiste { vue = ArtistesEssai.page; bascule("Albums"); defile.requestScrollToItem(7) }) }
    /** Cinquante albums : seuls ceux à l'écran existent, donc demandent leur image. */
    @Test fun musiqueRangeesLongues() {
        val m = MusiqueEssai.artiste { vue = work.igor.voiture.musique.ArtisteVue("Camille Untel", albums = (1..50).map { ElementMusique("x://album/$it", TypeMusique.Album, "Album $it", annee = "2020") }) }
        var noms = emptyList<String>()
        paparazzi.snapshot {
            val racine = androidx.compose.ui.platform.LocalView.current
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().onGloballyPositioned { noms = (racine as androidx.compose.ui.node.RootForTest).semanticsOwner.getAllSemanticsNodes(mergingEnabled = true).flatMap { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription).orEmpty() } }) { MusiqueEssai.Vue(m) }
        }
        assertTrue("$noms", "Ouvrir : Album 1" in noms); assertFalse("Ouvrir : Album 50" in noms)
    }
    @Test fun musiqueArtisteCharge() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.artiste { }) }
    @Test fun musiquePlaylist() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.musique(VueMusique.Bibliotheque) { ouvert = ContenuOuvert(MusiqueEssai.listes[1], ListeMusique.Elements(MusiqueEssai.titres)) }) }
    @Test fun musiquePlaylistLongue() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.musique(VueMusique.Bibliotheque) { ouvert = ContenuOuvert(MusiqueEssai.listes[0], ListeMusique.Elements(MusiqueEssai.titres.take(2)), 200, 450) }) }
    @Test fun musiquePlaylistEnPreparation() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.musique(VueMusique.Bibliotheque) { ouvert = ContenuOuvert(MusiqueEssai.listes[0]) }) }
    @Test fun musiqueEpisodes() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.musique(VueMusique.Bibliotheque, Rayon.Podcasts) { ouvert = ContenuOuvert(MusiqueEssai.podcast, ListeMusique.Elements(MusiqueEssai.episodes), 200, 312) }) }
    @Test fun musiqueSansEpisodes() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.musique(VueMusique.Bibliotheque, Rayon.Podcasts) { ouvert = ContenuOuvert(MusiqueEssai.podcast, ListeMusique.Refus(ClientMusique.phrase(404, "sans_episodes"))) }) }
    /** Les icônes du lanceur côte à côte : Igor, Discussions, Musique ; en dessous, celle à une couleur. */
    @Test fun iconeMusique() = paparazzi.snapshot {
        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxSize().background(Color(0xFF6B7280)), maxItemsInEachRow = 2) {
            for (i in listOf(work.igor.telephone.R.drawable.ic_launcher_oeil, work.igor.telephone.R.drawable.ic_discussions_bulle, work.igor.telephone.R.drawable.ic_musique_note, work.igor.telephone.R.drawable.ic_musique_mono))
                androidx.compose.foundation.layout.Box(Modifier.padding(16.dp).size(150.dp).clip(androidx.compose.foundation.shape.CircleShape)) {
                    for (d in listOf(work.igor.telephone.R.drawable.ic_fond_icone, i)) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(d), null, Modifier.fillMaxSize().scale(1.5f))
                }
        }
    }
    /** L'application « Musique » : ni onglets de la maison, ni barre d'Igor. */
    @Test fun appMusiqueLecture() = paparazzi.snapshot { MusiqueEssai.Seule(MusiqueEssai.musique(VueMusique.Lecture)) }
    @Test fun appMusiqueBibliotheque() = paparazzi.snapshot { MusiqueEssai.Seule(MusiqueEssai.musique(VueMusique.Bibliotheque)) }
    @Test fun musiqueEnceintes() = paparazzi.snapshot { MusiqueEssai.Feuille(MusiqueEssai.musique(VueMusique.Lecture)) }
}

class MusiqueMaisonDeplieShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(Pliant.DEPLIE))
    @Test fun musiqueRechercheArtiste() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.cherche(ArtistesEssai.chezCamille, "camille")) }
    @Test fun musiqueArtiste() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.artiste { vue = ArtistesEssai.page; apropos = ArtistesEssai.TEXTE }) }
    @Test fun musiqueDeplie() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.musique(VueMusique.Lecture)) }
    @Test fun musiquePlaylistDeplie() = paparazzi.snapshot { MusiqueEssai.Vue(MusiqueEssai.musique(VueMusique.Bibliotheque) { ouvert = ContenuOuvert(MusiqueEssai.listes[1], ListeMusique.Elements(MusiqueEssai.titres)) }) }
}

class ReglesMusiqueTelephoneTest {
    private val j = MusiqueEssai.joue

    @Test fun `le groupe - son chef, ses membres, son nom`() {
        assertEquals("media_player.a", ReglesEnceintes.chef(j.copy(lecteur = "media_player.b")))
        val (g, autres) = ReglesEnceintes.partage(j); assertEquals(listOf("Séjour", "Cuisine"), g.map { it.nom }); assertEquals(listOf("Bureau", "Voiture"), autres.map { it.nom })
        assertEquals("Séjour + 1", ReglesEnceintes.nom(j)); assertEquals("Bureau", ReglesEnceintes.nom(j.copy(lecteur = "media_player.c")))
        assertEquals("Enceinte", ReglesEnceintes.nom(j.copy(lecteurs = emptyList())))
    }

    private fun client(vu: MutableList<String>, code: Int) = ClientMusique { Porte { m, p, b -> vu += "$m ${p.substringAfter("/lecteur")} ${b?.decodeToString().orEmpty()}"; Answer(code, "{}") } }

    @Test fun `le volume d'une autre enceinte lui est adresse, et revient si Igor refuse`() = runBlocking {
        val vu = mutableListOf<String>(); val m = MusiqueEssai.musique(VueMusique.Lecture)
        m.volume(client(vu, 200), "media_player.b", 30); assertEquals(30, m.volumes["media_player.b"]); assertTrue("media_player.b" in vu[0] && "30" in vu[0]); assertEquals(38, m.etat.lecture!!.volume)
        m.volume(client(vu, 502), "media_player.b", 90); assertEquals(30, m.volumes["media_player.b"]); assertEquals("Music Assistant est hors ligne.", m.etat.avis)
    }

    @Test fun `l'application Musique - un telephone appaire seulement`() {
        fun ici(role: String?, appaire: Boolean = true, vues: Boolean = false) = work.igor.telephone.musique.ReglesAppMusique.ici(appaire, role, vues)
        assertTrue(ici("telephone")); assertTrue("rôle pas encore lu", ici(null)); assertFalse(ici("telephone", appaire = false)); assertFalse(ici("telephone", vues = true))
        assertFalse(ici(work.igor.commun.DeviceRules.TABLET)); assertFalse(ici(work.igor.commun.DeviceRules.CAR))
    }

    @Test fun `la notification mene a ce qui joue, meme avec une playlist ouverte ou une recherche`() {
        for (p in listOf(null, work.igor.telephone.musique.EtatPartout(null, null))) {
            val m = MusiqueEssai.musique(VueMusique.Bibliotheque, partout = p) { ecrit("phares"); ouvert = ContenuOuvert(MusiqueEssai.listes[1]) }
            m.montreLecture(); assertEquals(VueMusique.Lecture, m.etat.vue); assertEquals(null, m.etat.ouvert); assertFalse(m.etat.recherche)
            if (p != null) assertEquals(work.igor.telephone.musique.PageMusiqueTel.Lecture, p.page)
        }
    }

    @Test fun `ajouter et retirer passent par le chef du groupe`() = runBlocking {
        val vu = mutableListOf<String>(); val m = MusiqueEssai.musique(VueMusique.Lecture, l = j.copy(lecteur = "media_player.b"))
        m.groupe(client(vu, 200), "media_player.c", true); m.groupe(client(vu, 200), "media_player.b", false)
        assertTrue("\"lecteur\":\"media_player.a\"" in vu[0] && "joindre" in vu[0]); assertTrue("quitter" in vu[1])
    }

    @Test fun `musique non autorisee ou pas encore connue - la page d'avant, hors ligne - la nouvelle le dit`() = runBlocking {
        for ((code, absente) in listOf(403 to true, 404 to true, 503 to true, 502 to false)) {
            val m = MusiqueTelephone(client = null); m.etat.litLecture(client(mutableListOf(), code)) { 0 }; assertEquals("$code", absente, m.absente)
        }
        assertFalse(MusiqueTelephone(client = null).absente)
    }

    @Test fun `une enceinte disparue - retour a celle par defaut, un refus passager ne vide rien`() = runBlocking {
        val m = MusiqueEssai.musique(VueMusique.Lecture); m.etat.choisitEnceinte("media_player.d"); m.etat.pose(j.copy(lecteur = "media_player.d"), 0)
        for (code in listOf(429, 502)) { m.etat.litLecture(client(mutableListOf(), code)) { 0 }; assertEquals("media_player.d", m.etat.lecture?.lecteur) }
        m.etat.litLecture(client(mutableListOf(), 404)) { 0 }
        assertEquals(null, m.etat.enceinte); assertEquals(null, m.etat.lecture); assertEquals("Cette enceinte n'est plus là", m.etat.avis); assertFalse(m.absente)
    }

    @Test fun `une image en route - le second demandeur la reprend si le premier s'en va`() = runBlocking {
        var n = 0; val e = EtatMusique(VueMusique.Lecture); val bloque = kotlinx.coroutines.CompletableDeferred<Unit>()
        val porte = object : Porte, work.igor.commun.PorteOctets {
            override suspend fun octets(path: String): work.igor.commun.BinaryAnswer { if (n++ == 0) bloque.await(); error("pas de réseau") }
            override suspend fun appel(method: String, path: String, body: ByteArray?) = Answer(500, "{}")
        }
        val c = ClientMusique { porte }
        val un = launch(kotlinx.coroutines.Dispatchers.Unconfined) { e.litImage(c, "a") }
        val deux = launch(kotlinx.coroutines.Dispatchers.Unconfined) { e.litImage(c, "a") }
        assertEquals(1, n); un.cancelAndJoin(); kotlinx.coroutines.withTimeout(20_000) { deux.join() }
        assertEquals("un seul autre essai", 3, n)
    }

    @Test fun `aleatoire sans lecture connue - l'etat est relu d'abord`() = runBlocking {
        val vu = mutableListOf<String>(); val e = EtatMusique(VueMusique.Bibliotheque)
        val c = ClientMusique { Porte { m, p, b -> vu += "$m ${p.substringAfter("/lecteur")} ${b?.decodeToString().orEmpty()}"; Answer(200, if (m == "GET") """{"lecteur":"media_player.a","etat":{"etat":"pause","aleatoire":false},"lecteurs":[]}""" else "{}") } }
        e.ecoute(c, MusiqueEssai.joue.suivants.first(), true)
        assertTrue(vu.toString(), vu[0].startsWith("GET") && "aleatoire" in vu[1] && "/jouer" in vu[2])
    }

    @Test fun `le champ de recherche - ecrire, puis le retour l'efface`() {
        val e = EtatMusique(VueMusique.Bibliotheque); e.ouvreRecherche(clavier = false); e.ecrit("ph"); assertTrue(e.recherche); assertTrue(e.retour()); assertEquals("", e.texte); assertFalse(e.recherche)
    }
}
