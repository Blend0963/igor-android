package work.igor.telephone.cards

import work.igor.theme.verreVivant
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.offset
import work.igor.theme.verre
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import work.igor.telephone.Haptics
import work.igor.telephone.coeur.rail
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
    // Croquis 172, planche A : les tuiles sont posées sur le fond, sous l'étiquette de leur famille (pas de cadre autour).
    // Croquis 175 : 10 entre deux tuiles, 10 sous une étiquette, 20 au-dessus de la famille suivante.
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!card.title.isNullOrBlank()) Text(
            card.title!!.uppercase(), style = text.copy(color = IgorColors.pale, fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.98.sp),
        )
        @Composable fun lignes(tuiles: List<TileSpec>) = tuiles.chunked(perLine).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                line.forEach { t -> Tile(t, card.size, env, Modifier.weight(1f)) }
                // A short last line keeps the tiles' size: no stretched tile.
                repeat(perLine - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        // Rangées par famille, comme sur le mur, quand la carte n'a pas son propre titre et mêle plusieurs familles.
        val familles = remember(card) { if (card.title.isNullOrBlank() && card.size != TileSize.Small) work.igor.commun.rangeParFamille(card.tiles) else emptyList() }
        if (familles.isEmpty()) lignes(card.tiles)
        else familles.forEachIndexed { rang, f ->
            Row(Modifier.fillMaxWidth().padding(top = if (rang == 0) 0.dp else 10.dp, bottom = 1.5.dp).height(16.dp), verticalAlignment = Alignment.CenterVertically) {
                MdiIcon(f.famille.icone, IgorColors.sourd, 15.dp)
                Spacer(Modifier.size(8.dp))
                Text(f.famille.titre.uppercase(), style = text.copy(color = IgorColors.pale, fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.98.sp), modifier = Modifier.weight(1f))
                if (f.famille == work.igor.commun.Famille.Lumieres) {
                    val n = f.tuiles.count { t -> t.entity?.let(env.states::get)?.let { tileLook(t, it).on } == true }
                    if (n > 0) Text(if (n == 1) "1 allumée" else "$n allumées", style = text.copy(color = IgorColors.pale, fontSize = 12.5.sp, lineHeight = 16.sp, letterSpacing = 0.5.sp))
                }
            }
            lignes(f.tuiles)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Tile(t: TileSpec, size: TileSize, env: CardEnv, modifier: Modifier = Modifier, fill: Boolean = false, tablette: Boolean = false, echelle: Float = 1f) {
    if (tablette) return TuileCroquis(t, env, modifier.fillMaxHeight(), null, 15.dp * echelle, echelle)
    // Le téléphone (croquis 175, planche A) : la même tuile, de 96 de haut ; la tuile « grande » (84) garde sa hauteur, marges de 12.
    if (!fill && size != TileSize.Small) return TuileCroquis(t, env, modifier, if (size == TileSize.Giant) 96.dp else 84.dp, if (size == TileSize.Giant) 15.dp else 12.dp)
    val view = LocalView.current
    val state = t.entity?.let(env.states::get)
    val look = if (t.alarm) work.igor.commun.TileLook(false, null, if (env.tablet) "sur le téléphone" else "régler") else tileLook(t, state)
    val name = t.name ?: state?.name ?: t.entity ?: ""
    // Croquis 54, choix B (comme le site) : allumée, la tuile se teinte de sa couleur, son bord et son icône la prennent ;
    // les lettres restent claires. Plus de tuile blanche.
    val lit: Color? = tileColour(t, state, look)?.let { Color(it) }
    val ink = IgorColors.texte
    val iconInk = lit ?: IgorColors.pale
    // Croquis 172 : allumée, le détail prend la couleur de la tuile, et une jauge dit sa part quand le détail la donne.
    val sub = if (look.alarm) IgorColors.rouge else lit ?: IgorColors.pale
    val jauge = if (lit != null) work.igor.commun.jaugeDe(look.detail) else null
    // La tablette : la tuile remplit sa case, et ses lettres grandissent avec l'écran.
    val big = if (fill) 1.5f else 1f
    val icon = if (!look.on && t.iconOff != null) t.iconOff else t.icon ?: state?.attributes?.get("icon")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
    val height = when (size) { TileSize.Small -> 52.dp; TileSize.Big -> 84.dp; TileSize.Giant -> 96.dp }
    Box(
        (if (fill) modifier.fillMaxHeight() else modifier.height(height)).verreVivant(16.dp, lit)
            .alpha(if (look.gone) .45f else if (t.entity in env.pending) .85f else 1f)
            .semantics { contentDescription = name; stateDescription = look.detail }
            .combinedClickable(
                interactionSource = null, indication = work.igor.theme.AppuiIgor.Muet, // (Le geste a son propre coup.)
                role = Role.Button,
                onClick = { env.onTap(t) },
                // (La vibration est la nôtre : celle de Compose ferait un second coup.)
                hapticFeedbackEnabled = false,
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
            if (jauge != null && lit != null) Box(
                Modifier.align(Alignment.BottomStart).offset(x = (-12).dp * big, y = 10.dp * big).fillMaxWidth(jauge).height(3.dp)
                    .clip(RoundedCornerShape(2.dp)).background(lit),
            )
        }
    }
}

/**
 * La tuile du croquis 175 (planche A : 96 de haut ; planche B : 118) : rayon 20, le dessin de 24 en haut à gauche, le nom
 * (Barlow 500 de 15) et le détail (12,5) en bas, à [marge] des bords ; la jauge quand le détail donne un pourcentage :
 * un rail en creux de 3, à 1 des bords, rempli à la vraie part de sa largeur. Mêmes gestes que [Tile].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TuileCroquis(t: TileSpec, env: CardEnv, modifier: Modifier, hauteur: Dp?, marge: Dp, echelle: Float = 1f) {
    val view = LocalView.current
    val state = t.entity?.let(env.states::get)
    val look = if (t.alarm) work.igor.commun.TileLook(false, null, if (env.tablet) "sur le téléphone" else "régler") else tileLook(t, state)
    val name = t.name ?: state?.name ?: t.entity ?: ""
    val lit: Color? = tileColour(t, state, look)?.let { Color(it) }
    val sub = if (look.alarm) IgorColors.rouge else lit?.copy(alpha = 0.95f) ?: IgorColors.pale
    val jauge = if (lit != null) work.igor.commun.jaugeDe(look.detail) else null
    val icon = if (!look.on && t.iconOff != null) t.iconOff else t.icon ?: state?.attributes?.get("icon")?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
    val domaine = state?.domain ?: t.entity?.substringBefore('.')
    Box(
        (if (hauteur != null) modifier.height(hauteur) else modifier).verreVivant(20.dp, lit)
            .alpha(if (look.gone) .45f else if (t.entity in env.pending) .85f else 1f)
            .semantics { contentDescription = name; stateDescription = look.detail }
            .combinedClickable(
                interactionSource = null, indication = work.igor.theme.AppuiIgor.Muet, // (Le geste a son propre coup.)
                role = Role.Button,
                onClick = { env.onTap(t) },
                // (La vibration est la nôtre : celle de Compose ferait un second coup.)
                hapticFeedbackEnabled = false,
                onLongClick = { Haptics.long(view); env.onLong(t) },
            ),
    ) {
        // Un volet a son dessin (croquis 175, `.lam`) : un cadre de 24 dont les lames pleines descendent autant qu'il est fermé.
        if (domaine == "cover") Lames(fermeture(state), Modifier.align(Alignment.TopStart).padding(marge))
        else MdiIcon(icon, lit ?: IgorColors.pale, 24.dp * echelle, Modifier.align(Alignment.TopStart).padding(marge))
        if (look.alarm) Box(Modifier.align(Alignment.TopEnd).padding(14.dp).size(8.dp).clip(CircleShape).background(IgorColors.rouge))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = marge, end = marge, bottom = marge + 1.5.dp)) {
            Text(name, style = text.copy(fontSize = 15.sp * echelle, lineHeight = 18.sp * echelle, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            // Une scène n'a pas d'état : le croquis dit ce qu'elle est.
            Text(look.detail.ifBlank { if (domaine == "scene") "scène" else " " }, style = text.copy(color = sub, fontSize = 12.5.sp * echelle, lineHeight = 16.sp * echelle), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // Croquis 176 : « la jauge se remplit » (220 ms) quand la maison donne la nouvelle part.
        val plein = work.igor.theme.valeurGlissante(jauge ?: 0f)
        if (jauge != null && lit != null) Box(Modifier.align(Alignment.BottomStart).padding(1.dp).fillMaxWidth().height(3.dp).rail(0.dp)) {
            Box(Modifier.fillMaxWidth(plein.value.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp)).background(lit))
        }
    }
}

/** La part fermée d'un volet (1 : fermé) : sa position quand il la donne, sinon son état. */
private fun fermeture(s: work.igor.commun.EntityState?): Float {
    val position = (s?.attributes?.get("current_position") as? kotlinx.serialization.json.JsonPrimitive)?.content?.toFloatOrNull()
    return when {
        position != null -> 1f - (position / 100f).coerceIn(0f, 1f)
        s?.state == "open" -> 0f
        else -> 1f
    }
}

/** Le dessin d'un volet (croquis 175, `.lam`) : un cadre de 24 (rayon 5, trait de 2), des lames pleines de 5 tous les 8, sur la [part] fermée. */
@Composable
private fun Lames(part: Float, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier.size(24.dp)) {
        val t = 2.dp.toPx()
        val dedans = androidx.compose.ui.graphics.Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(t, t, size.width - t, size.height - t, androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())))
        }
        clipPath(dedans) {
            val bas = t + (size.height - 2 * t) * part.coerceIn(0f, 1f)
            var y = t
            clipRect(bottom = bas) {
                while (y < bas) { drawRect(IgorColors.pale, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Size(size.width, 5.dp.toPx())); y += 8.dp.toPx() }
            }
        }
        drawRoundRect(IgorColors.sourd, androidx.compose.ui.geometry.Offset(t / 2, t / 2), androidx.compose.ui.geometry.Size(size.width - t, size.height - t),
            androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(t))
    }
}
