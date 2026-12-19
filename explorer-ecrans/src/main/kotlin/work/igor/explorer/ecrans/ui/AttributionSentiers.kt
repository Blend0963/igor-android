package work.igor.explorer.ecrans.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.SentiersWaymarked
import work.igor.explorer.ecrans.etat.ExplorerEtat

/**
 * L'attribution d'OpenStreetMap pour les sentiers et les pistes d'igor-geo (calques Sentiers, Pistes) : la carte ne montre pas les attributions de Mapbox (choix de l'utilisateur), celle-ci est due.
 */
@Composable
fun AttributionSentiers(etat: ExplorerEtat, modifier: Modifier = Modifier) {
    val r by etat.carte.reglages.collectAsState()
    if (!SentiersWaymarked.attribution(work.igor.commun.explorer.ModeSport.calquesMontres(r))) return
    Texte(
        SentiersWaymarked.ATTRIBUTION, Couleurs.pale, 10.sp,
        modifier.clip(RoundedCornerShape(6.dp)).background(Couleurs.fond.copy(alpha = 0.7f)).padding(horizontal = 6.dp, vertical = 2.dp),
        lignes = 1,
    )
}
