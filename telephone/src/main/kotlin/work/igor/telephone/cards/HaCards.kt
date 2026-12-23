package work.igor.telephone.cards

import work.igor.theme.verre
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.EntitiesCard
import work.igor.commun.EntityState
import work.igor.commun.HaTileCard
import work.igor.commun.MarkdownCard
import work.igor.commun.MdKind
import work.igor.commun.RowAct
import work.igor.commun.TileSpec
import work.igor.commun.markdown
import work.igor.commun.rowAct
import work.igor.commun.rowValue
import work.igor.commun.selectCall
import work.igor.commun.selectOptions
import work.igor.commun.textCall
import work.igor.telephone.Haptics
import work.igor.telephone.IgorColors
import work.igor.telephone.MdiIcon

private val small = text.copy(fontSize = 12.sp, color = IgorColors.pale)

/** Markdown as text: titles, bold, lists, web links (opened in the browser, never on the tablet). */
@Composable
fun MarkdownText(source: String, env: CardEnv, size: Int = 14) {
    val blocks = remember(source) { markdown(source) }
    Column {
        blocks.forEach { b ->
            val s = buildAnnotatedString {
                if (b.kind == MdKind.Item) append("•  ")
                b.spans.forEach { sp ->
                    val link = sp.link?.takeIf { !env.tablet && it.startsWith("https://") }
                    if (link != null) pushStringAnnotation("link", link)
                    withStyle(SpanStyle(fontWeight = if (sp.bold || b.kind == MdKind.Heading) FontWeight.SemiBold else null,
                        color = if (sp.link != null) CardColors.acc else androidx.compose.ui.graphics.Color.Unspecified,
                        textDecoration = if (link != null) TextDecoration.Underline else null)) { append(sp.text) }
                    if (link != null) pop()
                }
            }
            val style = text.copy(fontSize = if (b.kind == MdKind.Heading) (size + 3).sp else size.sp)
            @Suppress("DEPRECATION")
            ClickableText(s, style = style, modifier = Modifier.padding(top = if (b.kind == MdKind.Heading) 6.dp else 2.dp)) { at ->
                s.getStringAnnotations("link", at, at).firstOrNull()?.let { env.onLink(it.item) }
            }
        }
    }
}

/** Home Assistant's markdown card. */
@Composable
fun MarkdownView(card: MarkdownCard, env: CardEnv) {
    Frame(card.title) { MarkdownText(card.text, env) }
}

/** A choice among the options a select offers. */
@Composable
private fun OptionsMenu(s: EntityState, open: Boolean, onClose: () -> Unit, env: CardEnv) {
    // Dans la palette d'Igor (coeur/MenuIgor.kt) : sans elle, le menu de Material était blanc sous un texte crème.
    work.igor.telephone.coeur.MenuDeroulantIgor(open, onClose) {
        selectOptions(s).forEach { o ->
            work.igor.telephone.coeur.EntreeMenuIgor(o, null, couleurTexte = if (o == s.state) CardColors.acc else IgorColors.texte) {
                onClose(); selectCall(s, o)?.let(env.onCall)
            }
        }
    }
}

/** A text entity written in place (sent when done). */
@Composable
private fun TextValue(s: EntityState, env: CardEnv, modifier: Modifier = Modifier) {
    var value by remember(s.state) { mutableStateOf(s.state.takeIf { it !in setOf("unknown", "unavailable") } ?: "") }
    BasicTextField(
        value, { value = it.replace("\n", "").take(255) },
        modifier.width(150.dp).verre(8.dp).padding(horizontal = 8.dp, vertical = 6.dp),
        textStyle = text.copy(fontSize = 14.sp), singleLine = true, cursorBrush = SolidColor(CardColors.acc),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { env.onCall(textCall(s, value)) }),
    )
}

/** Home Assistant's « entities »: one line each, switched, pressed, chosen or written in place; the rest opens. */
@Composable
fun EntitiesView(card: EntitiesCard, env: CardEnv) {
    Frame(card.title) {
        card.rows.forEach { r ->
            val s = env.states[r.entity]
            val act = rowAct(s)
            val name = r.name ?: s?.name ?: r.entity
            var menu by remember { mutableStateOf(false) }
            Row(
                Modifier.fillMaxWidth().clickable(interactionSource = null, indication = if (act == RowAct.Toggle || act == RowAct.Press) work.igor.theme.AppuiIgor.Muet else work.igor.theme.AppuiIgor, enabled = s != null && act != RowAct.Text, role = Role.Button) {
                    when (act) {
                        RowAct.Toggle, RowAct.Press -> env.onTap(TileSpec(r.entity, name, r.icon, service = if (s?.domain == "input_button") "input_button.press" else null))
                        RowAct.Choose -> menu = true
                        else -> env.onLong(TileSpec(r.entity, name, r.icon))
                    }
                }.padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (r.icon != null) { MdiIcon(r.icon, IgorColors.pale, 20.dp); Spacer(Modifier.width(10.dp)) }
                Text(name, style = text.copy(fontSize = 14.sp), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (act == RowAct.Text && s != null) TextValue(s, env)
                else Box {
                    Text(rowValue(s) + if (act == RowAct.Choose) " ▾" else "", style = text.copy(fontSize = 14.sp,
                        color = if (s?.state == "on") CardColors.acc else if (act == RowAct.Read) IgorColors.pale else IgorColors.texte), maxLines = 1)
                    if (s != null && act == RowAct.Choose) OptionsMenu(s, menu, { menu = false }, env)
                }
            }
        }
    }
}

/** Home Assistant's tile: a touch acts as a tile of Igor's; its select's options as chips when asked. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HaTileView(card: HaTileCard, env: CardEnv) {
    val s = env.states[card.entity]
    val name = card.name ?: s?.name ?: card.entity
    Frame(null) {
        Row(
            Modifier.fillMaxWidth().clickable(interactionSource = null, indication = if (rowAct(s) in setOf(RowAct.Toggle, RowAct.Press)) work.igor.theme.AppuiIgor.Muet else work.igor.theme.AppuiIgor, enabled = s != null, role = Role.Button) {
                if (rowAct(s) in setOf(RowAct.Toggle, RowAct.Press)) env.onTap(TileSpec(card.entity, name, card.icon)) else env.onLong(TileSpec(card.entity, name, card.icon))
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (card.icon != null) { MdiIcon(card.icon, if (s?.state == "on") IgorColors.ambre else IgorColors.pale, 24.dp); Spacer(Modifier.width(10.dp)) }
            Column(Modifier.weight(1f)) {
                Text(name, style = text.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(rowValue(s), style = small, maxLines = 1)
            }
        }
        if (card.selectOptions && s != null) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            selectOptions(s).forEach { o -> Chip(o, on = o == s.state) { selectCall(s, o)?.let(env.onCall) } }
        }
    }
}
