package work.igor.explorer.ecrans.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.explorer.ecrans.etat.AppuiDeporte

/**
 * La vignette d'un appui long sur l'écran déporté : « Itinéraire jusqu'ici » (l'autoradio propose ensuite les
 * itinéraires), ou « Ajouter une étape » quand un itinéraire existe. Un refus s'écrit dessous ; « Annuler » la ferme.
 */
@Composable
fun VignetteAppui(a: AppuiDeporte, onPrendre: () -> Unit, onAnnuler: () -> Unit, modifier: Modifier = Modifier) {
    val forme = RoundedCornerShape(20.dp)
    Column(modifier.widthIn(max = 420.dp).fillMaxWidth().clip(forme).background(Couleurs.carte)
        .border(1.dp, Couleurs.trait, forme).clickable(remember { MutableInteractionSource() }, indication = null) {}.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Picto(if (a.etape) "map-marker-plus" else "directions", Couleurs.accent, 22.dp)
            Spacer(Modifier.padding(start = 10.dp))
            Texte(if (a.etape) "Ajouter une étape ici ?" else "Un itinéraire jusqu'ici ?", Couleurs.texte, 18.sp, poids = FontWeight.Medium)
        }
        a.refus?.let { Spacer(Modifier.height(6.dp)); Texte(it, Couleurs.rouge, 15.sp) }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val bouton = RoundedCornerShape(16.dp)
            Box(Modifier.weight(1f).height(52.dp).clip(bouton).background(Couleurs.carte2).border(1.dp, Couleurs.trait, bouton)
                .clickable(role = Role.Button, onClick = onAnnuler), contentAlignment = Alignment.Center) {
                Texte("Annuler", Couleurs.texte, 17.sp, poids = FontWeight.Medium)
            }
            if (a.refus == null) Box(Modifier.weight(1f).height(52.dp).clip(bouton).background(Couleurs.accent)
                .clickable(role = Role.Button, onClick = onPrendre), contentAlignment = Alignment.Center) {
                Texte(if (a.etape) "Ajouter une étape" else "Itinéraire jusqu'ici", Couleurs.accentEncre, 17.sp, poids = FontWeight.Medium)
            }
        }
    }
}
