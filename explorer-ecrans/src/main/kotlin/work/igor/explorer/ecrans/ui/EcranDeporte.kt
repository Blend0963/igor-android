package work.igor.explorer.ecrans.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.explorer.ecrans.etat.ExplorerEtat

/*
 * L'écran déporté « carte seule » (inventaire du 5 décembre 2026, § 3 et § 8) : le téléphone est sur le socle et un
 * autoradio reçoit le guidage. C'est l'autoradio qui montre les virages, les chiffres et la frise, et qui parle ; le
 * téléphone ne montre que la carte, le tracé et la flèche (dessinés par la carte elle-même), et un seul bouton,
 * « recentrer », quand la carte a été déplacée à la main. Le doigt peut encore choisir un itinéraire tracé
 * (PublicationGuidage.touche). Le trajet se termine par Stop sur l'autoradio ou en quittant le socle.
 */

/** Vrai quand Explorer ne doit montrer que la carte : relié à la voiture (un trajet s'enregistre). */
@Composable
fun ecranDeporte(etat: ExplorerEtat): Boolean {
    // Demande du 20 décembre 2026 : dès que le téléphone est relié à la voiture (un trajet s'enregistre), avec ou sans
    // itinéraire, que l'autoradio écoute ou non : la carte seule, le tracé du guidage s'il y en a un, et la flèche.
    val voiture by etat.trajetEnCours.debut.collectAsState()
    return voiture != null
}

/**
 * Rien par-dessus la carte, sauf « recentrer » quand elle ne suit plus la voiture, et la vignette d'un appui long
 * (« Itinéraire jusqu'ici » ou « Ajouter une étape », VignetteAppui.kt).
 */
@Composable
fun EcranDeporte(etat: ExplorerEtat, margeCoins: Dp = 12.dp) {
    val suivi by etat.carte.suivi.collectAsState()
    val appui by etat.guidage.appuiDeporte.collectAsState()
    if (suivi && appui == null) return
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars).padding(start = margeCoins, end = margeCoins, bottom = margeCoins + 12.dp)) {
        appui?.let { a ->
            VignetteAppui(a, onPrendre = etat.guidage::prendsAppui, onAnnuler = etat.guidage::fermeAppui,
                modifier = Modifier.align(Alignment.BottomCenter).padding(end = if (suivi) 0.dp else 68.dp))
        }
        if (!suivi) BoutonCarte("Recentrer la carte sur la voiture", modifier = Modifier.align(Alignment.BottomEnd), taille = 56.dp, onClick = etat.carte::suivre) {
            Picto("crosshairs-gps", Couleurs.texte, 24.dp)
        }
    }
}
