package work.igor.explorer

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.mapbox.common.MapboxOptions
import kotlinx.coroutines.launch
import work.igor.commun.CarteMapbox as JetonCarte
import work.igor.commun.SourceCarte
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.SourceGeo
import work.igor.commun.explorer.TrajetsDemandes
import work.igor.commun.explorer.guidage.ModeTrajet
import work.igor.commun.montre.SeanceDetail
import work.igor.commun.sport.CarteSportNoms
import work.igor.commun.sport.SortieOuverte
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.LiaisonCarte
import work.igor.explorer.ecrans.etat.LiaisonTrajets
import work.igor.explorer.ecrans.etat.ReglagesGardes
import work.igor.explorer.ecrans.sport.appli.AppliIgorSport
import work.igor.explorer.ecrans.sport.appli.EtatAppliSport
import work.igor.explorer.ecrans.sport.appli.LecteurCodeBarre
import work.igor.explorer.ecrans.sport.appli.TeintesAppli
import work.igor.explorer.ecrans.sport.appli.TexteCourant
import work.igor.explorer.ecrans.sport.appli.TexteSport
import work.igor.explorer.ecrans.ui.ActionsExplorer
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.HoteTrajets
import work.igor.explorer.ecrans.ui.margeDesCoins

/**
 * Igor Sport (croquis 149) : la troisième entrée de l'application, avec son icône et sa tâche, comme Explorer (même
 * appairage, même cœur). La carte est celle d'Explorer, ouverte en Sport et sans guidage : « Y aller » passe la main à
 * Explorer. Autour, les quatre pages d'Igor Sport (explorer-ecrans, sport/appli). Pas d'Igor Sport sur l'autoradio :
 * l'activité n'y est jamais ouverte (aucun lien vers elle depuis l'écran de la voiture).
 */
class IgorSportActivity : ComponentActivity(), ActionsExplorer {
    private var etat by mutableStateOf<Etat>(Etat.Attente)
    private lateinit var explorer: ExplorerEtat
    private lateinit var hote: HoteTrajets
    private val appli = EtatAppliSport()
    private var geo: Geo? = null

    private sealed interface Etat {
        data object Attente : Etat
        data class Prete(val carte: JetonCarte) : Etat
        data class Refus(val raison: String) : Etat
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val gardes = ReglagesGardes(this)
        // La carte s'ouvre en Sport ; les réglages gardés (calques, fonds) restent ceux d'Explorer, qui reste en Ville.
        explorer = etatSport ?: ExplorerEtat(gardes.lis().copy(mode = ModeCarte.SPORT), { r -> gardes.garde(r.copy(mode = ModeCarte.VILLE)) }).also { etatSport = it }
        if (savedInstanceState == null) explorer.carte.ouverture()
        geo = SourceGeo.geo
        hote = HoteTrajets(this, explorer)
        lieuDemande(intent)
        charge()
        setContent { Ecran() }
    }

    // Rouverte depuis Explorer (« Igor Sport ↗ » d'un sentier) : la carte va au départ du sentier.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        lieuDemande(intent)
    }

    /** Le départ d'un sentier passé par Explorer (même application) ; une position hors du globe est ignorée. */
    private fun lieuDemande(i: Intent?) {
        if (i == null || !i.hasExtra(EXTRA_LAT) || !i.hasExtra(EXTRA_LON)) return
        val p = PointGeo(i.getDoubleExtra(EXTRA_LAT, Double.NaN), i.getDoubleExtra(EXTRA_LON, Double.NaN))
        i.removeExtra(EXTRA_LAT); i.removeExtra(EXTRA_LON)
        if (!p.lat.isFinite() || !p.lon.isFinite() || p.lat !in -90.0..90.0 || p.lon !in -180.0..180.0) return
        aller = p
        appli.onglet.value = work.igor.commun.sport.OngletSport.CARTE
    }
    private var aller by mutableStateOf<PointGeo?>(null)

    override fun onDestroy() {
        hote.detache()
        super.onDestroy()
    }

    private fun charge() {
        etat = Etat.Attente
        val demande = SourceCarte.demande
        if (demande == null) { etat = Etat.Refus("Ouvrez d'abord Igor pour appairer ce téléphone."); return }
        lifecycleScope.launch {
            etat = runCatching { demande() }.fold(
                onSuccess = { c -> MapboxOptions.accessToken = c.jeton; derniere = c; Etat.Prete(c) },
                // Sans réponse du site, la dernière carte ouverte dans ce processus sert encore.
                onFailure = { x -> derniere?.let { Etat.Prete(it) } ?: Etat.Refus(x.message ?: "La carte ne répond pas.") },
            )
        }
    }

    private fun positionPermise() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @Composable
    private fun Ecran() {
        Box(Modifier.fillMaxSize().background(TeintesAppli.fond)) {
            when (val e = etat) {
                Etat.Attente -> Message("Ouverture d'Igor Sport…")
                is Etat.Refus -> Message(e.raison, "Réessayer") { charge() }
                is Etat.Prete -> Carte()
            }
        }
    }

    private var demandeDePosition: (() -> Unit)? = null
    override fun demandePosition() { demandeDePosition?.invoke() }

    @Composable
    private fun Carte() {
        val scope = rememberCoroutineScope()
        val carte = remember { CarteMapbox(this, geo, scope) }
        DisposableEffect(carte) { onDispose { carte.ferme() } }
        var permise by remember { mutableStateOf(positionPermise()) }
        val lanceur = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permise = positionPermise() }
        demandeDePosition = { lanceur.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
        LaunchedEffect(Unit) { if (!permise) demandeDePosition?.invoke() }
        DisposableEffect(permise) {
            if (permise) carte.allumePosition()
            val cycle = androidx.lifecycle.LifecycleEventObserver { _, ev ->
                when (ev) {
                    androidx.lifecycle.Lifecycle.Event.ON_STOP -> carte.suspendsPosition()
                    androidx.lifecycle.Lifecycle.Event.ON_START -> if (permise) carte.reprendsPosition()
                    else -> Unit
                }
            }
            lifecycle.addObserver(cycle)
            onDispose { lifecycle.removeObserver(cycle) }
        }
        LaunchedEffect(carte) { LiaisonCarte(explorer, carte).suis() }
        LaunchedEffect(carte) { LiaisonTrajets(explorer, geo, carte, taille = hote::taille).suis() }
        val ctx = remember(carte) { ContexteExplorer(geo, carte, this) }
        LaunchedEffect(carte, aller) { aller?.let { p -> explorer.sport.vaA(p); ctx.carte.recentre(p, 13.0); aller = null } }
        AppliIgorSport(explorer, appli, ctx, margeDesCoins(), permise) {
            AndroidView(factory = { carte.vue }, modifier = Modifier.fillMaxSize())
        }
    }

    /* ----- Ce que les écrans demandent ----- */

    override fun parlerAIgor() = ouvre(DEMANDER)
    override fun maison() = ouvre(MAISON)
    override fun partage(titre: String, texte: String): Boolean { hote.partage(titre, texte); return true }
    override fun ouvreLien(url: String): Boolean { hote.ouvreLien(url); return true }
    override fun importeGpx() = hote.importeGpx()
    override fun montrePossible(): Boolean = hote.montrePossible()
    override fun envoieMontre(t: work.igor.commun.explorer.TraceGpx) = hote.envoieMontre(t)

    /** « Y aller » : l'itinéraire se prépare dans Explorer (le jeton de ce processus, comme la notification d'Igor). */
    override fun yAller(point: PointGeo, nom: String): Boolean = runCatching {
        startActivity(Intent().setComponent(ComponentName(packageName, EXPLORER))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(TrajetsDemandes.EXTRA_JETON, TrajetsDemandes.jeton)
            .putExtra(TrajetsDemandes.EXTRA_NOM, nom.take(TrajetsDemandes.NOM_MAX))
            .putExtra(TrajetsDemandes.EXTRA_LAT, point.lat)
            .putExtra(TrajetsDemandes.EXTRA_LON, point.lon)
            .putExtra(TrajetsDemandes.EXTRA_MODE, ModeTrajet.VOITURE.cle))
        true
    }.getOrDefault(false)

    /** « Revoir » : la relecture en 3D de la carte Sport (croquis 95), dans ce même module. */
    override fun revoir(d: SeanceDetail): Boolean {
        SortieOuverte.pose(d, null)
        return runCatching {
            startActivity(Intent().setComponent(ComponentName(packageName, CarteSportNoms.ACTIVITE)).putExtra(CarteSportNoms.EXTRA_SEANCE, d.seance.id))
            true
        }.getOrDefault(false)
    }

    override suspend fun scanne(): String? = LecteurCodeBarre.lis(this)

    override fun envoieGpx(): Boolean = runCatching {
        startActivity(Intent().setClassName(packageName, work.igor.commun.montre.EcransTelephone.ENVOI_GPX)); true
    }.getOrDefault(false)

    override fun ajoutePhotos(seance: String, debut: Long, dureeS: Int, deja: List<String>): Boolean = runCatching {
        val e = work.igor.commun.montre.EcransTelephone
        startActivity(Intent().setClassName(packageName, e.PHOTOS).putExtra(e.EXTRA_SEANCE, seance).putExtra(e.EXTRA_DEBUT, debut)
            .putExtra(e.EXTRA_DUREE, dureeS).putExtra(e.EXTRA_DEJA, deja.toTypedArray()))
        true
    }.getOrDefault(false)

    private fun ouvre(activite: String) {
        runCatching {
            startActivity(Intent().setClassName(packageName, activite).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
    }

    @Composable
    private fun Message(texte: String, action: String? = null, onAction: () -> Unit = {}) {
        Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            TexteSport("IGOR SPORT", TeintesAppli.orange, 34.sp)
            Spacer(Modifier.size(16.dp))
            TexteCourant(texte, TeintesAppli.texte, 17.sp)
            if (action != null) {
                Spacer(Modifier.size(18.dp))
                TexteSport(action.uppercase(), TeintesAppli.texte, 17.sp, Modifier.clip(RoundedCornerShape(20.dp)).background(TeintesAppli.panneau2)
                    .clickable(role = Role.Button, onClick = onAction).padding(horizontal = 20.dp, vertical = 10.dp))
            }
            Spacer(Modifier.size(12.dp))
            TexteCourant("Revenir à Igor", TeintesAppli.pale, 14.sp, Modifier.clickable { maison() }.padding(8.dp))
        }
    }

    companion object {
        const val EXTRA_LAT = "igor.sport.lat"
        const val EXTRA_LON = "igor.sport.lon"
        /** La carte ouverte et l'état de la carte Sport, gardés dans ce processus (en mémoire seulement). */
        @Volatile private var derniere: JetonCarte? = null
        @Volatile private var etatSport: ExplorerEtat? = null
        private const val MAISON = "work.igor.telephone.MainActivity"
        private const val DEMANDER = "work.igor.telephone.AskActivity"
        private const val EXPLORER = "work.igor.explorer.ExplorerActivity"
    }
}
