package work.igor.voiture.ecrans.musique

import android.graphics.Bitmap
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import work.igor.theme.clavier.EtatClavier
import work.igor.voiture.ecrans.route.ReglesChercher
import work.igor.theme.clavier.Touche
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ContenuMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.LectureVue
import work.igor.voiture.musique.ModeJouer
import work.igor.voiture.musique.ReponseMusique
import work.igor.voiture.musique.ResultatsMusique
import work.igor.voiture.musique.TypeMusique

/** Les vues de la page Musique (croquis 238) ; les radios ont la leur. */
enum class VueMusique(val nom: String) { Lecture("Lecture"), Bibliotheque("Bibliothèque"), Radios("Radios"), Suite("À suivre") }

/** Les rayons de la bibliothèque. */
enum class Rayon(val nom: String, val type: TypeMusique, val favoris: Boolean = false) {
    Playlists("Playlists", TypeMusique.Playlist), Radios("Radios", TypeMusique.Radio), Favoris("Favoris", TypeMusique.Titre, true), Albums("Albums", TypeMusique.Album),
    Artistes("Artistes", TypeMusique.Artiste), Titres("Titres", TypeMusique.Titre), Podcasts("Podcasts", TypeMusique.Podcast),
}

/** D'où vient une station : les favorites de la maison, ou une des deux sources de Music Assistant. */
enum class SourceRadio(val nom: String) { Mes("Mes stations"), RadioBrowser("Radio Browser"), Deezer("Deezer") }

/** Les boutons du lecteur ; [mot] est la commande d'Igor. */
enum class CommandeLecteur(val mot: String) { Basculer("basculer"), Suivant("suivant"), Precedent("precedent"), Aleatoire("aleatoire"), Repetition("repetition"), Plus("plus"), Moins("moins"), Muet("muet") }

/** Ce que montre une liste : un rayon, une recherche, ou le contenu d'une playlist. */
sealed interface ListeMusique {
    data object EnCours : ListeMusique
    data class Refus(val phrase: String) : ListeMusique
    data class Elements(val elements: List<ElementMusique>) : ListeMusique
}

/** Une playlist, un album, un artiste ou un podcast ouvert ; [recus] sur [total] : la suite se demande. */
data class ContenuOuvert(val element: ElementMusique, val liste: ListeMusique = ListeMusique.EnCours, val recus: Int = 0, val total: Int = 0, val suiteEnCours: Boolean = false) {
    val suite: Boolean get() = liste is ListeMusique.Elements && recus < total
}

object ReglesMusique {
    /** Un titre s'ajoute à l'instant ; un album, une playlist ou une radio prend la place de la file. */
    fun mode(e: ElementMusique): ModeJouer = if (e.type == TypeMusique.Titre) ModeJouer.Maintenant else ModeJouer.Remplacer

    /** Le bouton touché se voit tout de suite ; la réponse d'Igor le confirme ou le défait. */
    fun attendu(l: LectureVue, c: CommandeLecteur): LectureVue = when (c) {
        CommandeLecteur.Basculer -> when (l.etat) { EtatLecture.Lecture -> l.copy(etat = EtatLecture.Pause); EtatLecture.Pause -> l.copy(etat = EtatLecture.Lecture); else -> l }
        CommandeLecteur.Aleatoire -> l.copy(aleatoire = !l.aleatoire)
        CommandeLecteur.Repetition -> l.copy(repetition = l.repetition.suivante)
        CommandeLecteur.Plus -> l.copy(volume = l.volume?.let { (it + PAS).coerceAtMost(100) })
        CommandeLecteur.Moins -> l.copy(volume = l.volume?.let { (it - PAS).coerceAtLeast(0) })
        else -> l
    }

    /** Où en est le morceau : la dernière position reçue, qui avance quand il joue. */
    fun position(l: LectureVue, recueA: Long, maintenant: Long): Int? {
        val p = l.positionS ?: return null
        val s = if (l.etat == EtatLecture.Lecture) p + ((maintenant - recueA).coerceAtLeast(0) / 1000).toInt() else p
        return l.dureeS?.let { s.coerceIn(0, it) } ?: s
    }

    fun duree(s: Int): String = if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)

    /** Les résultats d'une recherche en une seule rangée : le meilleur de chaque genre d'abord, puis le suivant de chacun. */
    fun melange(r: ResultatsMusique): List<ElementMusique> {
        val genres = listOf(r.titres, r.artistes, r.albums, r.playlists, r.podcasts, r.radios)
        return (0 until (genres.maxOfOrNull { it.size } ?: 0)).flatMap { i -> genres.mapNotNull { it.getOrNull(i) } }
    }

    /** La source d'une station, lue dans son adresse ; null : rangée dans la bibliothèque, sans source dite. */
    fun source(e: ElementMusique): SourceRadio? = when { e.uri.startsWith("radiobrowser") -> SourceRadio.RadioBrowser; e.uri.startsWith("deezer") -> SourceRadio.Deezer; else -> null }

    /** Sous le nom, dans une recherche. */
    fun sousNom(e: ElementMusique): String = if (e.type == TypeMusique.Radio) source(e)?.nom ?: "Radio" else genre(e.type)

    /** Un titre, une radio et un épisode se jouent ; le reste s'ouvre. */
    fun sOuvre(e: ElementMusique): Boolean = e.type == TypeMusique.Playlist || e.type == TypeMusique.Album || e.type == TypeMusique.Artiste || e.type == TypeMusique.Podcast

    /** « Écouter après » : un titre ou un épisode. */
    fun apres(e: ElementMusique): Boolean = e.uri.isNotEmpty() && (e.type == TypeMusique.Titre || e.type == TypeMusique.Episode)
    /** Un mix s'inspire d'un titre. */
    fun mixable(e: ElementMusique): Boolean = e.uri.isNotEmpty() && e.type == TypeMusique.Titre

    /** « 128 épisodes », sous le nom de ce qui est ouvert ; null : la liste n'est pas là. */
    fun combien(o: ContenuOuvert?): String? {
        val l = (o?.liste as? ListeMusique.Elements)?.elements?.takeIf { it.isNotEmpty() } ?: return null
        val n = maxOf(o.total, l.size)
        return "$n " + (if (o.element.type == TypeMusique.Podcast) "épisode" else if (l.all(::sOuvre)) "album" else "titre") + if (n > 1) "s" else ""
    }

    /** « 28 décembre 2026 ». */
    fun jour(date: String?): String? = date?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }?.let { d ->
        (if (d.dayOfMonth == 1) "1er" else "${d.dayOfMonth}") + " " + d.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.FRENCH))
    }

    /** Ce titre est celui qui joue : Music Assistant ne donne pas son numéro, seulement ses mots. */
    fun joue(e: ElementMusique, l: LectureVue?): Boolean =
        l?.titre != null && e.type == TypeMusique.Titre && e.nom.equals(l.titre, true) && (e.artiste == null || l.artiste == null || e.artiste.equals(l.artiste, true))

    fun genre(t: TypeMusique): String = when (t) { TypeMusique.Titre -> "Titre"; TypeMusique.Album -> "Album"; TypeMusique.Artiste -> "Artiste"; TypeMusique.Playlist -> "Playlist"; TypeMusique.Radio -> "Radio"; TypeMusique.Podcast -> "Podcast"; TypeMusique.Episode -> "Épisode" }

    /** Au pluriel, pour choisir. */
    fun genres(t: TypeMusique): String = genre(t) + "s"

    const val PAS = 5
}

/**
 * Ce que la page Musique garde le temps qu'elle est ouverte, à l'autoradio comme au téléphone. Les demandes passent par
 * [ClientMusique], jamais d'ici au réseau.
 */
class EtatMusique(vue: VueMusique? = null, rayon: Rayon = Rayon.Playlists) {
    var vue by mutableStateOf(vue ?: VueMusique.Lecture)
        private set
    /** Rien n'a encore été choisi : si rien ne joue, la bibliothèque s'ouvre d'elle-même. */
    private var libre = vue == null
    var rayon by mutableStateOf(rayon)
        private set
    /** L'enceinte commandée ; null : celle par défaut (l'autoradio n'a que la sienne). */
    var enceinte by mutableStateOf<String?>(null)
        private set
    /** Les pages ouvertes l'une depuis l'autre : une liste ([ContenuOuvert]) ou un artiste ([EtatArtiste]). Le retour rend la précédente. */
    private val pile = mutableStateListOf<Any>()
    val dessus: Any? get() = pile.lastOrNull()
    val menu = EtatMenu()
    /** Les podcasts qu'on vient de suivre ou de quitter, en attendant qu'Igor le redise. */
    internal val suivis = mutableStateMapOf<String, Boolean>()
    /** Les titres aimés d'ici : Music Assistant met un moment à le redire. */
    private val aimes = mutableStateMapOf<String, Boolean>()
    /** Ce qui distingue la page du dessus : une liste qui se remplit reste la même page. */
    val dessusDe: Any? get() = dessus.let { (it as? ContenuOuvert)?.element ?: it }
    /** La liste ouverte devant ; null la ferme. */
    var ouvert: ContenuOuvert?
        get() = dessus as? ContenuOuvert
        set(v) { if (dessus is ContenuOuvert) pile.removeAt(pile.lastIndex); if (v != null) pile.add(v) }
    val artiste: EtatArtiste? get() = dessus as? EtatArtiste
    fun fermeDessus() { if (pile.isNotEmpty()) pile.removeAt(pile.lastIndex) }
    var recherche by mutableStateOf(false)
        private set
    var texte by mutableStateOf("")
        private set
    var clavierOuvert by mutableStateOf(false)
    val clavier = EtatClavier()
    /** La page Enceintes de l'autoradio, par-dessus Lecture (croquis 239). */
    var enceintes by mutableStateOf(false)
    val partout = EtatEnceintes()
    var relance by mutableIntStateOf(0)
        private set
    /** Les rayons déjà lus : y revenir les montre tout de suite. */
    val rayons = mutableStateMapOf<Rayon, ListeMusique>()
    val liste: ListeMusique get() = rayons[rayon] ?: ListeMusique.EnCours
    /** Ce qu'une recherche a trouvé, groupé ; null : rien encore. */
    var groupes by mutableStateOf<ResultatsMusique?>(null)
    private var groupesDe: String? = null
    /** Un seul groupe, montré tout entier ; null : tous. */
    var groupe by mutableStateOf<GroupeMusique?>(null)
        private set
    var source by mutableStateOf(SourceRadio.Mes)
        private set
    /** Une source de stations est choisie : elles seules se cherchent. Partout ailleurs, la recherche est la même pour tous les onglets. */
    val enRadio: Boolean get() = source != SourceRadio.Mes
    /** La place dans les groupes, gardée derrière une page ouverte. */
    var defileGroupes by mutableStateOf(LazyListState())
        private set
    /** Le champ s'ouvre prêt à écrire, une fois. */
    var champAttendu = false

    /** « Tout afficher » ; les meilleurs titres d'un artiste sont sur sa page. */
    fun afficheTout(g: GroupeMusique) {
        val r = groupes
        if (g == GroupeMusique.Titres && r?.chezLui == true) { ouvre(r.premier!!); return }
        groupe = g; resultats = ListeMusique.EnCours
    }
    /** Une source de stations, avec ce qui est déjà écrit ; « Mes stations » : la recherche se ferme. */
    fun choisitSource(s: SourceRadio) {
        if (s == SourceRadio.Mes) { fermeRecherche(); return }
        if (!recherche) { ouvreRecherche(source = s); return }
        source = s; groupe = null; resultats = ListeMusique.EnCours
    }
    /** Les stations que la maison a gardées. */
    var favorites by mutableStateOf<List<ElementMusique>>(emptyList())
    /** Celles-ci, puis les radios de la bibliothèque de Music Assistant. */
    val mesStations: ListeMusique get() {
        val b = rayons[Rayon.Radios]; val l = (b as? ListeMusique.Elements)?.elements.orEmpty()
        val tout = favorites + l.filter { x -> favorites.none { it.uri == x.uri || it.nom.equals(x.nom, true) } }
        return if (tout.isNotEmpty()) ListeMusique.Elements(tout) else b ?: ListeMusique.EnCours
    }
    var resultats by mutableStateOf<ListeMusique>(ListeMusique.Elements(emptyList()))
    /** Les résultats à montrer : parmi les radios, ceux de la source choisie. */
    val trouves: ListeMusique get() {
        val r = resultats
        if (!enRadio || r !is ListeMusique.Elements) return r
        return ListeMusique.Elements(r.elements.filter { x -> ReglesMusique.source(x).let { it == null || it == source } })
    }
    var recents by mutableStateOf<List<ElementMusique>>(emptyList())
    var lecture by mutableStateOf<LectureVue?>(null)
        private set
    var recueA by mutableLongStateOf(0L)
        private set
    /** Pourquoi la musique n'est pas là ; null : elle y est. */
    var panne by mutableStateOf<String?>(null)
    /** Le code du dernier refus d'Igor ; 0 : aucun. */
    var refus by mutableIntStateOf(0)
        private set
    /** Ce que le dernier geste a donné, dit un instant. */
    var avis by mutableStateOf<String?>(null)
    var pochette by mutableStateOf<ImageBitmap?>(null)
        private set
    /** La couleur de la pochette, pour la lueur du fond. */
    var teinte by mutableStateOf<Color?>(null)
        private set
    val images = mutableStateMapOf<String, ImageBitmap>()
    private val ordre = ArrayDeque<String>()
    private val demandees = mutableMapOf<String, Demande>()
    /** Une image en route : ceux qui la veulent aussi attendent, et le suivant reprend si le premier s'en va avant la fin. */
    private class Demande { val tour = Mutex(); var attendent = 0; var finie = false }
    private val ensemble = Semaphore(4)
    private var pochetteDe: String? = null
    private var essais = 0
    /** Un geste a changé l'écran : une lecture partie avant lui ne le défait pas. */
    private var gestes = 0

    /** Ce qui était ouvert quand le lecteur a pris la page. */
    private class Souvenir(val vue: VueMusique, val pile: List<Any>, val recherche: Boolean, val texte: String, val groupe: GroupeMusique?, val source: SourceRadio, val groupes: ResultatsMusique?, val groupesDe: String?, val resultats: ListeMusique, val defile: LazyListState)
    private var souvenir: Souvenir? = null

    /** Le lecteur se range : ce qui était ouvert avant lui revient, une playlist ou une recherche comprises. */
    fun range() {
        val s = souvenir ?: return montre(VueMusique.Bibliotheque)
        souvenir = null; montre(s.vue)
        pile.addAll(s.pile); recherche = s.recherche; texte = s.texte; groupe = s.groupe; source = s.source; groupes = s.groupes; groupesDe = s.groupesDe; resultats = s.resultats; defileGroupes = s.defile
    }

    fun montre(v: VueMusique) { if (v == VueMusique.Lecture && (vue != v || dessus != null || recherche)) souvenir = Souvenir(vue, pile.toList(), recherche, texte, groupe, source, groupes, groupesDe, resultats, defileGroupes); enceintes = false; vue = v; libre = false; pile.clear(); fermeRecherche() }
    fun choisit(r: Rayon) { rayon = r; source = SourceRadio.Mes; libre = false; relance++ }
    fun ouvre(e: ElementMusique) { libre = false; clavierOuvert = false; pile.add(if (e.type == TypeMusique.Artiste) EtatArtiste(e) else ContenuOuvert(e)) }
    /** [clavier] : celui de l'autoradio, qu'Igor dessine dans la page ; au téléphone, le champ demande le sien. */
    fun ouvreRecherche(depart: String = "", source: SourceRadio = SourceRadio.Mes, clavier: Boolean = true) {
        fermeRecherche(); enceintes = false; libre = false; pile.clear(); this.source = source; recherche = true; texte = depart; clavierOuvert = clavier; champAttendu = true; if (ReglesChercher.aChercher(texte) != null) attendResultat()
    }
    /** Le texte d'un champ ordinaire (le téléphone, dont le clavier est posé par la fenêtre). */
    fun ecrit(t: String) { if (t.take(80) == texte) return; libre = false; texte = t.take(80); recherche = true; saisie() }
    /** Un autre texte : tous les groupes, depuis le haut. */
    private fun saisie() { groupe = null; if (ReglesChercher.aChercher(texte) == null) sansResultat() else attendResultat() }
    /** La demande va partir : rien n'est encore « sans résultat » ; des groupes déjà là restent jusqu'aux suivants. */
    private fun attendResultat() {
        if (groupes?.let { it.premier != null || !it.vide } == true) return
        groupes = null; groupesDe = null
        if ((resultats as? ListeMusique.Elements)?.elements.isNullOrEmpty()) resultats = ListeMusique.EnCours
    }
    /** « Rechercher » au clavier : une recherche en échec repart. */
    fun valide() { if (resultats is ListeMusique.Refus) { resultats = ListeMusique.EnCours; relance++ } }
    private fun sansResultat() { groupes = null; groupesDe = null; resultats = ListeMusique.Elements(emptyList()) }
    fun fermeRecherche() { recherche = false; groupe = null; sansResultat(); defileGroupes = LazyListState(); champAttendu = false; source = SourceRadio.Mes; clavierOuvert = false; texte = "" }
    /** Une autre enceinte : ce que jouait la précédente ne reste pas affiché. */
    fun choisitEnceinte(id: String?) { if (id == enceinte) return; oublieEnceinte(); enceinte = id }
    private fun oublieEnceinte() { enceinte = null; gestes++; lecture = null; pose(null, null); pochetteDe = null; panne = null; refus = 0 }

    fun touche(t: Touche) {
        val avant = texte; texte = clavier.tape(texte, t); if (texte != avant) saisie()
        if (t == Touche.Valider) { clavierOuvert = false; relance++ }
    }

    /** Un pas en arrière : le clavier, la page ouverte, le groupe seul, la recherche ; faux : la page elle-même se ferme. */
    fun retour(): Boolean = when {
        menu.retour() -> true
        clavierOuvert && texte.isNotEmpty() -> { clavierOuvert = false; true }
        dessus != null -> { fermeDessus(); true }
        groupe != null -> { groupe = null; true }
        recherche -> { fermeRecherche(); true }
        enceintes -> { enceintes = false; true }
        else -> false
    }

    fun pose(l: LectureVue, a: Long) { lecture = l; recueA = a }
    fun pose(p: ImageBitmap?, c: Color?) { pochette = p; teinte = c }

    /** Ce qui joue, relu toutes les quelques secondes tant que la page est ouverte. */
    suspend fun litLecture(c: ClientMusique, maintenant: () -> Long) {
        val avant = gestes
        when (val r = c.lecture()) {
            is ReponseMusique.Refus -> if (avant == gestes) {
                // L'enceinte montrée a disparu (éteinte, débranchée) : retour à celle par défaut, relue au tour suivant.
                if (r.code == 404 && (enceinte != null || lecture != null)) { oublieEnceinte(); avis = "Cette enceinte n'est plus là"; return }
                panne = r.phrase; refus = r.code
                // Un refus passager (trop de demandes, Music Assistant occupé) ne vide pas l'écran.
                if (r.code in SANS_MUSIQUE) lecture = null
            }
            is ReponseMusique.Ok -> if (avant == gestes) {
                panne = null; refus = 0
                pose(r.valeur, maintenant())
                if (libre) { libre = false; if (r.valeur.titre == null) vue = VueMusique.Bibliotheque }
                litPochette(c, r.valeur)
            }
        }
    }

    /** La pochette de ce qui joue : redemandée à la lecture suivante si elle a manqué, trois fois au plus. */
    private suspend fun litPochette(c: ClientMusique, l: LectureVue) {
        if (l.pochette != pochetteDe) { pochetteDe = l.pochette; essais = 0 } else if (essais == 0 || essais >= ESSAIS) return
        if (l.pochette == null) { pose(null, null); return }
        essais++
        val p = c.pochette(l)?.let { imageMusique(it, 640) }
        if (l.pochette != pochetteDe) return
        if (p != null) essais = 0
        val t = p?.let { withContext(Dispatchers.Default) { couleurDe(it) } }
        if (l.pochette == pochetteDe) pose(p, t)
    }

    /** Un geste : l'écran d'abord, Igor ensuite ; un refus est dit. */
    private suspend fun geste(attendu: LectureVue?, f: suspend () -> ReponseMusique<Unit>) {
        gestes++
        if (attendu != null) lecture = attendu
        (f() as? ReponseMusique.Refus)?.let { avis = it.phrase }
        gestes++
    }

    suspend fun commande(c: ClientMusique, k: CommandeLecteur) = geste(lecture?.let { ReglesMusique.attendu(it, k) }) { c.commande(k.mot) }
    suspend fun volume(c: ClientMusique, v: Int) = geste(lecture?.copy(volume = v)) { c.commande("volume", v.toDouble()) }
    /** Le son coupé depuis une autre pièce revient : sans curseur, la page de la voiture n'aurait aucun recours. */
    suspend fun retablitSon(c: ClientMusique) {
        // « Muet » est une bascule : l'état est relu, une autre pièce a pu rétablir le son entre-temps.
        val l = (c.lecture() as? ReponseMusique.Ok)?.valeur ?: lecture ?: return
        if (l.muet) geste(l.copy(muet = false)) { c.commande("muet") }
        if (l.volume == 0) volume(c, 100)
    }
    suspend fun va(c: ClientMusique, seconde: Int, maintenant: () -> Long) {
        lecture?.let { pose(it.copy(positionS = seconde), maintenant()) }
        geste(null) { c.commande("position", seconde.toDouble()) }
    }

    suspend fun joue(c: ClientMusique, e: ElementMusique, mode: ModeJouer = ReglesMusique.mode(e)) = when (val r = c.joue(e, mode)) {
        is ReponseMusique.Refus -> avis = r.phrase
        is ReponseMusique.Ok -> avis = if (r.valeur) "Liste en préparation : la musique suivra" else if (mode == ModeJouer.Ensuite) "Écouté après : ${e.nom}" else null
    }

    /** Ce qui joue, s'il peut inspirer un mix. */
    val aMixer: ElementMusique? get() = lecture?.courant?.takeIf(ReglesMusique::mixable)

    suspend fun mix(c: ClientMusique, e: ElementMusique) = when (val r = c.mix(e)) {
        is ReponseMusique.Refus -> avis = r.phrase
        is ReponseMusique.Ok -> avis = if (r.valeur) "Liste en préparation : la musique suivra" else "Mix : ${e.nom}"
    }

    /** Une playlist entière, dans l'ordre ou non : l'ordre se pose avant de la lancer, son premier titre en dépend. */
    suspend fun ecoute(c: ClientMusique, e: ElementMusique, auHasard: Boolean) {
        val la = lecture?.aleatoire ?: (c.lecture() as? ReponseMusique.Ok)?.valeur?.aleatoire
        if (la != null && la != auHasard) commande(c, CommandeLecteur.Aleatoire)
        joue(c, e, ModeJouer.Remplacer)
    }

    /** Une station dans les favorites, ou hors d'elles : à l'écran d'abord, défait si Igor refuse. */
    suspend fun station(c: ClientMusique, x: ElementMusique) {
        val la = garde(x)
        gestesStations++; stationsEnCours++
        favorites = sans(la ?: x).let { if (la != null) it else listOf(x) + it }
        // Un geste à la fois : deux appuis rapides arrivent à Igor dans leur ordre.
        avis = when (val r = stationsUneAUne.withLock { if (la != null) c.retireStation(la) else c.ajouteStation(x) }) {
            // Seule cette station revient comme avant : une autre, ajoutée entre-temps, reste.
            is ReponseMusique.Refus -> { favorites = sans(la ?: x).let { if (la != null) listOf(la) + it else it }; r.phrase }
            is ReponseMusique.Ok -> if (la != null) "Retirée de mes stations" else "Ajoutée à mes stations"
        }
        gestesStations++; stationsEnCours--
        if (listePerdue && stationsEnCours == 0) litStations(c)
    }
    private fun sans(x: ElementMusique) = favorites.filter { it.uri != x.uri }
    /** Une liste demandée avant un ajout ou un retrait ne le défait pas. */
    private var gestesStations = 0
    private var stationsEnCours = 0
    private var listePerdue = false
    private val stationsUneAUne = Mutex()
    /** Ce qui joue est aimé, ou une station gardée : le cœur est plein. */
    val gardee: Boolean get() = lecture?.courant?.let { if (it.type == TypeMusique.Radio) estFavorite(it) else it.favori || it.uri in aimes } == true
    val motCoeur: String get() = if (!gardee) "Ajouter aux favoris" else if (lecture?.courant?.type == TypeMusique.Radio) "Retirer de mes stations" else "Dans les favoris"
    fun estFavorite(x: ElementMusique): Boolean = garde(x) != null
    /** La station gardée ; Music Assistant peut redonner la même sous l'adresse de sa bibliothèque. */
    private fun garde(x: ElementMusique): ElementMusique? =
        favorites.firstOrNull { it.uri == x.uri } ?: if (x.uri.startsWith("library://")) favorites.firstOrNull { it.nom.equals(x.nom, true) } else null

    suspend fun litStations(c: ClientMusique): Boolean {
        while (true) {
            val avant = gestesStations; listePerdue = false
            val r = c.stations() as? ReponseMusique.Ok ?: return false
            if (avant == gestesStations) { favorites = r.valeur; return true }
            // Dépassée par un geste : redemandée, tout de suite ou à la fin du geste en cours.
            if (stationsEnCours > 0) { listePerdue = true; return true }
        }
    }

    /** Ce qui joue : une radio va dans les stations, le reste dans les favoris de Music Assistant. */
    suspend fun favori(c: ClientMusique) {
        lecture?.courant?.takeIf { it.type == TypeMusique.Radio }?.let { return station(c, it) }
        // Music Assistant ne sait pas retirer un titre aimé d'ici : le redemander ne ferait rien.
        if (gardee) { avis = "Déjà dans les favoris"; return }
        val x = lecture?.courant
        avis = when (val r = c.favori()) { is ReponseMusique.Refus -> r.phrase; is ReponseMusique.Ok -> { x?.let { aimes[it.uri] = true }; "Ajouté aux favoris" } }
    }

    /** Un rayon qu'un geste vient de changer. */
    internal suspend fun relitRayon(c: ClientMusique, r: Rayon) { (c.bibliotheque(r.type, r.favoris) as? ReponseMusique.Ok)?.let { rayons[r] = ListeMusique.Elements(it.valeur) } }
    /** Un titre retiré de la playlist ouverte. */
    internal fun sansTitre(playlist: ElementMusique, x: ElementMusique) {
        val o = ouvert?.takeIf { it.element.uri == playlist.uri } ?: return; val l = (o.liste as? ListeMusique.Elements)?.elements ?: return
        ouvert = o.copy(liste = ListeMusique.Elements(l.filter { it.uri != x.uri }), recus = (o.recus - 1).coerceAtLeast(0), total = (o.total - 1).coerceAtLeast(0))
    }

    /** Le rayon choisi ; celui déjà lu reste montré pendant qu'il se relit. */
    suspend fun litRayon(c: ClientMusique): Boolean {
        val r = if (vue == VueMusique.Radios || rayon == Rayon.Radios) Rayon.Radios else rayon
        if (r == Rayon.Radios) litStations(c)
        val vu = when (val x = c.bibliotheque(r.type, r.favoris)) {
            is ReponseMusique.Refus -> if (rayons[r] is ListeMusique.Elements) return false else ListeMusique.Refus(x.phrase)
            is ReponseMusique.Ok -> ListeMusique.Elements(x.valeur)
        }
        rayons[r] = vu
        return vu !is ListeMusique.Refus
    }

    /** La recherche, dès deux lettres ; une réponse dépassée n'est pas montrée. */
    suspend fun litRecherche(c: ClientMusique) {
        val q = ReglesChercher.aChercher(texte)
        if (q == null) { sansResultat(); return }
        fun types() = if (enRadio) listOf(TypeMusique.Radio) else groupe?.types
        val t = types(); val memeDemande = { q == ReglesChercher.aChercher(texte) && t == types() && recherche }
        if (t == null) {
            if (groupesDe == q) return
            if (groupes == null) resultats = ListeMusique.EnCours
            val x = c.cherche(q)
            if (!memeDemande()) return
            when (x) {
                is ReponseMusique.Refus -> { sansResultat(); resultats = ListeMusique.Refus(x.phrase) }
                is ReponseMusique.Ok -> { groupes = x.valeur; groupesDe = q; resultats = ListeMusique.Elements(emptyList()); defileGroupes = LazyListState() }
            }
            return
        }
        if ((resultats as? ListeMusique.Elements)?.elements.isNullOrEmpty()) resultats = ListeMusique.EnCours
        val l = t.map { c.cherche(q, it).let { r -> it to r } }
        if (!memeDemande()) return
        val trouves = l.flatMap { (g, r) -> (r as? ReponseMusique.Ok)?.valeur?.de(g).orEmpty() }
        resultats = if (trouves.isEmpty()) l.firstNotNullOfOrNull { (it.second as? ReponseMusique.Refus)?.let { r -> ListeMusique.Refus(r.phrase) } } ?: ListeMusique.Elements(emptyList()) else ListeMusique.Elements(trouves)
    }

    /** Les derniers titres écoutés ; ceux déjà lus restent montrés si la relecture échoue. */
    suspend fun litRecents(c: ClientMusique): Boolean = (c.recents(TypeMusique.Titre) as? ReponseMusique.Ok)?.let { recents = it.valeur.take(12) } != null

    suspend fun litContenu(c: ClientMusique) {
        val o = ouvert ?: return
        if (o.liste is ListeMusique.Elements) return
        val vu = when (val x = contenu(c, o.element, 0)) { is ReponseMusique.Refus -> o.copy(liste = ListeMusique.Refus(x.phrase)); is ReponseMusique.Ok -> x.valeur.let { o.copy(liste = ListeMusique.Elements(neufs(o.element, emptyList(), it.elements)), recus = it.recus, total = it.total) } }
        if (ouvert?.element == o.element) ouvert = vu
    }

    /** Les suivants de la liste ouverte ; un refus laisse ceux déjà là. */
    suspend fun litSuite(c: ClientMusique) {
        val o = ouvert?.takeIf { it.suite && !it.suiteEnCours } ?: return
        ouvert = o.copy(suiteEnCours = true)
        var fin = o
        try {
            when (val x = contenu(c, o.element, o.recus)) {
                is ReponseMusique.Refus -> if (ouvert?.element == o.element) avis = x.phrase
                // Aucun nouvel élément : il n'y a plus de suite.
                is ReponseMusique.Ok -> x.valeur.let { v ->
                    val la = (o.liste as ListeMusique.Elements).elements; val neufs = neufs(o.element, la, v.elements)
                    fin = o.copy(liste = ListeMusique.Elements(la + neufs), recus = o.recus + v.recus, total = if (neufs.isEmpty()) o.recus else v.total)
                }
            }
        } finally { if (ouvert?.element == o.element) ouvert = fin }
    }

    /** Des épisodes, jamais deux fois le même ; une playlist, elle, peut porter deux fois un titre. */
    private fun neufs(de: ElementMusique, la: List<ElementMusique>, l: List<ElementMusique>): List<ElementMusique> {
        if (de.type != TypeMusique.Podcast) return l
        val vus = la.mapTo(HashSet()) { it.uri }; return l.filter { vus.add(it.uri) }
    }

    /** Music Assistant peut mettre longtemps à lire une longue liste : elle est redemandée, sans que ce soit une panne. */
    private suspend fun contenu(c: ClientMusique, e: ElementMusique, depuis: Int): ReponseMusique<ContenuMusique> = withTimeoutOrNull(PREPARATION_MS) {
        while (true) { val r = c.contenu(e, depuis); if ((r as? ReponseMusique.Ok)?.valeur?.encours != true) return@withTimeoutOrNull r; delay(REDEMANDE_MS) }
        @Suppress("UNREACHABLE_CODE") null
    } ?: ReponseMusique.Refus(EN_PREPARATION)

    /** Les images à l'écran : elles restent en mémoire, si nombreuses soient-elles. */
    private val montrees = mutableMapOf<String, Int>()
    /** L'image d'un élément, le temps qu'il est à l'écran ; manquée, elle est redemandée plus tard. */
    suspend fun suisImage(c: ClientMusique, id: String) {
        montrees[id] = (montrees[id] ?: 0) + 1
        try { for (attente in RELANCES) { delay(attente); litImage(c, id); if (id in images) break }; awaitCancellation() } finally { val n = montrees.getValue(id) - 1; if (n > 0) montrees[id] = n else montrees.remove(id) }
    }

    /** Une seule fois chacune, quatre à la fois ; celle qui manque est redemandée une fois. */
    suspend fun litImage(c: ClientMusique, id: String) {
        if (id in images) return
        val d = demandees.getOrPut(id) { Demande() }
        d.attendent++
        try { d.tour.withLock { if (!d.finie) { charge(c, id); d.finie = true } } } finally { if (--d.attendent == 0) demandees.remove(id) }
    }

    private suspend fun charge(c: ClientMusique, id: String) {
        for (attente in ATTENTES) {
            delay(attente)
            val o = ensemble.withPermit { c.image(id) } ?: continue
            val i = imageMusique(o, 300)
            if (i == null) { c.oublieImage(id); continue }
            // Celles à l'écran ne s'en vont pas : elles n'y reviendraient plus.
            while (ordre.size >= IMAGES_MAX) { val x = ordre.firstOrNull { it !in montrees } ?: break; ordre.remove(x); images.remove(x) }
            images[id] = i; ordre.addLast(id)
            return
        }
    }

    companion object {
        internal const val EN_PREPARATION = "Liste encore en préparation dans Music Assistant : à rouvrir plus tard."
        private const val IMAGES_MAX = 90
        private const val ESSAIS = 3
        /** Avant chaque essai d'une image. */
        private val ATTENTES = listOf(0L, 3_000L)
        /** Une image toujours manquante, encore à l'écran : avant chaque reprise. */
        private val RELANCES = listOf(0L, 20_000L, 60_000L, 180_000L)
        private const val PREPARATION_MS = 90_000L
        private const val REDEMANDE_MS = 2_000L
        /** Non autorisée, inconnue, absente de Music Assistant, à régler : là, il n'y a plus rien à montrer. */
        private val SANS_MUSIQUE = setOf(403, 404, 409, 503)

        /** La couleur dominante d'une pochette : ses points les plus vifs comptent le plus, jamais trop claire pour un fond. */
        fun couleurDe(i: ImageBitmap): Color {
            val p = Bitmap.createScaledBitmap(i.asAndroidBitmap(), 12, 12, true)
            val v = FloatArray(3); var r = 0f; var g = 0f; var b = 0f; var t = 0f
            for (y in 0 until 12) for (x in 0 until 12) {
                val c = p.getPixel(x, y)
                android.graphics.Color.colorToHSV(c, v)
                val w = .05f + v[1] * v[2]
                r += w * (c shr 16 and 255); g += w * (c shr 8 and 255); b += w * (c and 255); t += w
            }
            android.graphics.Color.RGBToHSV((r / t).toInt(), (g / t).toInt(), (b / t).toInt(), v)
            v[2] = v[2].coerceIn(.35f, .6f)
            return Color(android.graphics.Color.HSVToColor(v))
        }
    }
}
