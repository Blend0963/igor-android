package work.igor.theme

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** L'air laissé au-dessus d'une zone qui défile : la portée de l'ombre claire d'un relief et de la lueur d'un verre allumé. */
val AIR_DEFILEMENT = 20.dp

/**
 * Un défilement vertical qui ne coupe pas ce qui dépasse de sa première ligne (l'ombre claire d'un relief, la lueur d'une
 * plaque allumée). Un défilement ordinaire rogne net à son bord : l'ombre du haut disparaît et laisse un TRAIT droit
 * au-dessus des cartes. Ici la zone qui défile remonte de [air] et son contenu redescend d'autant : rien ne bouge dans la
 * page, mais l'ombre de la première ligne a la place de se fondre.
 */
@Composable
fun Modifier.defileSansCouper(etat: ScrollState = rememberScrollState(), air: Dp = AIR_DEFILEMENT): Modifier =
    zoneHaussee(air).fonduHautQuand(air) { etat.value > 0 }.verticalScroll(etat).padding(top = air)

/**
 * La même chose pour une liste paresseuse, qui rogne elle aussi à son bord : la zone remonte de [AIR_DEFILEMENT] et le
 * contenu redescend d'autant (`contentPadding`). S'emploie comme `LazyColumn`.
 */
@Composable
fun ListeSansCouper(
    modifier: Modifier = Modifier, state: LazyListState = rememberLazyListState(),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top, content: LazyListScope.() -> Unit,
) = LazyColumn(
    Modifier.zoneHaussee().fonduHautQuand(AIR_DEFILEMENT) { state.canScrollBackward }.then(modifier), state,
    contentPadding = PaddingValues(top = AIR_DEFILEMENT), verticalArrangement = verticalArrangement, content = content,
)

/** La zone remonte de [air] sans rien déplacer autour d'elle (son contenu redescend d'autant, par une marge). */
fun Modifier.zoneHaussee(air: Dp = AIR_DEFILEMENT): Modifier = layout { m, c ->
    val d = air.roundToPx()
    // Une hauteur imposée grandit d'autant, pour que la zone rende exactement la place qu'on lui donne.
    val p = m.measure(if (c.hasBoundedHeight) c.copy(minHeight = if (c.minHeight == c.maxHeight) c.minHeight + d else c.minHeight, maxHeight = c.maxHeight + d) else c)
    layout(p.width, (p.height - d).coerceAtLeast(0)) { p.place(0, -d) }
}

/**
 * Dès que la page a défilé ([defile]), ce qui monte dans l'air du haut s'y efface en fondu au lieu de passer sur ce qui
 * est posé au-dessus (un titre, des onglets). Au repos, rien n'est dessiné en plus : l'ombre de la première ligne reste entière.
 */
fun Modifier.fonduHautQuand(air: Dp, defile: () -> Boolean): Modifier = this
    .graphicsLayer { compositingStrategy = if (defile()) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
    .drawWithContent {
        drawContent()
        if (defile()) {
            val h = air.toPx().coerceAtMost(size.height)
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = 0f, endY = h), size = Size(size.width, h), blendMode = BlendMode.DstIn)
        }
    }

/**
 * Le bas d'une zone qui défile se fond sur [hauteur] au lieu d'être coupé net : ce qui défile s'efface avant la barre
 * posée dessous (« Demander à Igor »), sans arête ni bande de fond.
 */
fun Modifier.fonduBas(hauteur: Dp = 28.dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val h = hauteur.toPx().coerceAtMost(size.height)
        drawRect(
            Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - h, endY = size.height),
            topLeft = Offset(0f, size.height - h), size = Size(size.width, h), blendMode = BlendMode.DstIn,
        )
    }
