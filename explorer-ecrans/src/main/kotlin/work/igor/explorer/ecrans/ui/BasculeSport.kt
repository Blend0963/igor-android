package work.igor.explorer.ecrans.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.ModeSport

/**
 * La bascule « Ville | Sport » d'Explorer (croquis 148) : deux moitiés, celle du mode montré allumée. « Sport » est
 * écrit en Barlow Condensed italique, la police du mode ; la couleur glisse d'une moitié à l'autre au rythme de la
 * caméra (ModeSport.DUREE_BASCULE_MS).
 */
@Composable
fun BasculeSport(mode: ModeCarte, onMode: (ModeCarte) -> Unit, modifier: Modifier = Modifier) {
    val forme = RoundedCornerShape(14.dp)
    Row(modifier.height(36.dp).clip(forme).background(Couleurs.carteVoile).border(1.dp, Couleurs.trait, forme)) {
        for (m in ModeCarte.entries) {
            val actif = m == mode
            val fond by animateColorAsState(if (actif) Couleurs.accent else Couleurs.carteVoile, tween(ModeSport.DUREE_BASCULE_MS.toInt() / 2), label = "fond")
            val encre by animateColorAsState(if (actif) Couleurs.accentEncre else Couleurs.pale, tween(ModeSport.DUREE_BASCULE_MS.toInt() / 2), label = "encre")
            Box(
                Modifier.height(36.dp).clip(forme).background(fond)
                    .clickable(role = Role.Tab) { onMode(m) }
                    .semantics { contentDescription = "Carte ${m.nom}"; selected = actif }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                val sport = m == ModeCarte.SPORT
                Text(m.nom, style = TextStyle(
                    fontFamily = if (sport) BarlowSport else Barlow,
                    fontWeight = if (sport) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = if (sport) 16.sp else 14.sp, color = encre, letterSpacing = if (sport) 0.6.sp else 0.sp,
                ))
            }
        }
    }
}

/**
 * Le bandeau de la course contre le fantôme (Igor Sport) : l'écart, l'arrivée du fantôme, « Arrêter ». Tant qu'il est
 * là, il fait avancer la course chaque seconde d'après la dernière position connue.
 */
@Composable
fun BandeauCourse(etat: work.igor.explorer.ecrans.etat.ExplorerEtat, carte: work.igor.explorer.ecrans.carte.Carte, modifier: Modifier = Modifier) {
    val c = etat.course
    val active by c.active.collectAsState()
    val ecart by c.ecart.collectAsState()
    val fin by c.fin.collectAsState()
    if (!active) return
    LaunchedEffect(c) {
        while (true) { c.tic(etat.carte.position.value?.point, carte); kotlinx.coroutines.delay(1000) }
    }
    val forme = RoundedCornerShape(14.dp)
    Row(modifier.clip(forme).background(Couleurs.carteVoile).border(1.dp, Couleurs.trait, forme).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Picto("fantome", Color(0xFF8FD3FF), 22.dp)
        androidx.compose.foundation.layout.Column(Modifier.padding(start = 10.dp).weight(1f, fill = false)) {
            Text(ecart ?: "Course lancée", style = TextStyle(fontFamily = BarlowSport, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Couleurs.texte))
            fin?.let { Text(it, style = TextStyle(fontFamily = Barlow, fontSize = 13.sp, color = Couleurs.pale)) }
        }
        Box(Modifier.padding(start = 12.dp).clip(forme).background(Couleurs.carte2).clickable(role = Role.Button) { c.arrete(carte) }
            .padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text("Arrêter", style = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Couleurs.texte))
        }
    }
}
