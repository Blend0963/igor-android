package work.igor.voiture.ecrans

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import work.igor.voiture.ecrans.musique.ContenuOuvert
import work.igor.voiture.ecrans.musique.VueMusique
import work.igor.voiture.ecrans.telephone.AppelPasse
import work.igor.voiture.ecrans.telephone.AppelVu
import work.igor.voiture.ecrans.telephone.EtatAppel
import work.igor.voiture.ecrans.telephone.EtatTelephone
import work.igor.voiture.ecrans.telephone.LigneTelephone
import work.igor.voiture.ecrans.telephone.LigneVue
import work.igor.voiture.ecrans.telephone.NumeroContact
import work.igor.voiture.ecrans.telephone.ReponseTelephone
import work.igor.voiture.ecrans.telephone.SorteAppel
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.voiture.ecrans.musique.ArriveeMusique
import work.igor.voiture.ecrans.musique.EtatMusique
import work.igor.voiture.ecrans.musique.ListeMusique
import work.igor.voiture.ecrans.musique.PasArrivee
import work.igor.voiture.ecrans.musique.Rayon
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.EnceintePartout
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.GenreEnceinte
import work.igor.voiture.musique.LectureVue
import work.igor.voiture.musique.Repetition
import work.igor.voiture.musique.TypeMusique
import work.igor.voiture.musique.VuePartout
import work.igor.voiture.tunnel.EtatTunnel

/** La page Musique, le tunnel et son avertissement, aux deux gabarits ; aucune cible sous 48 dp. Données inventées. */
abstract class CapturesMusiqueTunnel(config: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config)

    private fun capture(etat: EtatEcrans, reglages: ReglagesAutoradio = Jeu.REGLAGES, ligne: LigneVue? = null, route: RouteVue = RouteVue(), arrivee: ArriveeMusique? = null, voiture: work.igor.voiture.EtatVoiture = Jeu.LECTURE): Pair<List<String>, List<String>> {
        val base = FaussesPortes(voiture, telephone = Jeu.TELEPHONE, reglages = reglages, route = route)
        val portes: PortesAutoradio = if (arrivee != null) object : PortesAutoradio by base { override val arrivee = MutableStateFlow(arrivee) } else if (ligne == null) base else object : PortesAutoradio by base { override val appels = FausseLigne(ligne) }
        val cibles = mutableSetOf<String>(); val textes = mutableSetOf<String>(); val petites = mutableSetOf<String>()
        paparazzi.snapshot {
            val racine = LocalView.current
            Box(Modifier.fillMaxSize().onGloballyPositioned {
                cibles.clear(); textes.clear(); petites.clear()
                val min = 48 * racine.resources.displayMetrics.density - 0.5f
                for (n in (racine as RootForTest).semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)) {
                    n.config.getOrNull(SemanticsProperties.Text)?.let { t -> textes += t.joinToString(" ") { it.text } }
                    val nom = n.config.getOrNull(SemanticsActions.OnClick)?.label ?: continue
                    cibles += nom
                    if (n.tropPetite(min)) petites += nom
                }
            }) { HoteAutoradio(portes, etat, horloge = { Jeu.MAINTENANT }, zone = Jeu.ZONE) }
        }
        assertTrue("cibles de moins de 48 dp : $petites", petites.isEmpty())
        return cibles.toList() to textes.toList()
    }

    // Des pochettes dessinées ici, jamais de vraies : un dégradé et un astre.
    private val couleurs = listOf(0xFF241A52 to 0xFF8E6BC9, 0xFFB4483C to 0xFFF2B266, 0xFF123A48 to 0xFF5FA3AE, 0xFF2D0F2E to 0xFFE0508C, 0xFF1F4A32 to 0xFFDCE0A8, 0xFF1C2230 to 0xFFE8D7A8)
    private fun pochette(n: Int): ImageBitmap {
        val b = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888); val c = Canvas(b); val (bas, haut) = couleurs[n % couleurs.size]
        c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, 300f, haut.toInt(), bas.toInt(), Shader.TileMode.CLAMP) })
        c.drawCircle(90f + 40 * (n % 4), 150f, 50f, Paint().apply { isAntiAlias = true; color = 0xE6FFF1C8.toInt() }); c.drawRect(0f, 200f, 300f, 300f, Paint().apply { color = bas.toInt() })
        return b.asImageBitmap()
    }
    private fun titre(n: Int, nom: String, artiste: String, s: Int) = ElementMusique("x://track/$n", TypeMusique.Titre, nom, artiste, "Un album", s, "i$n")
    private val titres = listOf(
        titre(1, "Les phares dans la brume", "Groupe inventé", 214), titre(2, "Nationale 12", "Camille Untel", 187), titre(3, "Un très long titre qui n'en finit pas de se dérouler sur la route", "Orchestre des Aulnaies", 402),
        titre(4, "Pluie d'été", "Camille Untel", 199), titre(5, "Station-service", "Groupe inventé", 251), titre(6, "Retour", "Les Peupliers", 230), titre(7, "Minuit au péage", "Les Peupliers", 305), titre(8, "Val-Songe", "Orchestre", 280),
    )
    private val listes = listOf("Longue route", "Dimanche", "Nuit calme", "Pluie", "Tout va vite", "Au bord de l'eau").mapIndexed { i, n -> ElementMusique("x://playlist/$i", TypeMusique.Playlist, n, image = "i${i + 1}") }
    private fun musique(vue: VueMusique, rayon: Rayon = Rayon.Playlists, f: EtatMusique.() -> Unit) = EtatEcrans().also { e -> e.ouvreMusique(EtatMusique(vue, rayon).apply { for (i in 1..8) images["i$i"] = pochette(i - 1); f() }) }
    private fun EtatMusique.enCours(l: LectureVue = joue) { pose(l, Jeu.MAINTENANT); val p = pochette(0); pose(p, EtatMusique.couleurDe(p)) }
    private val joue = LectureVue("media_player.x", EtatLecture.Lecture, "Les phares dans la brume", "Groupe inventé", "Un album", 214, 71, 55, true, Repetition.Tout, null, titres.drop(1))

    @Test fun musiqueSonCoupe() {
        val (c, _) = capture(musique(VueMusique.Lecture) { enCours(); pose(joue.copy(volume = 0), 0) })
        assertTrue("Rétablir le son" in c)
    }

    @Test fun musiqueLecture() {
        val (c, t) = capture(musique(VueMusique.Lecture) { enCours() })
        assertTrue(c.containsAll(listOf("Pause", "Lecture aléatoire", "Répéter ce titre", "Ajouter aux favoris", "Lecture", "Bibliothèque", "Radios", "À suivre", "Rechercher")))
        assertTrue("1:11" in t && "3:34" in t)
    }
    @Test fun musiqueLongTitre() { capture(musique(VueMusique.Lecture) { enCours(joue.copy(titre = titres[2].nom, artiste = titres[2].artiste, etat = EtatLecture.Pause, dureeS = null, aleatoire = false, repetition = Repetition.Un)); avis = "Ajouté aux favoris" }) }
    @Test fun musiqueBibliotheque() {
        val c = capture(musique(VueMusique.Bibliotheque) { enCours(); rayons[Rayon.Playlists] = ListeMusique.Elements(listes) }).first
        assertTrue(c.containsAll(listOf("Playlists", "Radios", "Ouvrir : Dimanche", "Voir la lecture")))
    }
    @Test fun musiqueFavoris() {
        val c = capture(musique(VueMusique.Bibliotheque, Rayon.Favoris) { enCours(); rayons[Rayon.Favoris] = ListeMusique.Elements(titres) }).first
        assertTrue(c.containsAll(listOf("Écouter : Nationale 12", "Écouter après : Nationale 12"))); assertFalse(c.any { "Mix" in it })
    }
    @Test fun musiquePlaylist() {
        val c = capture(musique(VueMusique.Bibliotheque) { enCours(joue.copy(titre = "Nationale 12", artiste = "Camille Untel")); ouvert = ContenuOuvert(listes[0], ListeMusique.Elements(titres.map { it.copy(dureeS = null) })) }).first
        assertTrue(c.containsAll(listOf("Écouter", "Aléatoire", "Retour", "Écouter : Pluie d'été")))
    }
    @Test fun musiquePlaylistLongue() {
        val c = capture(musique(VueMusique.Bibliotheque) { enCours(); ouvert = ContenuOuvert(listes[0], ListeMusique.Elements(titres.take(1)), 200, 450) }).first
        assertTrue(c.contains("Afficher la suite"))
    }
    @Test fun musiquePlaylistEnPreparation() { assertTrue(capture(musique(VueMusique.Bibliotheque) { enCours(); ouvert = ContenuOuvert(listes[0]) }).second.contains("Chargement")) }
    private val podcast = ElementMusique("x://podcast/1", TypeMusique.Podcast, "Les nuits de la route", "Radio inventée", image = "i4")
    @Test fun musiqueEpisodes() {
        val l = listOf("Traverser l'hiver sans quitter la nationale : récit d'un aller simple, première partie", "Le dernier péage", "Stations oubliées", "Un pont, deux rives").mapIndexed { i, n -> ElementMusique("x://podcast_episode/$i", TypeMusique.Episode, n, dureeS = 2520 + 700 * i, image = "i${i + 2}", date = "2026-12-${28 - 7 * i}") }
        val (c, t) = capture(musique(VueMusique.Bibliotheque, Rayon.Podcasts) { enCours(); ouvert = ContenuOuvert(podcast, ListeMusique.Elements(l), 200, 312) })
        assertTrue(c.containsAll(listOf("Lire", "Écouter : Le dernier péage"))); assertFalse("Aléatoire" in c); assertTrue("$t", t.any { "28 décembre 2026" in it } && "Radio inventée · 312 épisodes" in t)
    }
    @Test fun musiqueSansEpisodes() { assertTrue("Lire" in capture(musique(VueMusique.Bibliotheque, Rayon.Podcasts) { ouvert = ContenuOuvert(podcast, ListeMusique.Refus(work.igor.voiture.musique.ClientMusique.phrase(404, "sans_episodes"))) }).first) }
    @Test fun musiquePlaylistRefus() { capture(musique(VueMusique.Bibliotheque) { ouvert = ContenuOuvert(listes[1], ListeMusique.Refus("Le détail demande un Igor plus récent.")) }) }
    /** Le menu à trois points : ses actions, le cœur plein, puis le choix d'une playlist d'Igor. */
    @Test fun musiqueMenu() { val (c, t) = capture(musique(VueMusique.Lecture) { enCours(joue.copy(courant = titres[0].copy(favori = true))); menu.ouvre(titres[0]) }); assertTrue("$c $t", listOf("Lancer un mix", "Ajouter à une playlist", "Voir l'artiste").all { m -> t.any { m in it } || c.any { m in it } }) }
    @Test fun musiqueMenuPlaylists() { val (_, t) = capture(musique(VueMusique.Lecture) { enCours(joue.copy(courant = titres[0])); menu.ouvre(titres[0]); menu.choix = true; menu.playlistsPourEssai(listes.take(3)) }); assertTrue("$t", "Nouvelle playlist" in t) }
    @Test fun musiqueLectureMix() { val c = capture(musique(VueMusique.Lecture) { enCours(joue.copy(courant = titres[0])) }).first; assertTrue("$c", "Autres actions : ${titres[0].nom}" in c && "Enceintes" in c) }
    // La recherche groupée et la page d'artiste (croquis 240).
    private fun cherche(r: work.igor.voiture.musique.ResultatsMusique?, mots: String, clavier: Boolean = false, f: EtatMusique.() -> Unit = {}) = musique(VueMusique.Lecture) { images.putAll(ArtistesEssai.images); enCours(); ouvreRecherche(mots); clavierOuvert = clavier; groupes = r; f() }
    @Test fun musiqueRecherche() { assertTrue(capture(cherche(ArtistesEssai.chezCamille, "camille", clavier = true)).first.contains("Ouvrir : Camille Untel")) }
    @Test fun musiqueRechercheArtiste() {
        val (c, t) = capture(cherche(ArtistesEssai.chezCamille, "camille"))
        assertTrue(c.containsAll(listOf("Ouvrir : Camille Untel", "Lire", "Écouter : Nationale 12", "Effacer", "Retour"))); assertTrue("Meilleurs titres" in t); assertTrue(c.containsAll(listOf("Écouter après : Nationale 12", "Autres actions : Nationale 12")))
    }
    @Test fun musiqueRechercheTitre() { val (c, t) = capture(cherche(ArtistesEssai.unTitre, "nationale 12")); assertTrue("Titres" in t && "Écouter : Nationale 12" in c) }
    /** Sans sa ligne, les deux gestes restent sur la carte du meilleur résultat. */
    @Test fun musiqueRechercheTitreSeul() { val c = capture(cherche(ArtistesEssai.unTitre.copy(titres = ArtistesEssai.unTitre.titres.drop(1)), "nationale 12")).first; assertTrue("Autres actions : Nationale 12" in c && "Écouter après : Nationale 12" in c) }
    @Test fun musiqueRecherchePodcast() { assertTrue("Ouvrir : Le jazz en dix nuits" in capture(cherche(ArtistesEssai.unPodcast, "jazz")).first) }
    @Test fun musiqueRechercheVide() { assertTrue("Aucun résultat" in capture(cherche(work.igor.voiture.musique.ResultatsMusique(), "zzzz") { resultats = ListeMusique.Elements(emptyList()) }).second) }
    private fun artiste(f: work.igor.voiture.ecrans.musique.EtatArtiste.() -> Unit) = cherche(ArtistesEssai.chezCamille, "camille") { ouvre(ArtistesEssai.camille); artiste!!.f() }
    @Test fun musiqueArtiste() {
        val (c, t) = capture(artiste { vue = ArtistesEssai.page; apropos = ArtistesEssai.TEXTE })
        assertTrue(c.containsAll(listOf("Lire", "Écouter : Retour", "Rechercher"))); assertTrue("4 albums" in t && "Artiste" in t); assertFalse("Écouter : Les arcs" in c)
    }
    @Test fun musiqueArtisteAlbums() { capture(artiste { vue = ArtistesEssai.page; defile.requestScrollToItem(6) }) }
    @Test fun musiqueArtistePropos() { val t = capture(artiste { vue = ArtistesEssai.page; apropos = ArtistesEssai.TEXTE; defile.requestScrollToItem(12) }).second; assertTrue("Wikipédia" in t && "Artistes proches" in t) }
    /** Cinquante albums, cinquante playlists : seuls ceux à l'écran existent, donc demandent leur image. */
    @Test fun musiqueRangeesLongues() {
        val albums = (1..50).map { ElementMusique("x://album/$it", TypeMusique.Album, "Album $it", annee = "2020") }
        val c = capture(artiste { vue = work.igor.voiture.musique.ArtisteVue("Camille Untel", albums = albums) }).first; assertTrue("Ouvrir : Album 1" in c); assertFalse("Ouvrir : Album 50" in c)
        val r = capture(musique(VueMusique.Bibliotheque, Rayon.Albums) { enCours(); rayons[Rayon.Albums] = ListeMusique.Elements(albums) }).first; assertTrue("Ouvrir : Album 1" in r); assertFalse("Ouvrir : Album 50" in r)
    }
    @Test fun musiqueArtisteCharge() { assertTrue("Chargement" in capture(artiste { }).second) }
    private val stations = listOf("radiobrowser://radio/a" to "Onde inventée", "deezer--x://radio/1" to "Radio des Peupliers", "radiobrowser://radio/b" to "Jazz de nuit").mapIndexed { i, (u, n) -> ElementMusique(u, TypeMusique.Radio, n, image = "i${i + 1}") } + ElementMusique("library://radio/4", TypeMusique.Radio, "Le Phare FM")
    @Test fun musiqueRadios() {
        val c = capture(musique(VueMusique.Radios) { enCours(); favorites = stations.take(2); rayons[Rayon.Radios] = ListeMusique.Elements(stations.drop(2)) }).first
        assertTrue(c.containsAll(listOf("Mes stations", "Radio Browser", "Deezer", "Écouter : Le Phare FM", "Retirer de mes stations : Onde inventée"))); assertFalse("Ajouter à mes stations : Jazz de nuit" in c)
    }
    @Test fun musiqueRadiosVide() { assertTrue(capture(musique(VueMusique.Radios) { rayons[Rayon.Radios] = ListeMusique.Elements(emptyList()) }).second.any { it.startsWith("Aucune station") }) }
    @Test fun musiqueRadiosRecherche() {
        val c = capture(musique(VueMusique.Radios) { enCours(); favorites = stations.take(1); ouvreRecherche("jazz", source = work.igor.voiture.ecrans.musique.SourceRadio.RadioBrowser); clavierOuvert = false; resultats = ListeMusique.Elements(stations) }).first
        assertTrue("Ajouter à mes stations : Jazz de nuit" in c); assertFalse(c.any { "Radio des Peupliers" in it })
    }
    @Test fun musiqueSuite() { capture(musique(VueMusique.Suite) { enCours() }) }
    @Test fun musiqueAbsente() { capture(musique(VueMusique.Lecture) { panne = "L'enceinte « Autoradio » n'est pas encore dans Music Assistant." }) }

    // ── La musique partout (croquis 239, planche 4) ──
    private fun enc(g: GenreEnceinte, nom: String, joue: Boolean = false, present: Boolean = true) =
        EnceintePartout(g, nom, "media_player.${g.mot}", if (joue) EtatLecture.Lecture else EtatLecture.Arret, g == GenreEnceinte.Voiture, present, if (joue) "Nationale 12" else null, if (joue) "Camille Untel" else null, dureeS = 187, positionS = 92)
    private fun quatre(la: GenreEnceinte) = listOf(enc(GenreEnceinte.Telephone, "Téléphone", la == GenreEnceinte.Telephone), enc(GenreEnceinte.Voiture, "Autoradio", la == GenreEnceinte.Voiture), enc(GenreEnceinte.Pc, "PC", present = false), enc(GenreEnceinte.Maison, "Séjour"))
        .let { l -> VuePartout(l, l.first { it.genre == la }, null) }
    private fun enceintes(la: GenreEnceinte, f: work.igor.voiture.ecrans.musique.EtatEnceintes.() -> Unit = {}) = musique(VueMusique.Lecture) { enCours(); enceintes = true; partout.vue = quatre(la); partout.image = pochette(1); partout.f() }
    @Test fun enceintesIci() {
        val (c, t) = capture(enceintes(GenreEnceinte.Voiture))
        assertTrue(c.containsAll(listOf("Déplacer la musique : Téléphone", "Déplacer la musique : Séjour", "Déplacer la musique : PC", "Voir la lecture"))); assertTrue(t.any { "En lecture" in it })
    }
    @Test fun enceintesAilleurs() { assertTrue(capture(enceintes(GenreEnceinte.Telephone)).second.any { "Continuer ici" in it }) }
    @Test fun enceintesAttente() { assertTrue(capture(enceintes(GenreEnceinte.Voiture) { vers = GenreEnceinte.Maison }).second.any { "Passage en cours" in it }) }
    @Test fun enceintesRefus() { assertTrue(capture(enceintes(GenreEnceinte.Voiture) { refus = GenreEnceinte.Pc to "L'appareil est éteint ou hors ligne." }).second.any { "hors ligne" in it }) }
    @Test fun enceintesPanne() { capture(musique(VueMusique.Lecture) { enCours(); enceintes = true; partout.panne = "Igor est hors ligne." }) }
    private fun arrive(p: PasArrivee = PasArrivee.Propose, titre: String = "Nationale 12") = ArriveeMusique(quatre(GenreEnceinte.Telephone).joue!!.copy(titre = titre), Jeu.MAINTENANT, pochette(1), p)
    private val arret = Jeu.LECTURE.copy(mesures = Jeu.LECTURE.mesures + (Pids.VITESSE to Jeu.LECTURE.mesures.getValue(Pids.VITESSE).copy(valeur = 0.0)))
    @Test fun arriveeArret() {
        val (c, t) = capture(EtatEcrans(), arrivee = arrive(), voiture = arret)
        assertTrue(c.containsAll(listOf("Continuer ici", "Plus tard"))); assertTrue(t.toString(), "Sur le téléphone, 1:32" in t)
    }
    @Test fun arriveeSurMusique() { capture(musique(VueMusique.Lecture) { enCours() }, arrivee = arrive(titre = titres[2].nom), voiture = arret) }
    @Test fun arriveeGuidage() { assertTrue("Continuer ici" in capture(EtatEcrans(), route = JeuRoute.route(JeuRoute.GUIDEE), arrivee = arrive()).first) }
    @Test fun arriveePrise() { assertFalse("Continuer ici" in capture(EtatEcrans(), route = JeuRoute.route(JeuRoute.GUIDEE), arrivee = arrive(PasArrivee.Prise)).first) }
    @Test fun arriveeRefusee() { capture(EtatEcrans(), arrivee = arrive(PasArrivee.Refusee("L'appareil est éteint ou hors ligne.")), voiture = arret) }

    private val applis = listOf(ApplicationVue("org.exemple.musique", "Deezer", GenreApplication.Musique, true, internet = true))
    private fun regl(e: EtatTunnel, raison: String? = null) = Jeu.REGLAGES.copy(applications = applis, tunnel = TunnelVu(e, raison))
    private fun page() = EtatEcrans(Onglet.Reglages, PageReglages.Tunnel)
    @Test fun tunnelAbsent() { assertTrue(capture(page(), regl(EtatTunnel.Absent)).first.any { it.startsWith("Fichier") }) }
    @Test fun tunnelConnecte() { capture(page(), regl(EtatTunnel.Connecte)) }
    @Test fun tunnelAAutoriser() { capture(page(), regl(EtatTunnel.Autorisation)) }
    @Test fun tunnelEnPanne() { capture(page(), regl(EtatTunnel.Connexion, "le serveur ne répond pas")) }
    @Test fun reglagesAccueil() { capture(EtatEcrans(Onglet.Reglages), regl(EtatTunnel.Connecte)) }
    @Test fun routeEnDirect() { assertTrue("Revenir au tunnel" in capture(EtatEcrans(), regl(EtatTunnel.Direct)).first) }
    // ── La page Téléphone, sur la même grille que la musique ──
    private val appels = listOf(
        AppelPasse("Paul", "0600000001", SorteAppel.Manque, Jeu.MAINTENANT - 3_600_000), AppelPasse("Marie", "0600000002", SorteAppel.Recu, Jeu.MAINTENANT - 9_000_000),
        AppelPasse(null, "0100000003", SorteAppel.Passe, Jeu.MAINTENANT - 90_000_000), AppelPasse("Garage Untel", "0100000004", SorteAppel.Refuse, Jeu.MAINTENANT - 95_000_000),
        AppelPasse("Camille Untel", "0600000005", SorteAppel.Recu, Jeu.MAINTENANT - 180_000_000), AppelPasse("Orchestre des Aulnaies", "0100000006", SorteAppel.Passe, Jeu.MAINTENANT - 200_000_000),
    )
    private val media = MusiqueVue("Musique", "Un titre assez long pour voir la coupe", "Un artiste", true)
    private fun telephone(vue: LigneVue, f: EtatTelephone.() -> Unit = {}) = capture(EtatEcrans().also { it.ouvreTelephone(EtatTelephone().apply { derniers = appels }.apply(f)) }, ligne = vue)
    @Test fun telephoneAucunAppel() { assertTrue(telephone(LigneVue(AppelVu(EtatAppel.Aucun, null), media.copy(joue = false))).first.containsAll(listOf("Fermer le téléphone", "Chercher un contact", "Appeler Paul"))) }
    @Test fun telephoneSonne() { assertTrue(telephone(LigneVue(AppelVu(EtatAppel.Sonne, "Paul"), media)).first.containsAll(listOf("Répondre", "Raccrocher"))) }
    @Test fun telephoneEnCours() { telephone(LigneVue(AppelVu(EtatAppel.EnCours, "Marie"), null)) { refus = ReponseTelephone.Refus("Le téléphone n'est pas dans la voiture.", discret = true) } }
    @Test fun telephoneRecherche() {
        telephone(LigneVue(AppelVu(EtatAppel.Aucun, null), media)) {
            texte = "pa"; clavierOuvert = true
            contacts = listOf(NumeroContact("Paul", "06 00 00 00 01", "mobile"), NumeroContact("Paul", "01 00 00 00 01", "travail"), NumeroContact("Pascale", "06 00 00 00 07", "mobile"))
        }
    }
    @Test fun telephoneQuestion() { assertTrue("Appeler" in telephone(LigneVue(AppelVu(EtatAppel.Aucun, null), media)) { aConfirmer = NumeroContact("Paul", "0600000001", "mobile") }.first) }

    @Test fun avertissementDeezer() {
        val e = EtatEcrans(); e.demande(GesteAutoradio.OuvrirApplication("org.exemple.musique"), Jeu.LECTURE, regl(EtatTunnel.Connecte))
        assertTrue(capture(e, regl(EtatTunnel.Connecte)).first.containsAll(listOf("Annuler", "Quitter le tunnel", "Ouvrir sans Internet")))
    }
    @Test fun avertissementWaze() { val e = EtatEcrans(); e.demande(GesteAutoradio.Waze("https://waze.com/ul"), Jeu.LECTURE, regl(EtatTunnel.Connecte)); capture(e, regl(EtatTunnel.Connecte)) }
}

private class FausseLigne(v: LigneVue) : LigneTelephone {
    override val vue = MutableStateFlow(v)
    private val rien = ReponseTelephone.Ok(Unit)
    // Rien ne change pendant la capture : les réponses n'arrivent jamais.
    override suspend fun relit(): ReponseTelephone<Unit> = awaitCancellation()
    override suspend fun derniers(): ReponseTelephone<List<AppelPasse>> = awaitCancellation()
    override suspend fun cherche(texte: String): ReponseTelephone<List<NumeroContact>> = awaitCancellation()
    override suspend fun appelle(numero: String) = rien
    override suspend fun repond() = rien
    override suspend fun raccroche() = rien
    override suspend fun musique(c: CommandeMusique) = rien
}

private fun gabaritMT(largeur: Int, hauteur: Int, dpi: Int, densite: Density) = DeviceConfig.NEXUS_7.copy(
    screenWidth = largeur, screenHeight = hauteur, xdpi = dpi, ydpi = dpi, density = densite, orientation = ScreenOrientation.LANDSCAPE,
)
class MusiqueTunnel1024Shots : CapturesMusiqueTunnel(gabaritMT(1024, 600, 160, Density.MEDIUM))
class MusiqueTunnel1280Shots : CapturesMusiqueTunnel(gabaritMT(1280, 720, 240, Density.HIGH))
