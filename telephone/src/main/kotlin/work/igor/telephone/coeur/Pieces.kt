package work.igor.telephone.coeur

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.coeur.ImageJointe
import work.igor.commun.coeur.Images
import work.igor.commun.coeur.LireAVoixHaute
import work.igor.commun.explorer.guidage.Synthese
import work.igor.telephone.actions.AutoritesPartage
import java.io.File

/**
 * Le trombone et la photo : deux gestes qui rendent une image prête ([Photos.prepare]) ou un refus en mots.
 * Rend (joindre, photo). La galerie d'Android (GetMultipleContents) ; l'appareil photo écrit dans un fichier du cache.
 */
@Composable
fun rememberPieces(onImage: (ImageJointe) -> Unit, onRefus: (String) -> Unit): Pair<() -> Unit, () -> Unit> {
    val (joindre, photo, _) = rememberPieces(onImage, null, onRefus)
    return joindre to photo
}

/**
 * Le trombone et la photo, plus le sélecteur de fichiers de tout type. Rend (joindre image, photo, joindre fichier).
 */
@Composable
fun rememberPieces(onImage: (ImageJointe) -> Unit, onFichier: ((work.igor.commun.coeur.FichierJoint) -> Unit)?, onRefus: (String) -> Unit): Triple<() -> Unit, () -> Unit, () -> Unit> {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var photo by remember { mutableStateOf<File?>(null) }
    val galerie = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        scope.launch {
            uris.take(Images.MAX).forEach { u -> Photos.prepare(ctx, u)?.let(onImage) ?: onRefus("Cette image ne se lit pas.") }
        }
    }
    val appareil = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = photo
        photo = null
        if (!ok || f == null) { f?.delete(); return@rememberLauncherForActivityResult }
        scope.launch {
            val img = Photos.prepare(ctx, Uri.fromFile(f))
            withContext(Dispatchers.IO) { f.delete() }
            img?.let(onImage) ?: onRefus("La photo ne se lit pas.")
        }
    }
    val fichiers = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        scope.launch {
            uris.take(work.igor.commun.coeur.Fichiers.MAX).forEach { u ->
                val f = Photos.fichier(ctx, u)
                if (f != null) { onFichier?.invoke(f) } else onRefus("Ce type de fichier ne passe pas.")
            }
        }
    }
    val joindre = { runCatching { galerie.launch("image/*") }.onFailure { onRefus("Aucune galerie sur ce téléphone.") }; Unit }
    val prendrePhoto = {
        runCatching {
            val (f, uri) = Photos.nouvellePhoto(ctx)
            photo = f
            appareil.launch(uri)
        }.onFailure { onRefus("Aucun appareil photo sur ce téléphone.") }
        Unit
    }
    val choisirFichier = { runCatching { fichiers.launch(arrayOf("*/*")) }.onFailure { onRefus("Aucun sélecteur de fichiers.") }; Unit }
    return Triple(joindre, prendrePhoto, choisirFichier)
}

/**
 * Les images qui attendent d'accompagner la prochaine question à Igor (la conversation) : prises, jointes, ou
 * partagées depuis une autre application (« Partager vers Igor »). En mémoire seulement, jamais écrites.
 */
object PiecesConversation {
    private val _images = MutableStateFlow<List<ImageJointe>>(emptyList())
    val images: StateFlow<List<ImageJointe>> = _images.asStateFlow()

    /** Ajoute une image ; rend la raison d'un refus (limites de K3), ou null. */
    fun ajoute(img: ImageJointe): String? = Images.probleme(_images.value + img) ?: run { _images.value = _images.value + img; null }

    fun retire(i: Int) { _images.value = _images.value.filterIndexed { j, _ -> j != i } }

    /** L'appareil est oublié : les images en attente s'en vont. */
    fun vide() { _images.value = emptyList() }

    /** Les images de la question qui part ; la liste se vide. */
    fun prends(): List<ImageJointe> = _images.value.also { _images.value = emptyList() }

    const val EXTRA_IMAGES = "igor.images"
    /** Le jeton du processus ([work.igor.telephone.Orders.nonce]) : seule « Partager vers Igor » (ShareActivity) le connaît. */
    const val EXTRA_JETON = "igor.images.jeton"

    /**
     * L'intention qui porte des images partagées vers l'écran de la conversation (le droit de lire passe avec). Elle
     * porte le jeton du processus : l'écran principal est exporté, une autre application ne peut pas y faire joindre
     * des images lues avec les droits d'Igor.
     */
    fun intention(ctx: Context, cible: Class<*>, uris: List<Uri>): Intent {
        val i = Intent(ctx, cible).putParcelableArrayListExtra(EXTRA_IMAGES, ArrayList(uris)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .putExtra(EXTRA_JETON, work.igor.telephone.Orders.nonce)
        if (uris.isNotEmpty()) i.clipData = ClipData.newRawUri("images", uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        return i
    }

    /**
     * Lit les images d'une intention reçue (« Partager vers Igor ») ; rend la raison d'un refus, ou null. Sans le jeton
     * du processus (une autre application), rien n'est lu ; les adresses passent encore par [AutoritesPartage].
     */
    suspend fun depuis(ctx: Context, intent: Intent?): String? {
        if (intent?.hasExtra(EXTRA_IMAGES) != true) return null
        val jeton = intent.getStringExtra(EXTRA_JETON)
        @Suppress("DEPRECATION")
        val recues = intent.getParcelableArrayListExtra<Uri>(EXTRA_IMAGES)
        intent.removeExtra(EXTRA_IMAGES)
        intent.removeExtra(EXTRA_JETON)
        if (jeton == null || jeton != work.igor.telephone.Orders.nonce) return null
        val uris = recues.orEmpty().filter { it.scheme == "content" && AutoritesPartage.acceptee(ctx, it) }.take(Images.MAX)
        var refus: String? = null
        for (u in uris) {
            val img = Photos.prepare(ctx, u) ?: run { refus = "Une image partagée ne se lit pas."; null } ?: continue
            ajoute(img)?.let { refus = it }
        }
        return refus
    }
}

/**
 * « Lire à voix haute » une réponse, avec la voix d'Igor (`/site/app/igor/tts`), morceau par morceau
 * ([LireAVoixHaute]). Toucher encore la même réponse arrête. Sans voix d'Igor (site ancien, aucune voix réglée),
 * rien n'est lu et la raison est dite. Écrit d'après la documentation d'Android ; pas essayé sur l'appareil.
 */
object LectureVoix {
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var tache: Job? = null
    private val _texte = MutableStateFlow<String?>(null)
    /** La réponse en cours de lecture. */
    val texte: StateFlow<String?> = _texte.asStateFlow()

    fun bascule(ctx: Context, t: String, refus: (String) -> Unit) {
        val deja = _texte.value == t
        arrete()
        if (deja) return
        val morceaux = LireAVoixHaute.morceaux(t)
        if (morceaux.isEmpty()) { refus("Rien à lire dans cette réponse."); return }
        _texte.value = t
        val app = ctx.applicationContext
        tache = portee.launch {
            try {
                for (m in morceaux) {
                    val s = appelCoeur(app) { it.tts(m) }.getOrElse { refus(it.enMots()); break }
                    when (s) {
                        is Synthese.Audio -> work.igor.telephone.joueMp3(s.mp3, attributs)
                        is Synthese.Refus -> { refus("La voix d'Igor ne répond pas."); break }
                    }
                }
            } finally {
                if (_texte.value == t) _texte.value = null
            }
        }
    }

    fun arrete() { tache?.cancel(); tache = null; _texte.value = null }

    /** Lue depuis la mémoire (comme les messages de l'autoradio) : la réponse n'est jamais écrite sur le disque. */
    private val attributs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
}
