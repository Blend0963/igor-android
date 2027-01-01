package work.igor.explorer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.mapbox.common.MapboxOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.CarteMapbox as JetonCarte
import work.igor.commun.SourceCarte
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.Soleil
import work.igor.commun.explorer.SourceGeo
import work.igor.explorer.ecrans.etat.ChargeTelephone
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.LiaisonCarte
import work.igor.explorer.ecrans.etat.LiaisonTrajets
import work.igor.explorer.ecrans.etat.ReglagesGardes
import work.igor.explorer.ecrans.ui.ActionsExplorer
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.EcranExplorer
import work.igor.explorer.ecrans.ui.HoteTrajets
import work.igor.explorer.ecrans.ui.MoteurDeFond
import work.igor.explorer.ecrans.ui.Texte
import work.igor.explorer.ecrans.ui.margeDesCoins

/**
 * Explorer : l'hôte des écrans d'Explorer (module explorer-ecrans) sur la carte de Mapbox (CarteMapbox). Ici :
 * le jeton public demandé au site, la permission de position, la signature des fonds d'igor-geo, et l'ouverture des
 * écrans de l'application Igor (la Maison, « Demander à Igor ») par leur nom. Le reste est dans explorer-ecrans.
 */
class ExplorerActivity : ComponentActivity(), ActionsExplorer {
    private var etat by mutableStateOf<Etat>(Etat.Attente)
    private lateinit var explorer: ExplorerEtat
    private var geo: Geo? = null
    private lateinit var hote: HoteTrajets

    private sealed interface Etat {
        data object Attente : Etat
        data class Prete(val carte: JetonCarte) : Etat
        data class Refus(val raison: String) : Etat
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val gardes = ReglagesGardes(this)
        // Un guidage qui a continué sans l'écran (MoteurDeFond) : l'écran rouvert retrouve son état, rien ne recommence.
        // Explorer est la carte de la ville : le sport a son application (Igor Sport, croquis 149).
        explorer = MoteurDeFond.etat { ExplorerEtat(gardes.lis().copy(mode = work.igor.commun.explorer.ModeCarte.VILLE), gardes::garde) }
        // Une vraie ouverture (pas une rotation ni un pli) : le relief repart coupé (croquis 119), même si l'état a survécu.
        if (savedInstanceState == null) explorer.ouverture()
        // Un état d'avant (guidage continué en fond) resté en Sport : Explorer revient à la ville.
        if (explorer.carte.mode.value != work.igor.commun.explorer.ModeCarte.VILLE) explorer.carte.basculeMode(work.igor.commun.explorer.ModeCarte.VILLE)
        geo = SourceGeo.geo
        hote = HoteTrajets(this, explorer)
        hote.intent(intent)
        // Croquis 144 : sur l'écran verrouillé, seul le guidage se manipule ; le reste demande de déverrouiller.
        explorer.panneaux.verrouille = ::verrouille
        explorer.panneaux.deverrouille = ::demandeDeverrouiller
        // La carte de secours d'igor-geo (si Mapbox ne charge pas) passe par la porte signée du site : la carte pose la
        // signature de ses tuiles seulement alors (CarteMapbox.passeAuSecours), et la retire en s'en allant.
        charge()
        setContent { work.igor.theme.SocleIgor { Ecran() } }
    }

    // Rouverte par la notification « Trajet en cours » (singleTask) : revenir au mode trajet.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Une nouvelle ouverture (icône, widget, trajet) sur l'activité encore vivante : le relief repart coupé aussi.
        // Un retour par le multitâche ou une rotation ne passent pas par ici.
        explorer.ouverture()
        hote.intent(intent)
    }


    override fun onDestroy() {
        hote.detache()
        super.onDestroy()
    }

    private fun charge() {
        // Un guidage qui continue (MoteurDeFond) avec la carte déjà ouverte dans ce processus : rien à redemander, et
        // jamais d'écran « Refus » pendant qu'il guide (application sans la maison).
        val connue = derniere
        if (connue != null && explorer.guidage.actif.value) { etat = Etat.Prete(connue); return }
        etat = Etat.Attente
        val demande = SourceCarte.demande
        if (demande == null) { etat = Etat.Refus("Ouvrez d'abord Igor pour appairer ce téléphone."); return }
        lifecycleScope.launch {
            etat = runCatching { demande() }.fold(
                onSuccess = { c ->
                    // Le jeton vient du site, ou, sans lui, de la copie gardée chiffrée par l'application (coffre de clés).
                    MapboxOptions.accessToken = c.jeton
                    derniere = c
                    Etat.Prete(c)
                },
                onFailure = { x ->
                    connue?.takeIf { explorer.guidage.actif.value }?.let { Etat.Prete(it) } ?: Etat.Refus(x.message ?: "La carte ne répond pas.")
                },
            )
        }
    }

    private fun positionPermise() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @Composable
    private fun Ecran() {
        // Sur le socle (un trajet s'enregistre) ou pendant un guidage : l'écran ne se met jamais en veille, et sa luminosité
        // ne baisse pas d'elle-même (pleine de jour, réglée la nuit) ; revue chaque minute.
        val socle by explorer.trajetEnCours.debut.collectAsState()
        val guidage by explorer.guidage.actif.collectAsState()
        val aLaMain by explorer.trajetEnCours.manuel.collectAsState()
        // Sorti de la voiture (guidage en pause) : l'écran s'éteint comme d'ordinaire, il restait allumé en plein jour.
        val aPied by explorer.guidage.horsVoiture.collectAsState()
        val guide = guidage && !aPied
        val allume = socle != null || guide || aLaMain != null
        // Croquis 144 : pendant tout guidage, la carte se montre par-dessus l'écran verrouillé (sans rallumer l'écran), pause comprise : elle revient seule en voiture.
        LaunchedEffect(guidage) { montreSurVerrou(guidage) }
        // L'écran déporté à 60 Hz : la carte y tient 30 images par seconde.
        val deporte by explorer.deporte.collectAsState(false)
        LaunchedEffect(deporte) { window.attributes = window.attributes.apply { preferredRefreshRate = if (deporte) 60f else 0f } }
        // La batterie, mesurée tant qu'il sert d'écran : si elle baisse ou s'il chauffe, la carte dessine moins.
        LaunchedEffect(deporte) { if (deporte) ChargeTelephone.suis(this@ExplorerActivity) { explorer.sobre.value = it } }
        val sobre by explorer.sobre.collectAsState()
        LaunchedEffect(allume, sobre) {
            val w = window
            if (!allume) {
                w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                w.attributes = w.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
                return@LaunchedEffect
            }
            w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            while (true) {
                val l = Soleil.luminositeSocle(System.currentTimeMillis(), explorer.carte.position.value?.point, java.time.LocalTime.now().hour, baisse = sobre && ChargeTelephone.baisse(this@ExplorerActivity))
                if (w.attributes.screenBrightness != l) w.attributes = w.attributes.apply { screenBrightness = l }
                delay(60_000)
            }
        }
        Box(Modifier.fillMaxSize().background(Couleurs.fond)) {
            when (val e = etat) {
                Etat.Attente -> Message("Ouverture de la carte…")
                is Etat.Refus -> Message(e.raison, "Réessayer") { charge() }
                is Etat.Prete -> Carte(e.carte)
            }
        }
    }

    private var demandeDePosition: (() -> Unit)? = null
    override fun demandePosition() { demandeDePosition?.invoke() }

    @Composable
    private fun Carte(jeton: JetonCarte) {
        val scope = rememberCoroutineScope()
        val carte = remember { CarteMapbox(this, geo, scope, avecBloc = true) }
        // La carte quitte l'écran : sa signature (si elle l'a posée) est retirée, pas celle d'une autre.
        DisposableEffect(carte) { onDispose { carte.ferme() } }
        var permise by remember { mutableStateOf(positionPermise()) }
        val lanceur = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permise = positionPermise() }
        demandeDePosition = { lanceur.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
        LaunchedEffect(Unit) { if (!permise) demandeDePosition?.invoke() }
        DisposableEffect(permise) {
            if (permise) carte.allumePosition()
            // Le GPS du repère suit l'activité : coupé en arrière-plan, repris au retour (relecture du 10 décembre).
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
        // L'état du socle et la carte, liés tant que l'écran est là.
        LaunchedEffect(carte) { LiaisonCarte(explorer, carte).suis() }
        LaunchedEffect(carte) { LiaisonTrajets(explorer, geo, carte, taille = hote::taille).suis() }
        val ctx = remember(carte) { ContexteExplorer(geo, carte, this) }
        EcranExplorer(explorer, ctx, margeDesCoins(), permise) {
            AndroidView(factory = { carte.vue }, modifier = Modifier.fillMaxSize())
        }
    }

    override fun parlerAIgor() { if (!bloqueSiVerrouille()) ouvre(DEMANDER) }
    override fun maison() { if (!bloqueSiVerrouille()) ouvre(MAISON) }
    override fun partage(titre: String, texte: String): Boolean { if (bloqueSiVerrouille()) return true; hote.partage(titre, texte); return true }
    override fun ouvreLien(url: String): Boolean { if (bloqueSiVerrouille()) return true; hote.ouvreLien(url); return true }
    override fun importeGpx() { if (!bloqueSiVerrouille()) hote.importeGpx() }
    // Verrouillé : vrai (géré : rien n'est composé, on demande de déverrouiller) ; sinon l'écran compose lui-même.
    override fun appelle(numero: String): Boolean = bloqueSiVerrouille()
    override fun montrePossible(): Boolean = hote.montrePossible()
    override fun envoieMontre(t: work.igor.commun.explorer.TraceGpx) { if (!bloqueSiVerrouille()) hote.envoieMontre(t) }
    override fun igorSportPresent(): Boolean = runCatching { packageManager.getActivityInfo(android.content.ComponentName(packageName, IGOR_SPORT), 0); true }.getOrDefault(false)
    override fun ouvreIgorSport(ici: work.igor.commun.explorer.PointGeo?) {
        if (bloqueSiVerrouille()) return
        runCatching {
            val i = Intent().setClassName(packageName, IGOR_SPORT).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            if (ici != null) i.putExtra(IgorSportActivity.EXTRA_LAT, ici.lat).putExtra(IgorSportActivity.EXTRA_LON, ici.lon)
            startActivity(i)
        }
    }

    /* ----- L'écran verrouillé (croquis 144) ----- */

    private fun verrouille(): Boolean = getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true

    private fun demandeDeverrouiller() {
        runCatching { getSystemService(android.app.KeyguardManager::class.java)?.requestDismissKeyguard(this, null) }
    }

    /** Verrouillé : demande de déverrouiller et dit vrai (le geste n'est pas fait ; on le refait une fois déverrouillé). */
    private fun bloqueSiVerrouille(): Boolean {
        if (!verrouille()) return false
        demandeDeverrouiller()
        return true
    }

    @Suppress("DEPRECATION")
    private fun montreSurVerrou(oui: Boolean) {
        if (android.os.Build.VERSION.SDK_INT >= 27) setShowWhenLocked(oui)
        else if (oui) window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
    }

    /** Ouvre un écran de l'application Igor par son nom : Explorer ne dépend pas de son code. */
    private fun ouvre(activite: String) {
        runCatching {
            startActivity(Intent().setClassName(packageName, activite)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
    }

    @Composable
    private fun Message(texte: String, action: String? = null, onAction: () -> Unit = {}) {
        Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.explorer_oeil), null, Modifier.size(44.dp))
            Spacer(Modifier.size(16.dp))
            Texte(texte, Couleurs.texte, 17.sp)
            if (action != null) {
                Spacer(Modifier.size(18.dp))
                Texte(action, Couleurs.texte, 15.sp, Modifier.clip(RoundedCornerShape(20.dp)).background(Couleurs.carte)
                    .clickable(role = Role.Button, onClick = onAction).padding(horizontal = 20.dp, vertical = 10.dp))
            }
            Spacer(Modifier.size(12.dp))
            Texte("Revenir à la Maison", Couleurs.sourd, 14.sp, Modifier.clickable { maison() }.padding(8.dp))
        }
    }

    private companion object {
        /** La dernière carte ouverte dans ce processus (en mémoire seulement). */
        @Volatile var derniere: JetonCarte? = null
        const val MAISON = "work.igor.telephone.MainActivity"
        const val DEMANDER = "work.igor.telephone.AskActivity"
        const val IGOR_SPORT = "work.igor.explorer.IgorSportActivity"
    }
}
