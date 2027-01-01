package work.igor.telephone.voiture

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.time.ZoneId
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import work.igor.commun.voiture.ClientDepenses
import work.igor.commun.voiture.ClientSante
import work.igor.commun.voiture.ClientTrajets
import work.igor.commun.voiture.MoisDepenses
import work.igor.commun.voiture.MotsSante
import work.igor.commun.voiture.SanteVoiture
import work.igor.commun.voiture.TrajetVu
import work.igor.commun.voiture.VoitureEnBref
import work.igor.telephone.coeur.appelCoeur
import work.igor.telephone.page205.EtatPageVoiture
import work.igor.telephone.page205.GestesVoiture
import work.igor.telephone.page205.PageVoiture

/** Ce qu'un geste de la page Voiture ouvre ; [trajet] : sa fiche. « Retour » ramène à la page. */
class DemandeVoiture(val quoi: Quoi, val trajet: TrajetVu? = null, val sante: SanteVoiture? = null) { enum class Quoi { LISTE, PLEIN, SANTE, GARAGE } }

/** Les dernières lectures : revenir d'une fiche ne montre pas une page blanche. En mémoire seulement. */
internal object VoitureLue {
    /** Change à chaque oubli : une lecture partie avant n'écrit plus rien ici. */
    @Volatile var tour = 0
        private set
    var trajets: List<TrajetVu>? = null
    var mois: List<MoisDepenses>? = null
    var sante: SanteVoiture? = null

    /** L'appareil n'est plus appairé : le carnet de ce compte s'en va. */
    fun oublie() { tour++; trajets = null; mois = null; sante = null }
    /** Un trajet effacé depuis sa fiche : la page ne le montre plus, même avant d'être relue. */
    fun efface(id: String) { trajets = trajets?.filterNot { it.id == id } }
}

/** La page Voiture du téléphone (croquis 246), lue sur le site chaque fois qu'on y revient. */
@Composable
fun VoitureOnglet(visible: Boolean, onOuvrir: (DemandeVoiture) -> Unit) {
    val ctx = LocalContext.current; val vie = LocalLifecycleOwner.current; val scope = rememberCoroutineScope()
    var trajets by remember { mutableStateOf(VoitureLue.trajets) }
    var mois by remember { mutableStateOf(VoitureLue.mois) }
    var sante by remember { mutableStateOf(VoitureLue.sante) }
    var erreur by remember { mutableStateOf<String?>(null) }
    suspend fun lis() = coroutineScope {
        val tour = VoitureLue.tour
        fun garde(ecrit: () -> Unit) { if (tour == VoitureLue.tour) ecrit() }
        launch { appelCoeur(ctx) { c -> ClientTrajets(c.porte()).page(null, 100) }.fold({ garde { trajets = it.trajets; VoitureLue.trajets = it.trajets }; erreur = null }, { erreur = it.motVoiture() }) }
        launch { appelCoeur(ctx) { c -> ClientDepenses(c.porte()).mois() }.onSuccess { garde { mois = it; VoitureLue.mois = it } } }
        launch { appelCoeur(ctx) { c -> ClientSante(c.porte()).sante() }.onSuccess { garde { sante = it; VoitureLue.sante = it } } }
    }
    LaunchedEffect(visible) { if (visible) vie.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { TrajetsTelephone.envoyes.collect { lis() } } }
    val maintenant = System.currentTimeMillis(); val zone = ZoneId.systemDefault()
    val s = sante
    PageVoiture(
        EtatPageVoiture(trajets?.let { VoitureEnBref.de(it, mois, s, maintenant, zone) }, erreur, s?.let(MotsSante::enBref), s?.let { MotsSante.points(it).size } ?: 0, s != null),
        GestesVoiture(
            onTrajet = { onOuvrir(DemandeVoiture(DemandeVoiture.Quoi.LISTE, trajet = it)) }, onTous = { onOuvrir(DemandeVoiture(DemandeVoiture.Quoi.LISTE)) },
            onSante = { onOuvrir(DemandeVoiture(DemandeVoiture.Quoi.SANTE, sante = s)) }, onPlein = { onOuvrir(DemandeVoiture(DemandeVoiture.Quoi.PLEIN)) },
            onGarage = { onOuvrir(DemandeVoiture(DemandeVoiture.Quoi.GARAGE, sante = s)) }, onReessayer = { erreur = null; scope.launch { lis() } },
        ), maintenant, zone,
    )
}
