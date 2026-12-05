package work.igor.telephone.cards

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.Card
import work.igor.commun.TileSize
import work.igor.commun.TileSpec
import work.igor.commun.tileLook
import work.igor.commun.tileColour
import work.igor.telephone.Haptics
import work.igor.telephone.IgorColors
import work.igor.telephone.MdiIcon

/**
 * Tiles: lit, a tile takes its thing's colour (a lamp's own, a fan's Igor
 * white); a touch vibrates and changes at once; a long press vibrates again
 * and opens the options. Wider (the Fold open), more per line, never stretched.
 */
@Composable
fun TilesCard(card: Card.Tiles, env: CardEnv, width: Dp) {
    val min = if (card.size == TileSize.Small) 150.dp else 104.dp
    val perLine = maxOf(card.columns, ((width - 28.dp) / min).toInt()).coerceIn(1, if (card.size == TileSize.Small) 3 else 5)
    Frame(card.title) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            card.tiles.chunked(perLine).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.forEach { t -> Tile(t, card.size, env, Modifier.weight(1f)) }
                    // A short last line keeps the tiles' size: no stretched tile.
                    repeat(perLine - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Tile(t: TileSpec, size: TileSize, env: CardEnv, modifier: Modifier = Modifier, fill: Boolean = false) {
    val view = LocalView.current
    val state = t.entity?.let(env.states::get)
    val look = if (t.alarm) work.igor.commun.TileLook(false, null, if (env.tablet) "sur le téléphone" else "régler") else tileLook(t, state)
    val name = t.name ?: state?.name ?: t.entity ?: ""
    // Croquis 54, choix B (comme le site) : allumée, la tuile se teinte de sa couleur, son bord et son icône la prennent ;
    // les lettres restent claires. Plus de tuile blanche.
    val lit: Color? = tileColour(t, state, look)?.let { Color(it) }
    val bg = if (lit != null) lerp(IgorColors.carte2, lit, .17f) else IgorColors.carte2
    val edge = lit?.copy(alpha = .65f) ?: IgorColors.trait
    val ink = IgorColors.texte
    val iconInk = lit ?: IgorColors.pale
    val sub = if (look.alarm) IgorColors.rouge else IgorColors.pale
    // La tablette : la tuile remplit sa case, et ses lettres grandissent avec l'écran.
    val big = if (fill) 1.5f else 1f
    val icon = if (!look.on && t.iconOff != null) t.iconOff else t.icon ?: state?.attributes?.get("icon")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
    val height = when (size) { TileSize.Small -> 52.dp; TileSize.Big -> 84.dp; TileSize.Giant -> 96.dp }
    Box(
        (if (fill) modifier.fillMaxHeight() else modifier.height(height)).clip(RoundedCornerShape(16.dp)).background(bg)
            .border(1.dp, edge, RoundedCornerShape(16.dp))
            .alpha(if (look.gone) .45f else if (t.entity in env.pending) .85f else 1f)
            .semantics { contentDescription = name; stateDescription = look.detail }
            .combinedClickable(
                role = Role.Button,
                onClick = { Haptics.touch(view); env.onTap(t) },
                onLongClick = { Haptics.long(view); env.onLong(t) },
            )
            .padding(horizontal = 12.dp * big, vertical = 10.dp * big),
    ) {
        if (size == TileSize.Small) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.align(Alignment.CenterStart)) {
                MdiIcon(icon, iconInk, 20.dp * big)
                Spacer(Modifier.size(10.dp))
                Column {
                    Text(name, style = text.copy(color = ink, fontSize = 14.sp * big, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (look.detail.isNotBlank()) Text(look.detail, style = text.copy(color = sub, fontSize = 12.sp * big), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            MdiIcon(icon, iconInk, 22.dp * big, Modifier.align(Alignment.TopStart))
            if (look.alarm) Box(Modifier.align(Alignment.TopEnd).size(8.dp).clip(CircleShape).background(IgorColors.rouge))
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
                Text(name, style = text.copy(color = ink, fontSize = 14.sp * big, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(look.detail.ifBlank { " " }, style = text.copy(color = sub, fontSize = 12.sp * big), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
            }
        }
    }
}
