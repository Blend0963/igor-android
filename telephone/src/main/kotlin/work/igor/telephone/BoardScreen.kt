package work.igor.telephone

import work.igor.theme.placeDuTrait
import work.igor.theme.traitGlissant
import work.igor.theme.defileSansCouper
import work.igor.theme.fonduBas
import work.igor.theme.fondIgor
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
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
    /**
     * La tenue de la tablette (croquis 172, planche B) : les onglets à gauche et l'heure à droite, les tuiles en grille
     * de quatre à gauche (la feuille d'options s'ouvre à leur droite, voir [OptionsACote]). L'autoradio ne la prend pas.
     */
    tablette: Boolean = false,
    /** Une capture : les pages figées à mi-glissement, de cette part de la largeur (0 : la page choisie seule). */
    glissement: Float = 0f,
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
    val pager = rememberPagerState(initialPage = start, initialPageOffsetFraction = glissement) { pages.size }
    // A tab touched: the pages slide there; a page slid to: the tab follows.
    LaunchedEffect(start) { if (pager.currentPage != start) pager.animateScrollToPage(start) }
    val shownPath by rememberUpdatedState(currentPath)
    LaunchedEffect(pager, pages.map { it.path }) {
        snapshotFlow { pager.settledPage }.collect { p -> pages.getOrNull(p)?.let { if (it.path != shownPath) onView(it.path) } }
    }
    CompositionLocalProvider(LocalIcons provides board.icons) { Box(Modifier.fillMaxSize()) {
        // imePadding : un champ d'une carte (texte d'Home Assistant) touché, la page se raccourcit au-dessus du clavier.
        Column(Modifier.fillMaxSize().fondIgor().margeHaut().margeBas().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column((if (fill) Modifier else Modifier.widthIn(max = READING)).fillMaxWidth().weight(1f)) {
                if (onBack != null) Text(
                    "‹  ${board.title}", style = style.copy(fontSize = 20.sp),
                    modifier = Modifier.padding(horizontal = 8.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onBack).padding(horizontal = 8.dp, vertical = 10.dp),
                )
                if (tablette) {
                    // Croquis 172, planche B : 30 au-dessus, les onglets à gauche, l'heure à droite (elle ne se touche pas). La rangée
                    // fait 36 de haut sur le croquis ; les onglets débordent de 5 au-dessus et au-dessous pour garder 48 de cible.
                    Spacer(Modifier.height(if (onBack != null) 0.dp else 25.dp))
                    Row(Modifier.fillMaxWidth().height(48.5.dp), verticalAlignment = Alignment.Top) {
                        Box(Modifier.weight(1f)) {
                            if (showTabs && allTabs.size > 1) Tabs(board, allTabs, pages.getOrNull(pager.targetPage)?.path ?: currentPath, onView, tablette = true)
                        }
                        Text(JourTablette.heure(clock), maxLines = 1, modifier = Modifier.padding(start = 16.dp, top = 5.dp, end = 28.dp),
                            style = TextStyle(fontFamily = work.igor.theme.Lettres.rubik, color = IgorColors.texte, fontSize = 30.sp, lineHeight = 36.sp,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Light, letterSpacing = (-0.6).sp))
                    }
                } else if (showTabs && allTabs.size > 1) Tabs(board, allTabs, pages.getOrNull(pager.targetPage)?.path ?: currentPath, onView)
                val said = if (quiet) null else notice ?: freshnessText(freshness)
                if (said != null) Text(said, style = style.copy(color = IgorColors.ambre, fontSize = 13.sp), modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                // Avec une barre posée dessous (« Demander à Igor »), ce qui défile se fond avant elle : aucune arête entre les deux.
                HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth().then(if (bottomBar != null) Modifier.fonduBas() else Modifier), key = { pages[it].path }, beyondViewportPageCount = 1) { page ->
                    androidx.compose.runtime.CompositionLocalProvider(work.igor.telephone.cards.LocalCardsShown provides (page == pager.currentPage)) {
                        when (val o = pages[page]) {
                            is Onglet.Maison -> ViewPage(o.view, env, o.path == homePath, clock, fill, tablette)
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
    Box(Modifier.fillMaxSize().margeHaut()) {
        Box(
            Modifier.align(Alignment.TopStart).padding(5.dp).size(7.dp).clip(RoundedCornerShape(50))
                .background(IgorColors.sourd).semantics { contentDescription = "Pas en direct" },
        )
    }
}

/** One view: its columns side by side when the screen allows (the Fold open), one under the other otherwise. */
@Composable
private fun ViewPage(view: work.igor.commun.View, env: CardEnv, home: Boolean, now: LocalDateTime, fill: Boolean = false, tablette: Boolean = false) {
    val cards = view.columns.flatten()
    if (tablette && cards.isNotEmpty() && cards.all { it is Card.Tiles }) return GrilleTablette(cards.filterIsInstance<Card.Tiles>(), env)
    if (fill && cards.isNotEmpty() && cards.all { it is Card.Tiles }) return FilledTiles(cards.filterIsInstance<Card.Tiles>(), env)
    if (home) return HomeView(view, env, now, fill)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = if (fill) maxWidth else min(maxWidth, READING)
        val slots = if (fill && width >= 960.dp) 3 else if (width >= TWO_COLUMNS) 2 else 1
        val columns = arrange(view.columns, slots)
        // Croquis 175, planche A : sur le téléphone, 20 de marge de chaque côté.
        val marge = if (slots == 1 && !fill) 20.dp else 16.dp
        val cardWidth = (width - marge * 2 - 12.dp * (columns.size - 1).coerceAtLeast(0)) / columns.size.coerceAtLeast(1)
        Row(
            Modifier.fillMaxSize().defileSansCouper().padding(horizontal = marge, vertical = 8.dp),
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
        val scroll = Modifier.fillMaxSize().defileSansCouper().padding(horizontal = 16.dp, vertical = 8.dp)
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
 * La tablette (croquis 172, planche B) : toutes les tuiles de la vue, sans titre ni étiquette de famille, en grille de
 * quatre à gauche, à la taille du croquis. La partie droite reste à la feuille d'options, qui ne couvre donc aucune
 * tuile ; trop nombreuses pour l'écran, les tuiles défilent.
 */
@Composable
private fun GrilleTablette(cards: List<Card.Tiles>, env: CardEnv) {
    val tiles = cards.flatMap { it.tiles }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val p = work.igor.commun.TableauTablette.partage(maxWidth.value)
        val ecart = work.igor.commun.TableauTablette.ECART.dp
        Column(
            Modifier.defileSansCouper().padding(start = work.igor.commun.TableauTablette.MARGE.dp, top = 22.5.dp, bottom = 12.dp).width(p.grille.dp),
            verticalArrangement = Arrangement.spacedBy(ecart),
        ) {
            tiles.chunked(p.colonnes).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(ecart)) {
                    line.forEach { t -> Tile(t, TileSize.Big, env, Modifier.weight(1f), tablette = true) }
                    repeat(p.colonnes - line.size) { Spacer(Modifier.weight(1f)) }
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
private fun Tabs(board: Board, tabs: List<Onglet>, current: String?, onView: (String) -> Unit, tablette: Boolean = false) {
    val scroll = rememberScrollState()
    // Où est chaque onglet dans le contenu de la rangée (pixels, indépendant du défilement), et la largeur visible.
    val placed = remember(board) { mutableStateMapOf<String, Pair<Int, Int>>() }
    var viewport by remember { mutableIntStateOf(0) }
    var first by remember(board) { mutableStateOf(true) }
    val margin = with(LocalDensity.current) { 24.dp.roundToPx() }
    // La tablette (croquis 172, planche B) : le premier mot à 28 du bord, 26 entre deux mots, le trait rouge de la largeur du mot.
    val bord = if (tablette) 15.dp else 10.dp
    val pad = with(LocalDensity.current) { bord.roundToPx() }
    val at = current?.let { placed[it] }
    LaunchedEffect(current, at, viewport, scroll.maxValue) {
        val (from, to) = at ?: return@LaunchedEffect
        if (viewport == 0) return@LaunchedEffect
        val target = TabScroll.target(scroll.value, viewport, scroll.maxValue, from, to, margin)
        if (target != scroll.value) { if (first) scroll.scrollTo(target) else scroll.animateScrollTo(target, tween(280)) }
        first = false
    }
    // Croquis 176 : le trait rouge glisse d'un onglet à l'autre et prend la largeur du mot, au lieu de sauter.
    val traits = remember(board) { work.igor.theme.PlacesTrait() }
    Row(
        Modifier.fillMaxWidth().onSizeChanged { viewport = it.width }.horizontalScroll(scroll).padding(horizontal = bord)
            .traitGlissant(traits, tabs.map { it.path }, current, IgorColors.rouge),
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
                    .clickable(role = Role.Tab) { onView(v.path) }
                    .then(if (tablette) Modifier.padding(start = 13.dp, end = 13.dp, top = 14.dp, bottom = 6.9.dp).width(androidx.compose.foundation.layout.IntrinsicSize.Max) else Modifier.padding(start = 10.dp, end = 10.dp, top = 16.dp, bottom = 5.dp).width(androidx.compose.foundation.layout.IntrinsicSize.Max)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (tablette) {
                    Text(v.title, maxLines = 1, style = style.copy(fontSize = 15.sp, lineHeight = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, color = if (on) IgorColors.texte else IgorColors.pale))
                    // (Croquis 175, planche B : le trait de 3, son haut à 64 de l'écran.)
                    Spacer(Modifier.height(6.6.dp))
                    Box(Modifier.height(3.dp).fillMaxWidth().placeDuTrait(traits, v.path))
                } else {
                    // Croquis 175, planche A : Barlow 500 de 15, pâle quand il n'est pas choisi ; le trait rouge a la largeur du mot,
                    // 2,5 de haut, arrondi, à 6,5 sous le mot.
                    Text(v.title, maxLines = 1, style = style.copy(fontSize = 15.sp, lineHeight = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, color = if (on) IgorColors.texte else IgorColors.pale))
                    Spacer(Modifier.height(6.5.dp))
                    Box(Modifier.height(2.5.dp).fillMaxWidth().placeDuTrait(traits, v.path))
                }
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
    // Croquis 175, planche A (`.saisie`) : 58 de haut, à 14 des bords et 16 du bas.
    PiluleDemander(onAsk, label, Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 16.dp).fillMaxWidth())
}

/** La pilule « Demander à Igor » : l'œil à 9 du bord, le micro de 22 à 21 ; tout se touche. */
@Composable
private fun PiluleDemander(onAsk: () -> Unit, label: String, modifier: Modifier) = Row(
    modifier.height(58.dp).verre(29.dp).clickable(role = Role.Button, onClick = onAsk).padding(start = 9.dp, end = 21.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    EyePlein(42.dp)
    Spacer(Modifier.size(12.dp))
    Text(label, style = style.copy(color = IgorColors.pale, fontSize = 16.sp), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    // Croquis 172 : le micro dit que la barre écoute dès qu'on la touche (le micro du téléphone).
    MdiIcon("microphone", IgorColors.pale, 22.dp)
}

/**
 * La barre du bas du tableau, tout entière (croquis 181) : la pilule « Demander à Igor », qui s'arrête avant ses voisins et
 * garde son micro, puis « Téléphone » sur l'autoradio ([onTelephone]), puis les réglages, un bouton rond à part de la même
 * hauteur. Les pièces sont CÔTE À CÔTE, jamais l'une sur l'autre : c'est la pilule qui cède la place. Sur un écran étroit ou
 * avec une grande police, « Téléphone » se réduit à son icône.
 */
@Composable
fun BarreDuTableau(
    onAsk: () -> Unit, onReglages: () -> Unit, onTelephone: (() -> Unit)? = null,
) = androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
    val large = maxWidth >= 480.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
    Row(Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        PiluleDemander(onAsk, "Demander à Igor…", Modifier.weight(1f))
        if (onTelephone != null) Box(
            Modifier.height(58.dp).then(if (large) Modifier else Modifier.width(58.dp)).verre(29.dp).clickable(role = Role.Button, onClick = onTelephone)
                .semantics { contentDescription = "Téléphone" }.padding(horizontal = if (large) 20.dp else 0.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (large) Text("Téléphone", style = style.copy(color = IgorColors.texte, fontSize = 17.sp), maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
            else androidx.compose.foundation.Canvas(Modifier.size(13.dp, 21.dp)) {
                // Un téléphone au trait (1,9, bouts ronds), comme les autres icônes.
                val t = 1.9.dp.toPx()
                drawRoundRect(IgorColors.texte, androidx.compose.ui.geometry.Offset(t / 2, t / 2), androidx.compose.ui.geometry.Size(size.width - t, size.height - t),
                    androidx.compose.ui.geometry.CornerRadius(2.5.dp.toPx()), androidx.compose.ui.graphics.drawscope.Stroke(t))
                drawLine(IgorColors.texte, androidx.compose.ui.geometry.Offset(size.width / 2 - 1.2.dp.toPx(), size.height - 4.dp.toPx()), androidx.compose.ui.geometry.Offset(size.width / 2 + 1.2.dp.toPx(), size.height - 4.dp.toPx()), t, androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
        Box(Modifier.size(58.dp).verre(29.dp).clickable(role = Role.Button, onClick = onReglages).semantics { contentDescription = "Réglages" }, contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.size(18.dp, 4.dp)) {
                for (x in 0..2) drawCircle(IgorColors.pale, 1.6.dp.toPx(), androidx.compose.ui.geometry.Offset(size.width * (1 + 3 * x) / 8f, size.height / 2))
            }
        }
    }
}

/** Les chemins des onglets de la montre : aucune vue de la maison n'a de « : » dans son chemin. */
const val ONGLET_SANTE = "igor:sante"
const val ONGLET_SPORT = "igor:sport"
