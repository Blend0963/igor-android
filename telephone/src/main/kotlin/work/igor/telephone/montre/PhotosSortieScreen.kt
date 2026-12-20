package work.igor.telephone.montre

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.montre.ClientMontre
import work.igor.commun.montre.ClientPhotos
import work.igor.commun.montre.PhotoSite
import work.igor.commun.montre.PhotoTelephone
import work.igor.commun.montre.PhotosSortie
import work.igor.telephone.IgorColors
import work.igor.telephone.Site
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.txt

/** Ce que montre l'écran « Ajouter les photos de la sortie ». */
sealed interface EtatChoixPhotos {
    /** La lecture des photos n'est pas permise ; [definitif] : Android ne la demandera plus (les réglages, alors). */
    data class Permission(val definitif: Boolean) : EtatChoixPhotos
    data object Lecture : EtatChoixPhotos
    /** [deja] : les `pid` déjà sur le site (non cochables) ; [place] : combien la séance peut encore en recevoir. */
    data class Choix(val photos: List<PhotoTelephone>, val deja: Set<String>, val place: Int) : EtatChoixPhotos
    data class Preparation(val fait: Int, val sur: Int) : EtatChoixPhotos
    /** [pretes] : mises dans la file ; [illisibles] : pas pu être réduites ; [refusees] : refusées par le site pendant l'envoi. */
    data class Fini(val pretes: Int, val illisibles: Int, val refusees: Int) : EtatChoixPhotos
}

/** La phrase de fin : ce qui est parti, ce qui attend, ce qui n'a pas pu. */
internal fun phraseFin(f: EtatChoixPhotos.Fini, enAttente: Int): String = buildList {
    val parties = f.pretes - enAttente - f.refusees
    if (parties > 0) add(if (parties == 1) "1 photo envoyée." else "$parties photos envoyées.")
    if (enAttente > 0) add(if (enAttente == 1) "1 photo partira dès que le site répondra." else "$enAttente photos partiront dès que le site répondra.")
    if (f.illisibles > 0) add(if (f.illisibles == 1) "1 photo n'a pas pu être lue." else "${f.illisibles} photos n'ont pas pu être lues.")
    if (f.refusees > 0) add("Le site en a refusé ${f.refusees}.")
    if (isEmpty()) add("Aucune photo envoyée.")
}.joinToString(" ")

/**
 * « Ajouter les photos de la sortie » : les photos du téléphone prises pendant la séance (à 5 min près), en grille de
 * vignettes à cocher. Rien ne part sans que la personne coche puis appuie sur « Envoyer ».
 */
@Composable
fun ChoixPhotosVue(e: EtatChoixPhotos, choisies: Set<Long>, vignette: @Composable (Long, Modifier) -> Unit, onCoche: (Long) -> Unit,
                   onEnvoyer: () -> Unit, onPermission: () -> Unit, onFermer: () -> Unit, enAttente: Int = 0) {
    Column(Modifier.fillMaxSize().background(IgorColors.fond)) {
        TitrePage("Photos de la sortie", onFermer, (e as? EtatChoixPhotos.Choix)?.let { "${choisies.size} cochée${if (choisies.size > 1) "s" else ""}" })
        when (e) {
            is EtatChoixPhotos.Permission -> Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                Text("Igor a besoin de lire vos photos pour montrer celles prises pendant la sortie. Rien ne part sans que vous les choisissiez.",
                    style = txt.copy(fontSize = 15.sp, color = IgorColors.pale))
                Bouton(if (e.definitif) "Ouvrir les réglages d'Android" else "Autoriser l'accès aux photos", onPermission,
                    Modifier.padding(top = 14.dp).fillMaxWidth(), SorteBouton.PRINCIPAL)
            }
            EtatChoixPhotos.Lecture -> Text("Lecture des photos…", style = txt.copy(fontSize = 15.sp, color = IgorColors.pale), modifier = Modifier.padding(18.dp))
            is EtatChoixPhotos.Choix -> {
                if (e.photos.isEmpty()) Text("Aucune photo prise pendant cette sortie sur ce téléphone.", style = txt.copy(fontSize = 15.sp, color = IgorColors.pale), modifier = Modifier.padding(18.dp))
                else {
                    Text(if (e.place <= 0) "Cette séance a déjà ${PhotosSortie.PAR_SEANCE_MAX} photos : retirez-en d'abord."
                        else "Touchez les photos à envoyer (${e.place} au plus). Elles partent réduites, sans leurs informations cachées ; l'heure et le lieu suivent à part.",
                        style = txt.copy(fontSize = 13.sp, color = IgorColors.sourd), modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp))
                    LazyVerticalGrid(GridCells.Adaptive(104.dp), Modifier.weight(1f).padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(e.photos, key = { it.mediaId }) { p ->
                            val deja = PhotosSortie.pid(p.mediaId) in e.deja
                            val oui = p.mediaId in choisies
                            Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(IgorColors.carte2)
                                .let { if (oui) it.border(3.dp, IgorColors.cyan, RoundedCornerShape(10.dp)) else it }
                                .let { if (deja) it else it.clickable(role = Role.Checkbox) { onCoche(p.mediaId) } }) {
                                vignette(p.mediaId, Modifier.fillMaxSize())
                                when {
                                    deja -> Etiquette("déjà envoyée", Modifier.align(Alignment.BottomStart))
                                    oui -> Etiquette("✓", Modifier.align(Alignment.TopEnd), IgorColors.cyan)
                                }
                            }
                        }
                    }
                }
                Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Bouton("Annuler", onFermer, Modifier.weight(1f))
                    Bouton(if (choisies.isEmpty()) "Envoyer" else "Envoyer (${choisies.size})", onEnvoyer, Modifier.weight(1f), SorteBouton.PRINCIPAL, actif = choisies.isNotEmpty())
                }
            }
            is EtatChoixPhotos.Preparation -> Text("Préparation des photos : ${e.fait} sur ${e.sur}…", style = txt.copy(fontSize = 15.sp, color = IgorColors.pale), modifier = Modifier.padding(18.dp))
            is EtatChoixPhotos.Fini -> Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                Text(phraseFin(e, enAttente), style = txt.copy(fontSize = 15.sp))
                Bouton("Fermer", onFermer, Modifier.padding(top = 14.dp).fillMaxWidth(), SorteBouton.PRINCIPAL)
            }
        }
    }
}

@Composable
private fun Etiquette(t: String, m: Modifier, fond: androidx.compose.ui.graphics.Color = IgorColors.fond.copy(alpha = 0.8f)) {
    Text(t, style = txt.copy(fontSize = 12.sp, color = if (fond == IgorColors.cyan) IgorColors.fond else IgorColors.texte),
        modifier = m.padding(5.dp).clip(RoundedCornerShape(8.dp)).background(fond).padding(horizontal = 6.dp, vertical = 2.dp))
}

@Composable
private fun Vignette(b: Bitmap?, m: Modifier) {
    if (b != null) Image(b.asImageBitmap(), null, m, contentScale = ContentScale.Crop)
}

/**
 * L'écran du choix. Extras : la séance ([EXTRA_SEANCE]), son début ([EXTRA_DEBUT], ms), sa durée ([EXTRA_DUREE], s) et
 * les `pid` déjà sur le site ([EXTRA_DEJA]). La permission de lire les photos n'est demandée qu'ici, au premier usage,
 * selon `Build.VERSION.SDK_INT` (jamais la version affichée : l'autoradio montre un faux « Android 13 »).
 */
class PhotosSortieActivity : ComponentActivity() {
    private var etat by mutableStateOf<EtatChoixPhotos>(EtatChoixPhotos.Lecture)
    private var choisies by mutableStateOf<Set<Long>>(emptySet())
    private var enAttente by mutableIntStateOf(0)
    private lateinit var seance: String
    private var debut = 0L
    private var duree = 0
    private var deja: Set<String> = emptySet()
    private var demandee = false

    private val permission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (PhotosMontre.lecturePermise(this)) lis()
        else etat = EtatChoixPhotos.Permission(!shouldShowRequestPermissionRationale(PhotosSortie.permissionLecture(Build.VERSION.SDK_INT)))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        seance = intent.getStringExtra(EXTRA_SEANCE)?.takeIf(ClientMontre.ID::matches) ?: run { finish(); return }
        debut = intent.getLongExtra(EXTRA_DEBUT, 0)
        duree = intent.getIntExtra(EXTRA_DUREE, -1)
        if (debut <= 0 || duree < 0) { finish(); return }
        deja = intent.getStringArrayExtra(EXTRA_DEJA)?.filter(PhotosSortie.PID::matches)?.toSet().orEmpty()
        setContent {
            Box(Modifier.fillMaxSize().background(IgorColors.fond).systemBarsPadding()) {
                ChoixPhotosVue(etat, choisies, { id, m ->
                    val b by produceState<Bitmap?>(null, id) { value = withContext(Dispatchers.IO) { PhotosMontre.vignette(this@PhotosSortieActivity, id) } }
                    Vignette(b, m)
                }, { id -> choisies = bascule(choisies, id, (etat as? EtatChoixPhotos.Choix)?.place ?: 0) }, ::envoie, ::demande, ::fermer, enAttente)
            }
        }
        if (PhotosMontre.lecturePermise(this)) lis() else demande()
    }

    private fun demande() {
        val e = etat
        if (e is EtatChoixPhotos.Permission && e.definitif) {
            runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))) }
            return
        }
        demandee = true
        runCatching { permission.launch(PhotosSortie.permissions(Build.VERSION.SDK_INT).toTypedArray()) }
            .onFailure { etat = EtatChoixPhotos.Permission(true) }
    }

    override fun onResume() {
        super.onResume()
        // De retour des réglages d'Android : la permission a peut-être été donnée.
        if (etat is EtatChoixPhotos.Permission && PhotosMontre.lecturePermise(this)) lis()
    }

    private fun lis() {
        etat = EtatChoixPhotos.Lecture
        lifecycleScope.launch {
            val l = withContext(Dispatchers.IO) { PhotosMontre.photosDeLaSeance(this@PhotosSortieActivity, debut, duree) }
            etat = EtatChoixPhotos.Choix(l, deja, PhotosSortie.PAR_SEANCE_MAX - deja.size)
        }
    }

    private fun envoie() {
        val e = etat as? EtatChoixPhotos.Choix ?: return
        val choix = e.photos.filter { it.mediaId in choisies }
        if (choix.isEmpty()) return
        lifecycleScope.launch {
            var pretes = 0
            var illisibles = 0
            choix.forEachIndexed { i, p ->
                etat = EtatChoixPhotos.Preparation(i, choix.size)
                val ok = withContext(Dispatchers.Default) {
                    val r = PhotosMontre.reduis(this@PhotosSortieActivity, p.mediaId)
                    r != null && PhotosMontre.ajoute(this@PhotosSortieActivity, seance, p, r)
                }
                if (ok) pretes++ else illisibles++
            }
            val avant = PhotosMontre.file(this@PhotosSortieActivity).etat().abandonnees
            val envoi = withContext(Dispatchers.IO) { PhotosMontre.envoieMaintenant(this@PhotosSortieActivity) }
            enAttente = PhotosMontre.enAttente(this@PhotosSortieActivity, seance)
            etat = EtatChoixPhotos.Fini(pretes, illisibles, (envoi.abandonnees - avant).coerceIn(0, pretes))
            setResult(Activity.RESULT_OK)
        }
    }

    private fun fermer() = finish()

    companion object {
        const val EXTRA_SEANCE = work.igor.commun.montre.EcransTelephone.EXTRA_SEANCE
        const val EXTRA_DEBUT = work.igor.commun.montre.EcransTelephone.EXTRA_DEBUT
        const val EXTRA_DUREE = work.igor.commun.montre.EcransTelephone.EXTRA_DUREE
        const val EXTRA_DEJA = work.igor.commun.montre.EcransTelephone.EXTRA_DEJA

        fun intent(ctx: Context, seanceId: String, debut: Long, dureeS: Int, deja: List<String>): Intent =
            Intent(ctx, PhotosSortieActivity::class.java).putExtra(EXTRA_SEANCE, seanceId).putExtra(EXTRA_DEBUT, debut)
                .putExtra(EXTRA_DUREE, dureeS).putExtra(EXTRA_DEJA, deja.toTypedArray())
    }
}

/**
 * Les photos de la sortie dans le détail d'une séance : celles gardées par le site (on en touche une pour la retirer),
 * celles qui attendent d'être envoyées, et « Ajouter les photos de la sortie ».
 */
@Composable
fun TuilePhotosSeance(seanceId: String, debut: Long, dureeS: Int) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    var liste by remember(seanceId) { mutableStateOf<List<PhotoSite>?>(null) }
    var probleme by remember(seanceId) { mutableStateOf<String?>(null) }
    var choisie by remember(seanceId) { mutableStateOf<String?>(null) }
    val file by PhotosMontre.etat.collectAsState()
    val enAttente = remember(file, seanceId, version) { PhotosMontre.enAttente(ctx, seanceId) }
    val client = remember { Site.client(ctx)?.porte()?.let(::ClientPhotos) }
    val ajout = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { version++ }
    LaunchedEffect(seanceId, version) {
        val c = client ?: run { probleme = "Ce téléphone n'est pas appairé à Igor."; return@LaunchedEffect }
        try { liste = c.liste(seanceId); probleme = null } catch (_: Exception) { probleme = "Les photos n'ont pas pu être lues : le site ne répond pas." }
    }
    // Une photo envoyée par la file : la liste suit.
    LaunchedEffect(file.enAttente) { if (liste != null) version++ }
    val l = liste.orEmpty()
    Tuile("Photos de la sortie", Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth(), droite = if (l.isNotEmpty()) "${l.size}" else null) {
        if (l.isNotEmpty()) LazyRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(l, key = { it.id }) { p ->
                val b by produceState<Bitmap?>(null, seanceId, p.id) {
                    value = withContext(Dispatchers.IO) { runCatching { client?.octets(seanceId, p.id)?.let { PhotosMontre.vignette(it) } }.getOrNull() }
                }
                Box(Modifier.size(84.dp).clip(RoundedCornerShape(10.dp)).background(IgorColors.carte2)
                    .let { if (choisie == p.id) it.border(3.dp, IgorColors.cyan, RoundedCornerShape(10.dp)) else it }
                    .clickable(role = Role.Button) { choisie = if (choisie == p.id) null else p.id }) {
                    Vignette(b, Modifier.fillMaxSize())
                }
            }
        }
        if (enAttente > 0) Sous(if (enAttente == 1) "1 photo attend d'être envoyée." else "$enAttente photos attendent d'être envoyées.", IgorColors.ambre)
        probleme?.let { Sous(it, IgorColors.ambre) }
        choisie?.let { pid ->
            BoutonConfirme("Retirer cette photo", "Retirer pour de bon ?") {
                scope.launch {
                    val fait = runCatching { client?.retire(seanceId, pid) != null }.getOrDefault(false)
                    if (fait) { choisie = null; version++ } else probleme = "La photo n'a pas pu être retirée : le site ne répond pas."
                }
            }
        }
        if (l.size < PhotosSortie.PAR_SEANCE_MAX) Bouton("Ajouter les photos de la sortie", {
            runCatching { ajout.launch(PhotosSortieActivity.intent(ctx, seanceId, debut, dureeS, l.map { it.id })) }
        }, Modifier.padding(top = 8.dp).fillMaxWidth())
    }
}
