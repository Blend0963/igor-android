package work.igor.explorer

import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.lifecycleScope
import com.mapbox.common.MapboxOptions
import kotlinx.coroutines.launch
import work.igor.commun.SourceCarte
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.ClientMontre
import work.igor.commun.sport.CalendrierVideo
import work.igor.commun.sport.CarteSportNoms
import work.igor.commun.sport.EffacementVideo
import work.igor.commun.sport.OptionsCarteSport
import work.igor.commun.sport.SortieOuverte
import work.igor.commun.sport.SortieSport
import work.igor.commun.sport.SourceSport
import work.igor.explorer.ecrans.sport.ActionsCarteSport
import work.igor.explorer.ecrans.sport.EcranCarteSport
import work.igor.explorer.ecrans.sport.EtatCarteSport
import work.igor.explorer.ecrans.sport.EtatVideo
import work.igor.explorer.ecrans.sport.FondUniSport
import work.igor.explorer.ecrans.sport.ImageSurvol
import work.igor.explorer.ecrans.sport.VideoSurvol
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Oeil
import work.igor.explorer.ecrans.ui.Texte
import java.io.File

/**
 * La carte Sport (croquis 95) : une séance de la montre en relief, son tracé coloré, son profil relié, ses portions,
 * ses photos, « Revoir la sortie », « Tous mes passages » et la vidéo du survol. Une activité à part d'Explorer (on
 * sépare les métiers) ; ouverte par la page Sport du téléphone, la séance posée dans SortieOuverte et son identifiant
 * dans l'Intent. Les écrans sont dans explorer-ecrans (sport), la carte dans CarteSportMapbox.
 *
 * Ce qu'elle lit : la séance, ses photos et vos passages, au site seulement (le carnet de la personne). Rien n'est
 * envoyé ; la vidéo est fabriquée ici et partagée par le menu de partage d'Android.
 */
class SportCarteActivity : ComponentActivity() {
    private var etat by mutableStateOf<EtatCarteSport?>(null)
    private var probleme by mutableStateOf<String?>(null)
    /** Le jeton de Mapbox : null en attente, vrai s'il est là, faux sinon (la carte se dessine alors sur un fond uni). */
    private var jeton by mutableStateOf<Boolean?>(null)
    private var carte: CarteSportMapbox? = null
    private val reglages by lazy { getSharedPreferences(REGLAGES, MODE_PRIVATE) }
    private var partagee: File? = null

    /**
     * Le menu de partage refermé : la vidéo est effacée un peu après (le temps que l'autre application la lise), dans
     * une portée du processus : l'activité détruite entre-temps ne l'annule pas.
     */
    private val partage = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val f = partagee ?: return@registerForActivityResult
        partagee = null
        EffacementVideo.plusTard(f, EFFACER_APRES_MS)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        nettoie()
        val id = intent.getStringExtra(CarteSportNoms.EXTRA_SEANCE)?.takeIf { ClientMontre.ID.matches(it) }
        if (id == null) { finish(); return }
        lifecycleScope.launch {
            val sortie = SortieOuverte.prends(id) ?: relis(id)
            if (sortie == null) { probleme = "La séance n'a pas pu être lue : le site ne répond pas."; return@launch }
            val e = EtatCarteSport(sortie, OptionsCarteSport.lis(reglages.getString(OPTIONS, null)))
            etat = e
            jeton = prepareJeton()
            SourceSport.photos?.invoke()?.let { source -> e.chargePhotos(source, ::decode) }
        }
        lifecycleScope.launch {
            // « Mes autres passages » : lus une fois, quand l'option est allumée.
            snapshotFlow { etat?.options?.passages == true }.collect { oui ->
                val e = etat
                if (oui && e != null) e.chargeAutres(::passages)
            }
        }
        setContent { work.igor.theme.SocleIgor { Ecran() } }
    }

    /** La séance relue au site (le processus a été tué pendant que la carte était ouverte). */
    private suspend fun relis(id: String): SortieSport? {
        val porte = SourceSport.porte?.invoke() ?: return null
        return runCatching { SortieSport(ClientMontre(porte).seance(id), null) }.getOrNull()
    }

    /** Le jeton public de Mapbox : celui déjà en mémoire (Explorer ouvert), sinon demandé au site, gardé en mémoire seulement. */
    private suspend fun prepareJeton(): Boolean {
        if (runCatching { MapboxOptions.accessToken.startsWith("pk.") }.getOrDefault(false)) return true
        val j = runCatching { SourceCarte.demande?.invoke()?.jeton }.getOrNull() ?: return false
        if (!j.startsWith("pk.")) return false
        return runCatching { MapboxOptions.accessToken = j; true }.getOrDefault(false)
    }

    private suspend fun passages(sport: String, jours: Int): List<List<PointGeo>> {
        val porte = SourceSport.porte?.invoke() ?: throw IllegalStateException("pas de site")
        return ClientMontre(porte).passages(sport, jours)
    }

    /** Une photo réduite à 1 600 px de côté au plus pour l'écran. */
    private fun decode(o: ByteArray): ImageBitmap? = runCatching {
        val bornes = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(o, 0, o.size, bornes)
        var n = 1
        while (maxOf(bornes.outWidth, bornes.outHeight) / (n * 2) >= 1600) n *= 2
        BitmapFactory.decodeByteArray(o, 0, o.size, BitmapFactory.Options().apply { inSampleSize = n })?.asImageBitmap()
    }.getOrNull()

    @Composable
    private fun Ecran() {
        val e = etat
        Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
            if (e == null) Message(probleme ?: "Ouverture de la sortie…")
            else EcranCarteSport(e, actions(e)) { m ->
                when (jeton) {
                    true -> {
                        val c = remember { CarteSportMapbox(this@SportCarteActivity, e).also { carte = it } }
                        DisposableEffect(c) { onDispose { c.ferme(); if (carte === c) carte = null } }
                        LaunchedEffect(c) { c.suis() }
                        AndroidView(factory = { c.vue }, modifier = m)
                    }
                    false -> {
                        LaunchedEffect(Unit) { e.sansFond = true }
                        FondUniSport(e, m)
                    }
                    null -> FondUniSport(e, m)
                }
            }
        }
    }

    private fun actions(e: EtatCarteSport) = ActionsCarteSport(
        onFermer = { finish() },
        onRecentrer = { carte?.recentre() },
        onOptions = { o -> reglages.edit().putString(OPTIONS, o.texte()).apply() },
        onVideo = { video(e) },
        onPassages = { s, p -> lifecycleScope.launch { e.ouvrePassages(s, p, ::passages); carte?.recentre() } },
    )

    /** La vidéo du survol : fabriquée image par image depuis la carte, puis partagée (jamais envoyée au site). */
    private fun video(e: EtatCarteSport) {
        if (e.video is EtatVideo.EnCours) return
        val c = carte
        if (c == null) { e.video = EtatVideo.Probleme("La vidéo a besoin du fond de carte (réseau et jeton Mapbox)."); return }
        lifecycleScope.launch {
            e.arreteSurvol()
            e.video = EtatVideo.EnCours(0f)
            val dossier = File(cacheDir, CalendrierVideo.DOSSIER).apply { mkdirs() }
            val f = File(dossier, "survol-${System.currentTimeMillis()}.mp4")
            val police = runCatching { ResourcesCompat.getFont(this@SportCarteActivity, work.igor.explorer.ecrans.R.font.barlow_medium) }.getOrNull()
            val p = e.profil
            val images = CalendrierVideo.de().images
            val r = try {
                VideoSurvol.fabrique(f, { k, cal -> c.imageSurvol(cal.fraction(k)) }, { e.video = EtatVideo.EnCours(it) }) { carre, k ->
                    val chiffres = p?.let { it.bulle(it.aDistance(it.total * k / maxOf(1, images - 1)), e.sport).substringBefore('\n') }.orEmpty()
                    ImageSurvol.habille(carre, e.titre, chiffres, police)
                }
            } finally {
                c.finVideo()
            }
            when (r) {
                is VideoSurvol.Resultat.Faite -> { e.video = EtatVideo.Aucune; partage(r.fichier) }
                is VideoSurvol.Resultat.Echec -> e.video = EtatVideo.Probleme(r.texte)
            }
        }
    }

    private fun partage(f: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(this, "$packageName$AUTORITE", f)
            val envoi = Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            partagee = f
            partage.launch(Intent.createChooser(envoi, "Partager la vidéo du survol"))
        }.onFailure { f.delete(); partagee = null; etat?.video = EtatVideo.Probleme("Le partage n'a pas pu s'ouvrir.") }
    }

    /** Les vidéos de plus de 24 h (ou d'une horloge changée) sont effacées. */
    private fun nettoie() {
        val maintenant = System.currentTimeMillis()
        File(cacheDir, CalendrierVideo.DOSSIER).listFiles()?.forEach { if (CalendrierVideo.aEffacer(it.lastModified(), maintenant)) it.delete() }
    }

    @Composable
    private fun Message(texte: String) {
        Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Oeil(44.dp)
            Spacer(Modifier.size(16.dp))
            Texte(texte, Couleurs.texte, 17.sp)
        }
    }

    private companion object {
        const val REGLAGES = "carte_sport"
        const val OPTIONS = "options"
        /** Le suffixe de l'autorité du fournisseur des vidéos (manifeste : ${applicationId}.survol). */
        const val AUTORITE = ".survol"
        const val EFFACER_APRES_MS = 120_000L
    }
}

/** Le fournisseur des vidéos du survol : une classe à lui, pour ne pas se mêler à celui des photos du téléphone. */
class FichiersSurvol : FileProvider()
