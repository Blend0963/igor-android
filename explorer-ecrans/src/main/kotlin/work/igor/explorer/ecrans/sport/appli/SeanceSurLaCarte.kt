package work.igor.explorer.ecrans.sport.appli

import work.igor.explorer.ecrans.sport.*

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.sport.Bornes
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.sport.Carre
import work.igor.explorer.ecrans.sport.EtatCarteSport
import work.igor.explorer.ecrans.sport.LignePortion
import work.igor.explorer.ecrans.sport.ProfilRelie
import work.igor.explorer.ecrans.sport.Segments
import work.igor.explorer.ecrans.sport.Triangle
import work.igor.explorer.ecrans.ui.BoutonCarte
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Texte

/*
 * La séance sur la même carte (croquis 164, planche C) : plus d'écran à part. La carte d'Igor Sport montre le tracé, ses
 * bornes et la portion choisie ; la fiche porte les portions ; les boutons de la carte, le satellite, la 3D, le
 * recadrage et la relecture (▶). La logique est dans MoteurAppliSport et DessinSeance (essayés) ; ici, l'écran seul.
 */

/**
 * Ce qui tient la carte à jour pendant qu'une séance est ouverte : les bornes selon le zoom (5 km de loin, 1 km de près),
 * la portion touchée, et la relecture qui avance à chaque image de l'écran (la caméra suit).
 */
@Composable
internal fun SuiviSeanceSurCarte(explorer: ExplorerEtat, moteur: MoteurAppliSport, e: EtatCarteSport) {
    val camera by explorer.carte.camera.collectAsState()
    val pas = Bornes.pasSelonZoom(camera?.zoom)
    LaunchedEffect(e, pas, e.options) { moteur.redessine(camera?.zoom) }
    // Toucher une borne ou la carte ailleurs (le reste des touches va à la carte Sport, comme avant).
    LaunchedEffect(e) { explorer.touches.collect { t -> moteur.touche(t) } }
    // La relecture avance avec les images de l'écran.
    LaunchedEffect(e, e.survolActif, e.survolPause) {
        if (!e.survolActif || e.survolPause) return@LaunchedEffect
        var avant = withFrameMillis { it }
        while (e.survolActif && !e.survolPause) {
            withFrameMillis { t -> moteur.avanceRelecture(t - avant); avant = t }
        }
    }
}

/**
 * L'attribution des données d'OpenStreetMap (sentiers, pistes, départs : licence ODbL), due sur la carte d'Igor Sport :
 * les attributions de Mapbox sont masquées par choix, celle-ci reste visible.
 */
@Composable
internal fun AttributionOsm(modifier: Modifier = Modifier) {
    TexteCourant("© OpenStreetMap", TeintesAppli.pale, 10.sp,
        modifier.clip(RoundedCornerShape(6.dp)).background(TenueSport.flottant).padding(horizontal = 6.dp, vertical = 1.dp), lignes = 1)
}
