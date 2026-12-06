package work.igor.explorer.ecrans.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * « Arrêter le guidage ? » : ce que Retour demande pendant le guidage, au lieu de quitter sans rien dire. Un voile sur la
 * carte (le toucher, c'est continuer), la question, « Continuer » et « Arrêter » (comme le bouton rouge du guidage).
 */
@Composable
fun ConfirmeArret(onContinuer: () -> Unit, onArreter: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .55f))
        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onContinuer), contentAlignment = Alignment.Center) {
        val forme = RoundedCornerShape(20.dp)
        Column(Modifier.padding(24.dp).widthIn(max = 420.dp).fillMaxWidth().clip(forme).background(Couleurs.carte)
            .border(1.dp, Couleurs.trait, forme).clickable(remember { MutableInteractionSource() }, indication = null) {}.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Oeil(22.dp)
                Spacer(Modifier.padding(start = 10.dp))
                Texte("Arrêter le guidage ?", Couleurs.texte, 20.sp, poids = FontWeight.Medium)
            }
            Spacer(Modifier.height(8.dp))
            Texte("La voix, la notification et l'autoradio s'arrêtent aussi.", Couleurs.pale, 15.sp)
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val bouton = RoundedCornerShape(16.dp)
                Box(Modifier.weight(1f).height(52.dp).clip(bouton).background(Couleurs.carte2).border(1.dp, Couleurs.trait, bouton)
                    .clickable(role = Role.Button, onClick = onContinuer), contentAlignment = Alignment.Center) {
                    Texte("Continuer", Couleurs.texte, 17.sp, poids = FontWeight.Medium)
                }
                Box(Modifier.weight(1f).height(52.dp).clip(bouton).background(Couleurs.teinte(Couleurs.rouge, 0.25f))
                    .border(1.dp, Couleurs.rouge.copy(alpha = .6f), bouton).clickable(role = Role.Button, onClick = onArreter), contentAlignment = Alignment.Center) {
                    Texte("Arrêter", Couleurs.rouge, 17.sp, poids = FontWeight.Medium)
                }
            }
        }
    }
}
