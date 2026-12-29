package work.igor.voiture.ecrans.musique

import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import work.igor.theme.clavier.EtatClavier
import work.igor.voiture.ecrans.route.ReglesChercher
import work.igor.theme.clavier.Touche
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.LectureVue
import work.igor.voiture.musique.ModeJouer
import work.igor.voiture.musique.ReponseMusique
import work.igor.voiture.musique.ResultatsMusique
import work.igor.voiture.musique.TypeMusique

/** Les rayons de la bibliothèque ; [type] null : la file. */
enum class Rayon(val nom: String, val type: TypeMusique?, val favoris: Boolean = false) {
    Playlists("Playlists", TypeMusique.Playlist), Favoris("Favoris", TypeMusique.Titre, true), Albums("Albums", TypeMusique.Album),
    Artistes("Artistes", TypeMusique.Artiste), Titres("Titres", TypeMusique.Titre), Radios("Radios", TypeMusique.Radio), Suite("À suivre", null),
}

/** Les boutons du lecteur ; [mot] est la commande d'Igor. */
enum class CommandeLecteur(val mot: String) { Basculer("basculer"), Suivant("suivant"), Precedent("precedent"), Aleatoire("aleatoire"), Repetition("repetition"), Plus("plus"), Moins("moins"), Muet("muet") }

/** Ce que montre la liste de droite. */
sealed interface ListeMusique {
    data object EnCours : ListeMusique
    data class Refus(val phrase: String) : ListeMusique
    /** Un titre de groupe (vide : aucun), puis ses éléments. */
    data class Groupes(val groupes: List<Pair<String, List<ElementMusique>>>) : ListeMusique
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

    fun groupes(r: ResultatsMusique): List<Pair<String, List<ElementMusique>>> =
        listOf("Titres" to r.titres, "Albums" to r.albums, "Artistes" to r.artistes, "Playlists" to r.playlists, "Radios" to r.radios).filter { it.second.isNotEmpty() }

    const val PAS = 5
}

/** Ce que la page Musique garde le temps qu'elle est ouverte. Les demandes passent par [ClientMusique], jamais d'ici au réseau. */
class EtatMusique(rayon: Rayon = Rayon.Playlists) {
    var rayon by mutableStateOf(rayon)
        private set
    var texte by mutableStateOf("")
    var clavierOuvert by mutableStateOf(false)
    val clavier = EtatClavier()
    var relance by mutableIntStateOf(0)
        private set
    var liste by mutableStateOf<ListeMusique>(ListeMusique.EnCours)
    var lecture by mutableStateOf<LectureVue?>(null)
        private set
    var recueA by mutableLongStateOf(0L)
        private set
    /** Pourquoi la musique n'est pas là, ou pourquoi le dernier geste n'est pas parti. */
    var refus by mutableStateOf<String?>(null)
    var pochette by mutableStateOf<ImageBitmap?>(null)
        private set
    val images = mutableStateMapOf<String, ImageBitmap>()
    private val demandees = mutableSetOf<String>()
    private val ensemble = Semaphore(4)
    private var pochetteDe: String? = null
    /** Un geste a changé l'écran : une lecture partie avant lui ne le défait pas. */
    private var gestes = 0

    fun choisit(r: Rayon) { rayon = r; texte = ""; clavierOuvert = false; liste = ListeMusique.EnCours; relance++ }

    fun touche(t: Touche) {
        texte = clavier.tape(texte, t)
        if (t == Touche.Valider) { clavierOuvert = false; relance++ }
    }

    /** Le retour d'Android : le clavier, puis la recherche, puis la page (faux). */
    fun retour(): Boolean = when {
        clavierOuvert -> { clavierOuvert = false; true }
        texte.isNotEmpty() -> { choisit(rayon); true }
        else -> false
    }

    fun pose(l: LectureVue, a: Long) { lecture = l; recueA = a }

    /** Ce qui joue, relu toutes les quelques secondes tant que la page est ouverte. */
    suspend fun litLecture(c: ClientMusique, maintenant: () -> Long) {
        val avant = gestes
        when (val r = c.lecture()) {
            is ReponseMusique.Refus -> if (avant == gestes) { refus = r.phrase; if (r.code != 0) lecture = null }
            is ReponseMusique.Ok -> if (avant == gestes) {
                refus = null
                pose(r.valeur, maintenant())
                if (r.valeur.pochette != pochetteDe) {
                    pochetteDe = r.valeur.pochette
                    pochette = c.pochette(r.valeur)?.let { image(it, 480) }
                }
            }
        }
    }

    suspend fun commande(c: ClientMusique, k: CommandeLecteur) {
        gestes++
        lecture = lecture?.let { ReglesMusique.attendu(it, k) }
        (c.commande(k.mot) as? ReponseMusique.Refus)?.let { refus = it.phrase }
        gestes++
    }

    suspend fun va(c: ClientMusique, seconde: Int, maintenant: () -> Long) {
        gestes++
        lecture?.let { pose(it.copy(positionS = seconde), maintenant()) }
        (c.commande("position", seconde.toDouble()) as? ReponseMusique.Refus)?.let { refus = it.phrase }
        gestes++
    }

    suspend fun joue(c: ClientMusique, e: ElementMusique, mode: ModeJouer) {
        when (val r = c.joue(e, mode)) {
            is ReponseMusique.Refus -> refus = r.phrase
            is ReponseMusique.Ok -> refus = if (mode == ModeJouer.Ensuite) "« ${e.nom} » vient ensuite." else null
        }
    }

    suspend fun favori(c: ClientMusique) {
        refus = when (val r = c.favori()) { is ReponseMusique.Refus -> r.phrase; is ReponseMusique.Ok -> "Ajouté aux favoris." }
    }

    /** Le rayon choisi, ou la recherche dès deux lettres ; une réponse dépassée n'est pas montrée. */
    suspend fun litListe(c: ClientMusique) {
        val q = ReglesChercher.aChercher(texte); val r = rayon
        if (q == null && r.type == null) return
        if (liste !is ListeMusique.Groupes || q == null) liste = ListeMusique.EnCours
        val vu: ListeMusique = if (q != null) when (val x = c.cherche(q)) {
            is ReponseMusique.Refus -> ListeMusique.Refus(x.phrase)
            is ReponseMusique.Ok -> ListeMusique.Groupes(ReglesMusique.groupes(x.valeur))
        } else when (val x = c.bibliotheque(r.type!!, r.favoris)) {
            is ReponseMusique.Refus -> ListeMusique.Refus(x.phrase)
            is ReponseMusique.Ok -> ListeMusique.Groupes(if (x.valeur.isEmpty()) emptyList() else listOf("" to x.valeur))
        }
        if (q == ReglesChercher.aChercher(texte) && r == rayon) liste = vu
    }

    /** L'image d'un élément, une seule fois chacune, quatre à la fois ; au-delà de [IMAGES_MAX], on repart de zéro. */
    suspend fun litImage(c: ClientMusique, id: String) {
        if (id in images || !demandees.add(id)) return
        try {
            ensemble.withPermit { c.image(id)?.let { image(it, 120) } }?.let {
                if (images.size >= IMAGES_MAX) images.clear()
                images[id] = it
            }
        } finally { demandees.remove(id) }
    }

    /** Décodée hors du fil de l'écran, à la taille voulue : jamais une grande image en mémoire. */
    private suspend fun image(o: ByteArray, cote: Int): ImageBitmap? = withContext(Dispatchers.Default) {
        runCatching {
            val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(o, 0, o.size, b)
            val plus = minOf(b.outWidth, b.outHeight)
            if (plus <= 0) return@runCatching null
            var n = 1
            while (plus / (n * 2) >= cote) n *= 2
            BitmapFactory.decodeByteArray(o, 0, o.size, BitmapFactory.Options().apply { inSampleSize = n })?.asImageBitmap()
        }.getOrNull()
    }

    companion object { private const val IMAGES_MAX = 120 }
}
