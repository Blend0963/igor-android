package work.igor.telephone

import work.igor.theme.fondEcran
import work.igor.theme.verre
import work.igor.commun.TabScroll
import androidx.compose.animation.core.tween
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import work.igor.commun.Board
import work.igor.commun.Freshness
import work.igor.commun.arrange
import work.igor.commun.home
import work.igor.commun.welcomeOf
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import work.igor.telephone.cards.AnyCard
import work.igor.telephone.cards.Tile
import work.igor.commun.Card
import work.igor.commun.TileSize
import work.igor.commun.fillColumns
import work.igor.telephone.cards.CardEnv

private val style = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

/** The reading width: a phone's, even on the open Fold; two columns at most (croquis 51). */
val READING = 840.dp
val TWO_COLUMNS = 600.dp

/** What the screen says when the states are not live. Null: live, nothing to say. */
fun freshnessText(f: Freshness): String? = when (f) {
    Freshness.Live -> null
    Freshness.Reading -> "Pas en direct : relu toutes les 30 s."
    // Pourquoi (le site, ou Home Assistant) : le bandeau de l'application le dit, une fois (horsligne.SuiviMaison).
    Freshness.Lost -> "États du dernier relevé."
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
    /** Another board opened from this one: « ‹ » and its title, back where one was. */
    onBack: (() -> Unit)? = null,
    /** The home's clock (the captures fix it); null: the phone's, read every minute. */
    now: LocalDateTime? = null,
    /** La tablette et l'autoradio : tout l'écran, sans largeur de lecture ; une vue de tuiles seules les étale sur toute la surface. */
    fill: Boolean = false,
    /** La tablette : aucun texte d'erreur ni avis ; un petit point dans un coin quand la maison n'est pas en direct. */
    quiet: Boolean = false,
    /**
     * Les pages de l'application (Santé, Sport), mêlées aux onglets de la maison juste après le premier : on les
     * touche ou on les fait glisser comme les autres.
     */
    extraPages: List<ExtraPage> = emptyList(),
) {
    var ticking by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(now) { while (now == null) { delay(60_000L - System.currentTimeMillis() % 60_000L); ticking = LocalDateTime.now() } }
    val clock = now ?: ticking
    val homePath = remember(board) { board.home()?.path }
    val extras = if (showTabs) extraPages else emptyList()
    val extra = extras.firstOrNull { it.path == viewPath }
    val current = if (extra != null) null else board.view(viewPath) ?: board.tabs.firstOrNull() ?: board.views.firstOrNull()
    val currentPath = extra?.path ?: current?.path
    // The pages a finger slides through: the tabs, the application's pages after the first (a subview, or the
    // tablet's single view, alone).
    val allTabs: List<Onglet> = remember(board, extras.map { it.path }) {
        val maison = board.tabs.map { Onglet.Maison(it) }
        maison.take(1) + extras.map { Onglet.Appli(it) } + maison.drop(1)
    }
    val pages: List<Onglet> = if (showTabs && (extra != null || (current != null && board.tabs.any { it.path == current.path }))) allTabs
        else listOfNotNull(current?.let { Onglet.Maison(it) })
    val start = pages.indexOfFirst { it.path == currentPath }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = start) { pages.size }
    // A tab touched: the pages slide there; a page slid to: the tab follows.
    LaunchedEffect(start) { if (pager.currentPage != start) pager.animateScrollToPage(start) }
    val shownPath by rememberUpdatedState(currentPath)
    LaunchedEffect(pager, pages.map { it.path }) {
        snapshotFlow { pager.settledPage }.collect { p -> pages.getOrNull(p)?.let { if (it.path != shownPath) onView(it.path) } }
    }
    CompositionLocalProvider(LocalIcons provides board.icons) { Box(Modifier.fillMaxSize()) {
        // imePadding : un champ d'une carte (texte d'Home Assistant) touché, la page se raccourcit au-dessus du clavier.
        Column(Modifier.fillMaxSize().background(fondEcran()).statusBarsPadding().navigationBarsPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column((if (fill) Modifier else Modifier.widthIn(max = READING)).fillMaxWidth().weight(1f)) {
                if (onBack != null) Text(
                    "‹  ${board.title}", style = style.copy(fontSize = 20.sp),
                    modifier = Modifier.padding(horizontal = 8.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onBack).padding(horizontal = 8.dp, vertical = 10.dp),
                )
                if (showTabs && allTabs.size > 1) Tabs(board, allTabs, pages.getOrNull(pager.targetPage)?.path ?: currentPath, onView)
                val said = if (quiet) null else notice ?: freshnessText(freshness)
                if (said != null) Text(said, style = style.copy(color = IgorColors.ambre, fontSize = 13.sp), modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth(), key = { pages[it].path }, beyondViewportPageCount = 1) { page ->
                    androidx.compose.runtime.CompositionLocalProvider(work.igor.telephone.cards.LocalCardsShown provides (page == pager.currentPage)) {
                        when (val o = pages[page]) {
                            is Onglet.Maison -> ViewPage(o.view, env, o.path == homePath, clock, fill)
                            is Onglet.Appli -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { o.page.content(page == pager.currentPage) }
                        }
                    }
                }
                bottomBar?.invoke()
            }
        }
        if (quiet && freshness != Freshness.Live) NotLiveDot()
        // La tablette : « Éteindre l'écran » est dans sa barre du bas (BarreTablette), plus posé sur les tuiles.
    } }
}

/** Le point de la tablette : discret, en haut à gauche (le coin de droite garde la sortie), sans texte. */
@Composable
private fun NotLiveDot() {
    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        Box(
            Modifier.align(Alignment.TopStart).padding(5.dp).size(7.dp).clip(RoundedCornerShape(50))
                .background(IgorColors.sourd).semantics { contentDescription = "Pas en direct" },
        )
    }
}

/** One view: its columns side by side when the screen allows (the Fold open), one under the other otherwise. */
@Composable
private fun ViewPage(view: work.igor.commun.View, env: CardEnv, home: Boolean, now: LocalDateTime, fill: Boolean = false) {
    val cards = view.columns.flatten()
    if (fill && cards.isNotEmpty() && cards.all { it is Card.Tiles }) return FilledTiles(cards.filterIsInstance<Card.Tiles>(), env)
    if (home) return HomeView(view, env, now, fill)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = if (fill) maxWidth else min(maxWidth, READING)
        val slots = if (fill && width >= 960.dp) 3 else if (width >= TWO_COLUMNS) 2 else 1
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

/** The home (see [work.igor.commun.home] for the rule): the welcome beside its cards when the screen allows, under it otherwise. */
@Composable
private fun HomeView(view: work.igor.commun.View, env: CardEnv, now: LocalDateTime, fill: Boolean = false) {
    val w = remember(view, env.states, env.watched, now) { welcomeOf(view, env.states, env.watched, now) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = if (fill) maxWidth else min(maxWidth, READING)
        val scroll = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)
        if (width >= TWO_COLUMNS) {
            val half = (width - 44.dp) / 2
            Row(scroll, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) { HomeHead(w, env) }
                Column(Modifier.weight(1f)) { HomeBlocks(w, env, half) }
            }
        } else Column(scroll, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HomeHead(w, env)
            HomeBlocks(w, env, width - 32.dp)
        }
    }
}

/**
 * La tablette (et l'autoradio) : toutes les tuiles de la vue, sans cadre ni
 * titre, partagent l'écran entier en cases de même taille ; rien d'autre.
 */
@Composable
private fun FilledTiles(cards: List<Card.Tiles>, env: CardEnv) {
    val tiles = cards.flatMap { c -> c.tiles.map { it to c.size } }
    BoxWithConstraints(Modifier.fillMaxSize().padding(10.dp)) {
        val perLine = fillColumns(tiles.size, maxWidth.value, maxHeight.value)
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            tiles.chunked(perLine).forEach { line ->
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    line.forEach { (t, size) -> Tile(t, if (size == TileSize.Small) TileSize.Big else size, env, Modifier.weight(1f), fill = true) }
                    repeat(perLine - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * La rangée d'onglets : quand elle dépasse l'écran, elle défile pour que
 * l'onglet choisi soit entièrement visible (toucher, glisser d'une page à
 * l'autre, ouverture), un peu de marge pour deviner le suivant ; d'un coup à
 * l'ouverture, en glissant ensuite (voir [work.igor.commun.TabScroll]).
 */
@Composable
private fun Tabs(board: Board, tabs: List<Onglet>, current: String?, onView: (String) -> Unit) {
    val scroll = rememberScrollState()
    // Où est chaque onglet dans le contenu de la rangée (pixels, indépendant du défilement), et la largeur visible.
    val placed = remember(board) { mutableStateMapOf<String, Pair<Int, Int>>() }
    var viewport by remember { mutableIntStateOf(0) }
    var first by remember(board) { mutableStateOf(true) }
    val margin = with(LocalDensity.current) { 24.dp.roundToPx() }
    val pad = with(LocalDensity.current) { 10.dp.roundToPx() }
    val at = current?.let { placed[it] }
    LaunchedEffect(current, at, viewport, scroll.maxValue) {
        val (from, to) = at ?: return@LaunchedEffect
        if (viewport == 0) return@LaunchedEffect
        val target = TabScroll.target(scroll.value, viewport, scroll.maxValue, from, to, margin)
        if (target != scroll.value) { if (first) scroll.scrollTo(target) else scroll.animateScrollTo(target, tween(280)) }
        first = false
    }
    Row(
        Modifier.fillMaxWidth().onSizeChanged { viewport = it.width }.horizontalScroll(scroll).padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        tabs.forEach { v ->
            val on = v.path == current
            Column(
                Modifier
                    // Sa place dans la rangée, marge comprise (le défilement ne la change pas).
                    .onPlaced { c ->
                        val x = c.positionInParent().x.toInt() + pad
                        if (placed[v.path] != x to x + c.size.width) placed[v.path] = x to x + c.size.width
                    }
                    .clip(RoundedCornerShape(10.dp)).semantics { selected = on }
                    .clickable(role = Role.Tab) { onView(v.path) }.padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(v.title, style = style.copy(fontSize = 15.sp, color = if (on) IgorColors.texte else IgorColors.sourd))
                Spacer(Modifier.height(5.dp))
                Box(Modifier.height(2.dp).width(28.dp).background(if (on) IgorColors.rouge else androidx.compose.ui.graphics.Color.Transparent))
            }
        }
    }
}

/**
 * Une page de l'application parmi les onglets de la maison : son chemin (qui ne ressemble à aucune vue, « igor:… »),
 * son nom, et son contenu, qui sait s'il est la page regardée.
 */
data class ExtraPage(val path: String, val title: String, val content: @Composable (visible: Boolean) -> Unit)

/** Un onglet de la rangée : une vue de la maison, ou une page de l'application. */
private sealed interface Onglet {
    val path: String
    val title: String
    data class Maison(val view: work.igor.commun.View) : Onglet { override val path get() = view.path; override val title get() = view.title }
    data class Appli(val page: ExtraPage) : Onglet { override val path get() = page.path; override val title get() = page.title }
}

/** The bar at the bottom: the conversation with Igor (croquis 51). */
@Composable
fun AskBar(onAsk: () -> Unit, label: String = "Demander à Igor…") {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().height(54.dp).verre(27.dp)
            .clickable(role = Role.Button, onClick = onAsk).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EyePlein(42.dp)
        Spacer(Modifier.size(12.dp))
        Text(label, style = style.copy(color = IgorColors.pale, fontSize = 15.sp), modifier = Modifier.weight(1f))
        // Croquis 172 : le micro dit que la barre écoute dès qu'on la touche (le micro du téléphone).
        MdiIcon("microphone", IgorColors.pale, 20.dp, Modifier.padding(end = 10.dp))
    }
}

/** Les chemins des onglets de la montre : aucune vue de la maison n'a de « : » dans son chemin. */
const val ONGLET_SANTE = "igor:sante"
const val ONGLET_SPORT = "igor:sport"
