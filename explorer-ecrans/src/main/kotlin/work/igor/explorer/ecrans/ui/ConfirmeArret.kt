package work.igor.explorer.ecrans.ui

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.layout
import work.igor.theme.verre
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
    Box(Modifier.fillMaxSize().background(Color(0xA8090909))
        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onContinuer), contentAlignment = Alignment.TopCenter) {
        val forme = RoundedCornerShape(28.dp)
        // Croquis 175 (« f-dlg ») : le haut de la boîte à 338 sur 892, à proportion de l'écran, sans jamais en sortir.
        Column(Modifier.layout { m, c ->
            val p = m.measure(c.copy(minHeight = 0))
            layout(p.width, c.maxHeight) { p.place(0, minOf(c.maxHeight * 338 / 892 - 22.dp.roundToPx(), c.maxHeight - p.height).coerceAtLeast(0)) }
        }.padding(22.dp).widthIn(max = 420.dp).fillMaxWidth()
            // « 0 40px 70px -20px #000 » : l'ombre sous la boîte (opaque : rien à découper), sans flou.
            .drawBehind { ombreEnDegrades(Color.Black, 40.dp.toPx(), 70.dp.toPx(), -20.dp.toPx(), 28.dp.toPx()) }.clip(forme).background(Brush.verticalGradient(listOf(work.igor.theme.Teintes.feuilleHaut, work.igor.theme.Teintes.feuilleBas)))
            .border(1.dp, Color.White.copy(alpha = .12f), forme).drawBehind { refletDuHaut(forme, Color.White.copy(alpha = .08f), 1.dp.toPx()) }.clickable(remember { MutableInteractionSource() }, indication = null) {}
            .padding(start = 23.dp, end = 23.dp, top = 23.dp, bottom = 21.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OeilTrait(28.dp, trait = 2.dp, pupille = 10.dp)
                Spacer(Modifier.padding(start = 12.dp))
                Texte("Arrêter le guidage ?", Couleurs.texte, 23.sp, espacement = (-0.23).sp, hauteurLigne = 27.sp)
            }
            Spacer(Modifier.height(10.dp))
            Texte("La voix, la notification et l'autoradio s'arrêtent aussi.", Couleurs.pale, 15.sp, hauteurLigne = 21.sp)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f).height(54.dp).verre(27.dp)
                    .clickable(role = Role.Button, onClick = onContinuer), contentAlignment = Alignment.Center) {
                    Texte("Continuer", Couleurs.texte, 16.sp, poids = FontWeight.Medium)
                }
                Box(Modifier.weight(1f).height(54.dp).rougePlein(RoundedCornerShape(27.dp))
                    .clickable(role = Role.Button, onClick = onArreter), contentAlignment = Alignment.Center) {
                    Texte("Arrêter", Color.White, 16.sp, poids = FontWeight.Medium)
                }
            }
        }
    }
}
