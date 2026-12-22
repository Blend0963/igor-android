package work.igor.explorer.ecrans.ui

import work.igor.theme.Teintes
import androidx.compose.ui.graphics.Brush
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
    // Croquis 172 (« f-voile », « f-dlg ») : le voile, puis la question sur un verre opaque ; les deux boutons de même taille.
    Box(Modifier.fillMaxSize().background(Color(0xA808090A))
        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onContinuer), contentAlignment = Alignment.Center) {
        val forme = RoundedCornerShape(28.dp)
        Column(Modifier.padding(22.dp).widthIn(max = 420.dp).fillMaxWidth().clip(forme).background(Brush.verticalGradient(listOf(Color(0xFF2A2C30), Color(0xFF1A1B1D))))
            .border(1.dp, Color.White.copy(alpha = .12f), forme).clickable(remember { MutableInteractionSource() }, indication = null) {}
            .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OeilTrait(28.dp, trait = 2.dp, pupille = 10.dp)
                Spacer(Modifier.padding(start = 12.dp))
                Texte("Arrêter le guidage ?", Couleurs.texte, 23.sp, espacement = (-0.23).sp)
            }
            Spacer(Modifier.height(10.dp))
            Texte("La voix, la notification et l'autoradio s'arrêtent aussi.", Couleurs.pale, 15.sp, hauteurLigne = 21.sp)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val bouton = RoundedCornerShape(27.dp)
                Box(Modifier.weight(1f).height(54.dp).clip(bouton).background(Color.White.copy(alpha = .06f)).border(1.dp, Teintes.lisere, bouton)
                    .clickable(role = Role.Button, onClick = onContinuer), contentAlignment = Alignment.Center) {
                    Texte("Continuer", Couleurs.texte, 16.5.sp, poids = FontWeight.Medium)
                }
                Box(Modifier.weight(1f).height(54.dp).clip(bouton).background(Brush.verticalGradient(RougeArret))
                    .clickable(role = Role.Button, onClick = onArreter), contentAlignment = Alignment.Center) {
                    Texte("Arrêter", Color.White, 16.5.sp, poids = FontWeight.Medium)
                }
            }
        }
    }
}
