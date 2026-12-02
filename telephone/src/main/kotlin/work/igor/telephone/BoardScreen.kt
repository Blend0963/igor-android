package work.igor.telephone

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import work.igor.commun.Board
import work.igor.commun.Freshness
import work.igor.commun.arrange
import work.igor.telephone.cards.AnyCard
import work.igor.telephone.cards.CardEnv

private val style = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

/** The reading width: a phone's, even on the open Fold; two columns at most (croquis 51). */
val READING = 840.dp
val TWO_COLUMNS = 600.dp

/** What the screen says when the states are not live. Null: live, nothing to say. */
fun freshnessText(f: Freshness): String? = when (f) {
    Freshness.Live -> null
    Freshness.Reading -> "Pas en direct : relu toutes les 30 s."
    Freshness.Lost -> "Le site ne répond pas : états du dernier relevé."
    Freshness.Refused -> "Ce téléphone n'est plus reconnu par le site."
}

/**
 * A board of the site, drawn here: its views as tabs, its columns side by
 * side when the screen allows (the Fold open), one under the other otherwise.
 */
@Composable
fun BoardView(
    board: Board,
    viewPath: String,
    onView: (String) -> Unit,
    env: CardEnv,
    freshness: Freshness,
    notice: String? = null,
    showTabs: Boolean = true,
    bottomBar: (@Composable () -> Unit)? = null,
) {
    val current = board.view(viewPath) ?: board.tabs.firstOrNull() ?: board.views.firstOrNull()
    // The pages a finger slides through: the tabs (a subview, or the tablet's single view, alone).
    val pages = if (showTabs && current != null && board.tabs.any { it.path == current.path }) board.tabs else listOfNotNull(current)
    val start = pages.indexOfFirst { it.path == current?.path }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = start) { pages.size }
    // A tab touched: the pages slide there; a page slid to: the tab follows.
    LaunchedEffect(start) { if (pager.currentPage != start) pager.animateScrollToPage(start) }
    LaunchedEffect(pager, pages) {
        snapshotFlow { pager.settledPage }.collect { p -> pages.getOrNull(p)?.let { if (it.path != current?.path) onView(it.path) } }
    }
    CompositionLocalProvider(LocalIcons provides board.icons) {
        Column(Modifier.fillMaxSize().background(IgorColors.fond).statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = READING).fillMaxWidth().weight(1f)) {
                if (showTabs && board.tabs.size > 1) Tabs(board, pages.getOrNull(pager.targetPage)?.path ?: current?.path, onView)
                val said = notice ?: freshnessText(freshness)
                if (said != null) Text(said, style = style.copy(color = IgorColors.ambre, fontSize = 13.sp), modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth(), key = { pages[it].path }, beyondViewportPageCount = 1) { page ->
                    ViewPage(pages[page], env)
                }
                bottomBar?.invoke()
            }
        }
    }
}

/** One view: its columns side by side when the screen allows (the Fold open), one under the other otherwise. */
@Composable
private fun ViewPage(view: work.igor.commun.View, env: CardEnv) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = min(maxWidth, READING)
        val slots = if (width >= TWO_COLUMNS) 2 else 1
        val columns = arrange(view.columns, slots)
        val cardWidth = (width - 32.dp - 12.dp * (columns.size - 1).coerceAtLeast(0)) / columns.size.coerceAtLeast(1)
        Row(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            columns.forEach { col ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    col.forEach { card -> AnyCard(card, env, cardWidth) }
                }
            }
            if (columns.all { it.isEmpty() }) Text("Cette vue est vide.", style = style.copy(color = IgorColors.pale))
        }
    }
}

@Composable
private fun Tabs(board: Board, current: String?, onView: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp)) {
        board.tabs.forEach { v ->
            val on = v.path == current
            Column(
                Modifier.clip(RoundedCornerShape(10.dp)).semantics { selected = on }
                    .clickable(role = Role.Tab) { onView(v.path) }.padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(v.title, style = style.copy(fontSize = 15.sp, color = if (on) IgorColors.texte else IgorColors.sourd))
                Spacer(Modifier.height(5.dp))
                Box(Modifier.height(2.dp).width(28.dp).background(if (on) IgorColors.rouge else IgorColors.fond))
            }
        }
    }
}

/** The bar at the bottom: the conversation with Igor (croquis 51). */
@Composable
fun AskBar(onAsk: () -> Unit, label: String = "Demander à Igor…") {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(IgorColors.carte)
            .clickable(role = Role.Button, onClick = onAsk).padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Eye(34.dp)
        Spacer(Modifier.size(10.dp))
        Text(label, style = style.copy(color = IgorColors.sourd, fontSize = 15.sp))
    }
}
