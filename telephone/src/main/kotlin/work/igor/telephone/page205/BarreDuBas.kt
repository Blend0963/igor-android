package work.igor.telephone.page205

import work.igor.theme.couleurVivante
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import work.igor.telephone.coeur.plein
import work.igor.theme.CourbeIgor
import work.igor.theme.verre

/*
 * ===== La barre du bas (croquis 205) =====
 * Elle flotte sur la page : la maison (l'accueil), la lampe (les commandes), la grille (« Tout »), le son, et « Demander », qui
 * ouvre le volet d'Igor. Elle n'a ni bande ni fond derrière elle ; quand le volet monte, elle descend et s'efface.
 */

/** Le relief ordinaire d'une pièce du socle. */
internal fun Modifier.relief(rayon: Dp): Modifier = verre(rayon)

@Composable
internal fun BarreDuSocle(b: BarreSocle, courante: String, visible: Boolean, onPage: (String) -> Unit, modifier: Modifier) {
    val part by animateFloatAsState(if (visible) 1f else 0f, tween(400, easing = CourbeIgor), label = "barre")
    if (part <= 0f) return
    Row(
        modifier.graphicsLayer { alpha = part; translationY = (1f - part) * size.height * 1.6f; clip = false; compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha }
            .then(if (LocalForme.current.deplie) Modifier.width(700.u) else Modifier.fillMaxWidth().padding(horizontal = 22.u)).height(108.u).flottant(54.u).padding(start = 13.u, end = 12.u),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(Triple(b.accueil, Traits205.maison, "Accueil"), Triple(b.maison, Traits205.lampe, "Maison"), Triple(PAGE_TOUT, Traits205.grille, "Tout"), Triple(b.son, Traits205.son, "Son")).forEach { (cle, trait, nom) ->
            if (cle != null) Box(
                Modifier.size(78.u, 84.u).semantics { contentDescription = nom; selected = cle == courante }.clickable(role = Role.Tab) { onPage(cle) },
                contentAlignment = Alignment.Center,
            ) { Picto(trait, couleurVivante(if (cle == courante) Tons.clair else Tons.pale), 36.u) }
        }
        Box(Modifier.weight(1f))
        Row(
            Modifier.height(84.u).plein(42.u, Brush.verticalGradient(listOf(Color(0xFFEF4049), Color(0xFFD42630))), Color(0x59E5323B))
                .semantics { contentDescription = "Demander à Igor" }.clickable(role = Role.Button, onClick = b.onDemander).padding(start = 16.u, end = 28.u),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.u),
        ) {
            OeilTrait(44.u, Color.White)
            Text("Demander", style = mots(27, Color.White, FontWeight.Medium), maxLines = 1)
        }
    }
}

/** L'œil d'Igor au trait : un anneau et sa pupille. */
@Composable
fun OeilTrait(taille: Dp, couleur: Color, modifier: Modifier = Modifier) = Canvas(modifier.size(taille)) {
    val u = size.minDimension / 44f
    drawCircle(couleur, radius = 20.25f * u, style = Stroke(3.5f * u))
    drawCircle(couleur, radius = 8f * u)
}
