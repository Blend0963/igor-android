package work.igor.voiture.ecrans.musique

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.ModeJouer
import work.igor.voiture.musique.ReponseMusique
import work.igor.voiture.musique.TypeMusique

/* Le menu à trois points d'un titre, le même à l'autoradio et au téléphone, sans rien dessiner. */

enum class ActionMusique(val nom: String) {
    Apres("Écouter après"), Mix("Lancer un mix"), Playlist("Ajouter à une playlist"), Aimer("Ajouter aux favoris"), Artiste("Voir l'artiste"),
    Retirer("Retirer de la playlist"), Supprimer("Supprimer la playlist"),
}

/** Le menu ouvert ; fermé : [element] est null. */
class EtatMenu {
    var element by mutableStateOf<ElementMusique?>(null)
        private set
    /** Le choix de la playlist a pris la place des actions. */
    var choix by mutableStateOf(false)
    /** Les playlists d'Igor ; null : pas encore lues. */
    var playlists by mutableStateOf<List<ElementMusique>?>(null)
        internal set
    var refus by mutableStateOf<String?>(null)
        internal set
    /** Le nom de la nouvelle playlist en cours de saisie ; null : aucune. */
    var nom by mutableStateOf<String?>(null)
    /** « Supprimer la playlist » touché une fois : le second appui supprime. */
    var confirme by mutableStateOf(false)
        internal set

    fun ouvre(x: ElementMusique) { ferme(); element = x }
    /** Pour une capture. */
    fun playlistsPourEssai(l: List<ElementMusique>) { playlists = l }
    fun ferme() { element = null; choix = false; playlists = null; refus = null; nom = null; confirme = false }
    /** Un pas en arrière ; faux : il était déjà fermé. */
    fun retour(): Boolean { if (element == null) return false; if (nom != null) nom = null else if (choix) choix = false else ferme(); return true }
}

object ReglesMenu {
    /** Ce qu'offre le menu de [x], ouvert dans la page [dans] ; [enCours] : ce qui joue, le seul titre que Music Assistant sache aimer. */
    fun actions(x: ElementMusique, dans: ElementMusique?, enCours: ElementMusique?): List<ActionMusique> = if (x.uri.isEmpty()) emptyList() else listOfNotNull(
        ActionMusique.Apres.takeIf { ReglesMusique.apres(x) && x.uri != enCours?.uri },
        ActionMusique.Mix.takeIf { ReglesMusique.mixable(x) },
        ActionMusique.Playlist.takeIf { x.type == TypeMusique.Titre },
        ActionMusique.Aimer.takeIf { x.type == TypeMusique.Titre && x.uri == enCours?.uri },
        ActionMusique.Artiste.takeIf { !x.artiste.isNullOrBlank() && (x.type == TypeMusique.Titre || x.type == TypeMusique.Album) },
        ActionMusique.Retirer.takeIf { x.type == TypeMusique.Titre && dans?.dIgor == true },
        ActionMusique.Supprimer.takeIf { x.dIgor },
    )

    /** Le nom d'une playlist créée sans clavier. */
    fun nomDuJour(jour: LocalDate = LocalDate.now()): String = "Playlist du " + jour.format(DateTimeFormatter.ofPattern("d MMMM", Locale.FRENCH)).replaceFirst(Regex("^1 "), "1er ")
}

/** Le menu de [x] a-t-il quelque chose à offrir ? */
fun EtatMusique.aUnMenu(x: ElementMusique): Boolean = ReglesMenu.actions(x, ouvert?.element, lecture?.courant).isNotEmpty()
val EtatMusique.actionsDuMenu: List<ActionMusique> get() = menu.element?.let { ReglesMenu.actions(it, ouvert?.element, lecture?.courant) }.orEmpty()

/** Le mot d'une action, dans l'état où elle est. */
fun EtatMusique.motDe(a: ActionMusique): String = if (a == ActionMusique.Aimer && gardee) motCoeur else if (a == ActionMusique.Supprimer && menu.confirme) "Confirmer" else a.nom

/** Une action du menu. [avantDeJouer] : où jouer ; faux arrête le geste. */
suspend fun EtatMusique.agit(c: ClientMusique, a: ActionMusique, avantDeJouer: suspend () -> Boolean = { true }) {
    val x = menu.element ?: return
    if (a == ActionMusique.Playlist) { menu.choix = true; litPlaylists(c); return }
    if (a == ActionMusique.Supprimer && !menu.confirme) { menu.confirme = true; return }
    menu.ferme()
    when (a) {
        ActionMusique.Apres -> if (avantDeJouer()) joue(c, x, ModeJouer.Ensuite)
        ActionMusique.Mix -> if (avantDeJouer()) mix(c, x)
        ActionMusique.Aimer -> favori(c)
        ActionMusique.Artiste -> voisArtiste(c, x)
        ActionMusique.Retirer -> ouvert?.let { o -> dit(c.retire(o.element, x), "Retiré de « ${o.element.nom} »") { sansTitre(o.element, x) } }
        ActionMusique.Supprimer -> dit(c.supprimePlaylist(x), "Playlist supprimée") { if (ouvert?.element?.uri == x.uri) fermeDessus(); relitRayon(c, Rayon.Playlists) }
        ActionMusique.Playlist -> Unit
    }
}

private suspend fun EtatMusique.litPlaylists(c: ClientMusique) = when (val r = c.bibliotheque(TypeMusique.Playlist)) {
    is ReponseMusique.Refus -> menu.refus = r.phrase
    is ReponseMusique.Ok -> menu.playlists = r.valeur.filter { it.dIgor }
}

/** Le titre du menu va dans [playlist] ; null : dans une nouvelle, nommée [nom]. */
suspend fun EtatMusique.ajoute(c: ClientMusique, playlist: ElementMusique?, nom: String = ReglesMenu.nomDuJour()) {
    val x = menu.element ?: return; val n = nom.trim().take(100).ifEmpty { ReglesMenu.nomDuJour() }
    menu.ferme()
    dit(if (playlist != null) c.ajoute(playlist, x) else c.creePlaylist(n, x), "Ajouté à « ${playlist?.nom ?: n} »") { relitRayon(c, Rayon.Playlists) }
}

/** La page de l'artiste d'un titre : Igor ne connaît que son nom, elle se trouve par lui. */
private suspend fun EtatMusique.voisArtiste(c: ClientMusique, x: ElementMusique) {
    val nom = x.artiste ?: return
    when (val r = c.cherche(nom, TypeMusique.Artiste)) {
        is ReponseMusique.Refus -> avis = r.phrase
        is ReponseMusique.Ok -> r.valeur.artistes.let { l -> l.firstOrNull { it.nom.equals(nom, true) } ?: l.firstOrNull { nom.startsWith(it.nom, true) } }?.let(::ouvre) ?: run { avis = "Artiste introuvable" }
    }
}

/** Ce podcast est-il suivi ? Le rayon relu, ou le geste qui vient d'être fait, l'emporte sur ce que disait la page. */
fun EtatMusique.suivi(x: ElementMusique): Boolean = suivis[x.uri] ?: (rayons[Rayon.Podcasts] as? ListeMusique.Elements)?.elements?.firstOrNull { it.uri == x.uri }?.favori ?: x.favori

suspend fun EtatMusique.suis(c: ClientMusique, x: ElementMusique) {
    val oui = !suivi(x); suivis[x.uri] = oui
    val r = c.suis(x, oui)
    if (r is ReponseMusique.Refus) suivis[x.uri] = !oui
    dit(r, if (oui) "Podcast suivi" else "Podcast retiré") { relitRayon(c, Rayon.Podcasts) }
}

private suspend fun EtatMusique.dit(r: ReponseMusique<Unit>, fait: String, ensuite: suspend () -> Unit) {
    avis = if (r is ReponseMusique.Refus) r.phrase else fait
    if (r is ReponseMusique.Ok) ensuite()
}
