package work.igor.telephone

import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import work.igor.theme.verre
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import work.igor.commun.BankCard
import work.igor.commun.Chip
import work.igor.commun.HomeBlock
import work.igor.commun.IGOR_WHITE
import work.igor.commun.Welcome
import work.igor.telephone.cards.AnyCard
import work.igor.telephone.cards.BankView
import work.igor.telephone.cards.CardEnv
import work.igor.telephone.cards.Frame
import work.igor.telephone.cards.SKY
import work.igor.telephone.cards.text
import kotlin.math.roundToInt

/**
 * The home (croquis 53 §6): the date, a greeting, one sentence for the
 * house, the weather and « dedans » side by side, the house's state as chips,
 * then the view's other cards. « Ce qui ne va pas » only when something is.
 */
@Composable
fun HomeHead(w: Welcome, env: CardEnv) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Le mode invité et la sourdine (maison/CarteMaison.kt) : rien tant que l'état n'est pas lu.
        if (!LocalInspectionMode.current) work.igor.telephone.maison.CarteMaison()
        Column {
            // Le bouton de la carte est À CÔTÉ de la date et du bonjour : un long prénom ou une grande police passent à la ligne avant lui.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(w.date, style = text.copy(color = IgorColors.pale, fontSize = 13.sp))
                    Text(w.greeting, style = text.copy(fontSize = 34.sp, fontWeight = FontWeight.Light), modifier = Modifier.padding(top = 2.dp))
                }
                env.onExplorer?.let { BoutonExplorer(it, Modifier.padding(start = 12.dp)) }
            }
            if (w.sentence.isNotBlank()) Text(w.sentence, style = text.copy(fontSize = 17.sp, color = IgorColors.texte), modifier = Modifier.padding(top = 4.dp))
        }
        if (w.alerts.isNotEmpty()) Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x22E2A94A)).border(1.dp, IgorColors.ambre.copy(alpha = .5f), RoundedCornerShape(18.dp)).padding(14.dp),
        ) {
            Text("À regarder", style = text.copy(color = IgorColors.ambre, fontSize = 13.sp), modifier = Modifier.padding(bottom = 4.dp))
            w.alerts.forEach { Text(it, style = text.copy(fontSize = 14.sp), modifier = Modifier.padding(vertical = 2.dp)) }
        }
        if (w.weather != null || w.inside != null) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            w.weather?.let { id ->
                val s = env.states[id]
                val t = (s?.attributes?.get("temperature") as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() }
                val wind = (s?.attributes?.get("wind_speed") as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() }
                val ouvre = env.onMeteo
                Frame("dehors", Modifier.weight(1f).let { m -> if (ouvre != null) m.clickable(role = Role.Button, onClick = ouvre) else m }) {
                    Text(t?.let { "${it.roundToInt()}°" } ?: "—", style = text.copy(fontSize = 30.sp, fontWeight = FontWeight.Light))
                    Text(listOfNotNull(s?.state?.let { SKY[it] ?: it }, wind?.let { "vent ${it.roundToInt()} km/h" }).joinToString(" · "),
                        style = text.copy(color = IgorColors.pale, fontSize = 12.sp), maxLines = 2)
                }
            }
            if (w.inside != null) Frame("dedans", Modifier.weight(1f)) {
                Text(w.inside!!, style = text.copy(fontSize = 30.sp, fontWeight = FontWeight.Light))
                w.insideMore?.let { Text(it, style = text.copy(color = Color(0xFF59D0E0), fontSize = 12.sp)) }
            }
        }
        env.onBourse?.let { ouvre ->
            Frame("bourse", Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = ouvre)) {
                Text("Vos valeurs, leurs courbes et leurs actualités ›", style = text.copy(fontSize = 15.sp))
            }
        }
        if (w.chips.isNotEmpty()) Chips(w.chips, env)
    }
}

/** Explorer (la carte) : un rond en relief de 46, une carte pliée au trait (croquis 182) . */
@Composable
private fun BoutonExplorer(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val trace = androidx.compose.runtime.remember { iconPath("M9 4.500L3.500 6.700V19.500L9 17.300L15 19.500L20.500 17.300V4.500L15 6.700ZM9 4.500V17.300M15 6.700V19.500")!! }
    androidx.compose.foundation.layout.Box(
        modifier.size(46.dp).verre(23.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "Ouvrir Explorer, la carte" },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(22.dp)) {
            scale(size.minDimension / 24f, androidx.compose.ui.geometry.Offset.Zero) {
                drawPath(trace, IgorColors.texte, style = Stroke(IconesTrait.LARGEUR, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun Chips(chips: List<Chip>, env: CardEnv) {
    val view = LocalView.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        chips.forEach { c ->
            val lit = c.on && !c.gone
            val tile = c.tile
            val pending = tile?.entity in env.pending
            Text(
                "${c.label} · ${c.value}",
                style = text.copy(fontSize = 14.sp, color = if (lit) IgorColors.fond else IgorColors.texte, fontWeight = if (lit) FontWeight.Medium else FontWeight.Normal),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(if (lit) Color(IGOR_WHITE) else IgorColors.carte2)
                    .alpha(if (c.gone) .45f else if (pending) .8f else 1f)
                    .semantics { contentDescription = "${c.label}, ${c.value}" }
                    .then(
                        if (tile != null) Modifier.combinedClickable(
                            interactionSource = null, indication = work.igor.theme.AppuiIgor.Muet, // (Le geste a son propre coup.)
                            role = Role.Button,
                            onClick = { env.onTap(tile) },
                            // (La vibration est la nôtre : celle de Compose ferait un second coup.)
                            hapticFeedbackEnabled = false,
                            onLongClick = { Haptics.long(view); env.onLong(tile) },
                        ) else Modifier,
                    )
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            )
        }
    }
}

/** The home's other cards: the bank in one line, « à suivre » grouped, the rest as anywhere. */
@Composable
fun HomeBlocks(w: Welcome, env: CardEnv, width: Dp) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        w.blocks.forEach { b ->
            when (b) {
                is HomeBlock.Of -> if (b.card is BankCard) BankView(b.card as BankCard, env, compact = true) else AnyCard(b.card, env, width)
                is HomeBlock.Agenda -> Frame(b.title ?: "à suivre") {
                    b.lines.forEach { Text(it, style = text.copy(fontSize = 14.sp), modifier = Modifier.padding(vertical = 3.dp)) }
                }
            }
        }
    }
}
