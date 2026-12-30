package work.igor.voiture.ecrans.musique

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.LectureVue
import work.igor.voiture.musique.ModeJouer
import work.igor.voiture.musique.ReponseMusique
import work.igor.voiture.musique.ResultatsMusique
import work.igor.voiture.musique.TypeMusique

/** Les trois vues de la page Musique (croquis 238). */
enum class VueMusique(val nom: String) { Lecture("Lecture"), Bibliotheque("Bibliothèque"), Suite("À suivre") }

/** Les rayons de la bibliothèque. */
enum class Rayon(val nom: String, val type: TypeMusique, val favoris: Boolean = false) {
    Playlists("Playlists", TypeMusique.Playlist), Favoris("Favoris", TypeMusique.Titre, true), Albums("Albums", TypeMusique.Album),
    Artistes("Artistes", TypeMusique.Artiste), Titres("Titres", TypeMusique.Titre), Radios("Radios", TypeMusique.Radio),
}

/** Les boutons du lecteur ; [mot] est la commande d'Igor. */
enum class CommandeLecteur(val mot: String) { Basculer("basculer"), Suivant("suivant"), Precedent("precedent"), Aleatoire("aleatoire"), Repetition("repetition"), Plus("plus"), Moins("moins"), Muet("muet") }

/** Ce que montre une liste : un rayon, une recherche, ou le contenu d'une playlist. */
sealed interface ListeMusique {
    data object EnCours : ListeMusique
    data class Refus(val phrase: String) : ListeMusique
    data class Elements(val elements: List<ElementMusique>) : ListeMusique
}

/** Une playlist, un album ou un artiste ouvert. */
data class ContenuOuvert(val element: ElementMusique, val liste: ListeMusique = ListeMusique.EnCours)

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
        val genres = listOf(r.titres, r.artistes, r.albums, r.playlists, r.radios)
        return (0 until (genres.maxOfOrNull { it.size } ?: 0)).flatMap { i -> genres.mapNotNull { it.getOrNull(i) } }
    }

    /** Un titre et une radio se jouent ; le reste s'ouvre. */
    fun sOuvre(e: ElementMusique): Boolean = e.type == TypeMusique.Playlist || e.type == TypeMusique.Album || e.type == TypeMusique.Artiste

    /** Ce titre est celui qui joue : Music Assistant ne donne pas son numéro, seulement ses mots. */
    fun joue(e: ElementMusique, l: LectureVue?): Boolean =
        l?.titre != null && e.type == TypeMusique.Titre && e.nom.equals(l.titre, true) && (e.artiste == null || l.artiste == null || e.artiste.equals(l.artiste, true))

    fun genre(t: TypeMusique): String = when (t) { TypeMusique.Titre -> "Titre"; TypeMusique.Album -> "Album"; TypeMusique.Artiste -> "Artiste"; TypeMusique.Playlist -> "Playlist"; TypeMusique.Radio -> "Radio" }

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
    var ouvert by mutableStateOf<ContenuOuvert?>(null)
    var recherche by mutableStateOf(false)
        private set
    var texte by mutableStateOf("")
        private set
    var clavierOuvert by mutableStateOf(false)
    val clavier = EtatClavier()
    var relance by mutableIntStateOf(0)
        private set
    /** Les rayons déjà lus : y revenir les montre tout de suite. */
    val rayons = mutableStateMapOf<Rayon, ListeMusique>()
    val liste: ListeMusique get() = rayons[rayon] ?: ListeMusique.EnCours
    var resultats by mutableStateOf<ListeMusique>(ListeMusique.Elements(emptyList()))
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

    fun montre(v: VueMusique) { vue = v; libre = false; ouvert = null; fermeRecherche() }
    fun choisit(r: Rayon) { rayon = r; libre = false; relance++ }
    fun ouvre(e: ElementMusique) { libre = false; clavierOuvert = false; ouvert = ContenuOuvert(e) }
    fun ouvreRecherche(depart: String = "") { libre = false; ouvert = null; recherche = true; texte = depart; clavierOuvert = true }
    /** Le texte d'un champ ordinaire (le téléphone, dont le clavier est posé par la fenêtre). */
    fun ecrit(t: String) { libre = false; texte = t.take(80); recherche = texte.isNotEmpty(); if (!recherche) resultats = ListeMusique.Elements(emptyList()) }
    fun fermeRecherche() { recherche = false; clavierOuvert = false; texte = ""; resultats = ListeMusique.Elements(emptyList()) }
    /** Une autre enceinte : ce que jouait la précédente ne reste pas affiché. */
    fun choisitEnceinte(id: String?) { if (id == enceinte) return; oublieEnceinte(); enceinte = id }
    private fun oublieEnceinte() { enceinte = null; gestes++; lecture = null; pose(null, null); pochetteDe = null; panne = null; refus = 0 }

    fun touche(t: Touche) {
        texte = clavier.tape(texte, t)
        if (t == Touche.Valider) { clavierOuvert = false; relance++ }
    }

    /** Un pas en arrière : le clavier, la playlist ouverte, la recherche ; faux : la page elle-même se ferme. */
    fun retour(): Boolean = when {
        clavierOuvert && texte.isNotEmpty() -> { clavierOuvert = false; true }
        ouvert != null -> { ouvert = null; true }
        recherche -> { fermeRecherche(); true }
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
        val p = c.pochette(l)?.let { image(it, 640) }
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
    suspend fun va(c: ClientMusique, seconde: Int, maintenant: () -> Long) {
        lecture?.let { pose(it.copy(positionS = seconde), maintenant()) }
        geste(null) { c.commande("position", seconde.toDouble()) }
    }

    suspend fun joue(c: ClientMusique, e: ElementMusique, mode: ModeJouer = ReglesMusique.mode(e)) = when (val r = c.joue(e, mode)) {
        is ReponseMusique.Refus -> avis = r.phrase
        is ReponseMusique.Ok -> avis = if (mode == ModeJouer.Ensuite) "« ${e.nom} » ensuite" else null
    }

    /** Une playlist entière, dans l'ordre ou non : l'ordre se pose avant de la lancer, son premier titre en dépend. */
    suspend fun ecoute(c: ClientMusique, e: ElementMusique, auHasard: Boolean) {
        val la = lecture?.aleatoire ?: (c.lecture() as? ReponseMusique.Ok)?.valeur?.aleatoire
        if (la != null && la != auHasard) commande(c, CommandeLecteur.Aleatoire)
        joue(c, e, ModeJouer.Remplacer)
    }

    suspend fun favori(c: ClientMusique) {
        avis = when (val r = c.favori()) { is ReponseMusique.Refus -> r.phrase; is ReponseMusique.Ok -> "Ajouté aux favoris" }
    }

    /** Le rayon choisi ; celui déjà lu reste montré pendant qu'il se relit. */
    suspend fun litRayon(c: ClientMusique) {
        val r = rayon
        val vu = when (val x = c.bibliotheque(r.type, r.favoris)) {
            is ReponseMusique.Refus -> if (rayons[r] is ListeMusique.Elements) return else ListeMusique.Refus(x.phrase)
            is ReponseMusique.Ok -> ListeMusique.Elements(x.valeur)
        }
        rayons[r] = vu
    }

    /** La recherche, dès deux lettres ; une réponse dépassée n'est pas montrée. */
    suspend fun litRecherche(c: ClientMusique) {
        val q = ReglesChercher.aChercher(texte)
        if (q == null) { resultats = ListeMusique.Elements(emptyList()); return }
        if ((resultats as? ListeMusique.Elements)?.elements.isNullOrEmpty()) resultats = ListeMusique.EnCours
        val vu = when (val x = c.cherche(q)) { is ReponseMusique.Refus -> ListeMusique.Refus(x.phrase); is ReponseMusique.Ok -> ListeMusique.Elements(ReglesMusique.melange(x.valeur)) }
        if (q == ReglesChercher.aChercher(texte)) resultats = vu
    }

    /** Les derniers titres écoutés ; ceux déjà lus restent montrés si la relecture échoue. */
    suspend fun litRecents(c: ClientMusique) { (c.recents(TypeMusique.Titre) as? ReponseMusique.Ok)?.let { recents = it.valeur.take(12) } }

    suspend fun litContenu(c: ClientMusique) {
        val o = ouvert ?: return
        if (o.liste is ListeMusique.Elements) return
        val vu = when (val x = c.contenu(o.element)) { is ReponseMusique.Refus -> ListeMusique.Refus(x.phrase); is ReponseMusique.Ok -> ListeMusique.Elements(x.valeur.elements) }
        if (ouvert?.element == o.element) ouvert = o.copy(liste = vu)
    }

    /** L'image d'un élément, une seule fois chacune, quatre à la fois ; trois essais, car un réseau de voiture en perd. */
    suspend fun litImage(c: ClientMusique, id: String) {
        if (id in images) return
        val d = demandees.getOrPut(id) { Demande() }
        d.attendent++
        try { d.tour.withLock { if (!d.finie) { charge(c, id); d.finie = true } } } finally { if (--d.attendent == 0) demandees.remove(id) }
    }

    private suspend fun charge(c: ClientMusique, id: String) {
        for (n in 0 until ESSAIS) {
            if (n > 0) delay(if (n == 1) 800L else 2_500L)
            val i = ensemble.withPermit { c.image(id)?.let { image(it, 300) } } ?: continue
            while (ordre.size >= IMAGES_MAX) images.remove(ordre.removeFirst())
            images[id] = i; ordre.addLast(id)
            return
        }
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
            val lue = BitmapFactory.decodeByteArray(o, 0, o.size, BitmapFactory.Options().apply { inSampleSize = n }) ?: return@runCatching null
            val k = cote.toFloat() / minOf(lue.width, lue.height)
            (if (k < 1f) Bitmap.createScaledBitmap(lue, (lue.width * k).toInt().coerceAtLeast(1), (lue.height * k).toInt().coerceAtLeast(1), true) else lue).asImageBitmap()
        }.getOrNull()
    }

    companion object {
        private const val IMAGES_MAX = 90
        private const val ESSAIS = 3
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
