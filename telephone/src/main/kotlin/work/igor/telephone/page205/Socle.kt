package work.igor.telephone.page205

import work.igor.theme.clavier.auDessusDuClavier
import work.igor.theme.clavier.placeDuClavier
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.commun.ecran.MesuresCroquis
import work.igor.telephone.READING
import work.igor.telephone.cards.LocalCardsShown
import work.igor.telephone.margesBas
import work.igor.telephone.margesHaut
import work.igor.theme.CourbeIgor
import work.igor.theme.DefilementDeDepart
import work.igor.theme.animationsReduites
import work.igor.theme.fonduBas

/*
 * ===== Le socle du téléphone (croquis 205) =====
 *
 * [Socle] tient l'écran entier : la rangée d'onglets, les pages qui glissent, celles hors de la rangée (« Tout », la
 * musique, le réveil…) et la barre du bas. Le fond et la lueur sont derrière, peints une seule fois (FondSocle.kt).
 *
 * Écrire une page :
 *
 *     PageSocle("igor:exemple", "Exemple", Traits205.notes, lueur = Color(66, 96, 130)) { visible ->
 *         PageObjet(
 *             objet = { … },            // ce qu'on vient voir : en haut, plié ; à gauche, déplié
 *         ) {
 *             Carte("À suivre") { … }   // le reste : dessous, plié ; à droite (et un peu plus gros), déplié
 *         }
 *     }
 *
 * - [PageObjet] pose les marges, le défilement sous les onglets et sous la barre, et les deux formes de l'écran. Une page ne
 *   peint JAMAIS de fond et ne rogne rien. Ses pièces sont dans Pieces.kt, ses mesures dans Mesures.kt.
 * - [PageExistante] accueille telle quelle une page d'avant le croquis (elle garde sa mise en page et son défilement) entre
 *   les onglets et la barre, dans ses propres dp.
 * - `horsOnglets = true` : la page n'est pas dans la rangée ; son titre s'affiche seul, « ‹ » ramène à « Tout ».
 * - Une feuille ou un écran entier qu'ouvre une page : [ParDessus] (ParDessus.kt), jamais dans la page elle-même.
 * - `visible` : la page est celle qu'on regarde (pour ne lire et n'animer que là). [LocalCardsShown] le dit aussi aux cartes.
 */

/**
 * Une page du téléphone. [cle] : son chemin (une vue de la maison, ou « igor:… ») ; [lueur] : sa couleur derrière l'écran ;
 * [retour] : où ramène « ‹ » d'une page hors de la rangée (null : à « Tout »).
 */
class PageSocle(
    val cle: String, val titre: String, val trait: Trait205, val lueur: Color? = null, val horsOnglets: Boolean = false, val retour: (() -> Unit)? = null,
    /** La page dessine elle-même son titre, à la place de celui du socle. */
    val titrePropre: Boolean = false,
    val contenu: @Composable (visible: Boolean) -> Unit,
)

/** Une case de « Tout » : une page du socle, ou autre chose (Explorer, Igor Sport, un écran de l'application). */
class CaseTout(val nom: String, val trait: Trait205, val onClick: () -> Unit)

/** Le chemin de la page « Tout ». */
const val PAGE_TOUT = "igor:tout"

/** La place prise en haut par les onglets et en bas par la barre (barres d'Android comprises), que [PageObjet] laisse libre. */
class MargesSocle(val haut: Dp, val bas: Dp)
val LocalMargesSocle = compositionLocalOf { MargesSocle(82.dp, 109.dp) }

/** Où mènent les quatre dessins de la barre ; null : la page n'existe pas chez cet appareil, son dessin non plus. */
class BarreSocle(val accueil: String?, val maison: String?, val son: String?, val onDemander: () -> Unit)

/**
 * Le téléphone. [courante] : la clé de la page montrée ; [onPage] : une autre est demandée (un onglet, un glissement, la barre).
 * [tout] : les cases de « Tout », dans l'ordre. [avis] : une phrase brève sous les onglets (une commande refusée, la
 * maison pas en direct). [dessus] : ce qui flotte par-dessus la page (la fiche d'une lampe), sous rien d'autre.
 * [retourActif] : le bouton « retour » d'Android ramène d'une page hors de la rangée (faux quand autre chose est ouvert devant).
 * [glissement] : pour une capture, les pages figées à mi-chemin.
 */
@Composable
fun Socle(
    pages: List<PageSocle>, courante: String, onPage: (String) -> Unit, barre: BarreSocle, modifier: Modifier = Modifier,
    tout: List<CaseTout> = emptyList(), avis: String? = null, barreVisible: Boolean = true, retourActif: Boolean = true,
    lueur: LueurSocle? = LocalLueurSocle.current, glissement: Float = 0f, dessus: (@Composable BoxScope.() -> Unit)? = null,
) = BoxWithConstraints(modifier.fillMaxSize().windowInsetsPadding(margesBas().only(WindowInsetsSides.Horizontal))) {
    AuxMesures(maxWidth, maxHeight) {
        val enRang = remember(pages) { pages.filter { !it.horsOnglets } }
        val rang = enRang.indexOfFirst { it.cle == courante }
        val hors = if (rang >= 0) null else pages.firstOrNull { it.cle == courante }
        val etatHaut = margesHaut().asPaddingValues().calculateTopPadding()
        val etatBas = margesBas().asPaddingValues().calculateBottomPadding()
        val ongletsHaut = maxOf(MesuresCroquis.ONGLETS_HAUT.u, etatHaut + 4.dp)
        val barreBas = maxOf(MesuresCroquis.BARRE_BAS.u, etatBas + 4.dp)
        val marges = MargesSocle(ongletsHaut + MesuresCroquis.ONGLETS_HAUTEUR.u + if (avis.isNullOrBlank()) 0.dp else 34.u, barreBas + MesuresCroquis.BARRE_HAUTEUR.u + 46.u)
        val retour: (() -> Unit)? = if (rang >= 0) null else if (hors != null) (hors.retour ?: { onPage(PAGE_TOUT) }) else barre.accueil?.let { a -> { onPage(a) } }
        // (Une capture n'a pas de bouton « retour ».)
        if (LocalOnBackPressedDispatcherOwner.current != null) BackHandler(enabled = retourActif && retour != null) { retour?.invoke() }
        SideEffect { lueur?.voulue = (hors ?: enRang.getOrNull(rang))?.lueur }

        // Les pages de la rangée : le doigt les fait glisser ; un onglet touché les fait glisser aussi.
        val pager = rememberPagerState(initialPage = rang.coerceAtLeast(0), initialPageOffsetFraction = glissement) { enRang.size }
        // On y est mené (un onglet, la barre, un widget) : la page voisine, où un long trajet se pose avant de finir, n'est pas un choix.
        val mene = remember { mutableIntStateOf(0) }
        LaunchedEffect(rang, enRang.size) {
            if (rang >= 0 && pager.currentPage != rang) {
                mene.intValue++
                try { if (kotlin.math.abs(pager.currentPage - rang) > 2) pager.scrollToPage(rang + if (pager.currentPage > rang) 1 else -1); pager.animateScrollToPage(rang) } finally { mene.intValue-- }
            }
        }
        val montree by rememberUpdatedState(courante); val change by rememberUpdatedState(onPage)
        LaunchedEffect(pager, enRang.map { it.cle }) {
            snapshotFlow { if (mene.intValue > 0 || pager.isScrollInProgress) null else pager.settledPage }.collect { p -> val c = p?.let(enRang::getOrNull)?.cle; if (c != null && c != montree && enRang.any { it.cle == montree }) change(c) }
        }
        val enHaut = remember { DessusSocle() }
        CompositionLocalProvider(LocalMargesSocle provides marges, LocalDessusSocle provides enHaut) { HoteDessus(enHaut) {
            val fige = LocalInspectionMode.current || animationsReduites()
            val pas = with(LocalDensity.current) { 60.u.roundToPx() }
            AnimatedContent(
                if (rang >= 0) ONGLETS else if (courante == PAGE_TOUT || hors == null) PAGE_TOUT else courante,
                transitionSpec = {
                    if (fige) (fadeIn(tween(0)) togetherWith fadeOut(tween(0))).using(SizeTransform(clip = false))
                    else (fadeIn(tween(400)) + slideInHorizontally(tween(450, easing = CourbeIgor)) { pas } togetherWith fadeOut(tween(350))).using(SizeTransform(clip = false))
                }, label = "pages", modifier = Modifier.fillMaxSize(),
            ) { ou ->
                when (ou) {
                    ONGLETS -> HorizontalPager(pager, Modifier.fillMaxSize(), key = { enRang[it].cle }, beyondViewportPageCount = 1) { i ->
                        val visible = i == pager.currentPage && rang >= 0
                        CompositionLocalProvider(LocalCardsShown provides visible) { Box(Modifier.fillMaxSize()) { enRang[i].contenu(visible) } }
                    }
                    PAGE_TOUT -> PageTout(tout)
                    else -> CompositionLocalProvider(LocalCardsShown provides true) { pages.firstOrNull { it.cle == ou }?.contenu(courante == ou) }
                }
            }
            Box(Modifier.fillMaxWidth().padding(top = ongletsHaut).height(MesuresCroquis.ONGLETS_HAUTEUR.u)) {
                if (rang >= 0) RangeeOnglets(enRang.map { it.titre }, pager.targetPage.coerceIn(0, enRang.lastIndex).let { if (pager.isScrollInProgress) it else rang }) { onPage(enRang[it].cle) }
                else if (hors?.titrePropre != true) TitreSeul(hors?.titre ?: "Tout", retour.takeIf { hors != null })
            }
            if (!avis.isNullOrBlank()) Text(avis, style = mots(21, Tons.ambre), modifier = Modifier.padding(top = marges.haut - 34.u, start = if (LocalForme.current.deplie) 44.u else 28.u, end = 28.u))
            BarreDuSocle(barre, courante, barreVisible, onPage, Modifier.align(Alignment.BottomCenter).padding(bottom = barreBas))
            dessus?.invoke(this@BoxWithConstraints)
        } }
    }
}

private const val ONGLETS = "onglets"

/** La rangée d'onglets : le choisi en grand, les autres à côté ; elle glisse pour l'amener au bord gauche. Ni fond ni trait. */
@Composable
private fun RangeeOnglets(titres: List<String>, choisi: Int, onChoix: (Int) -> Unit) {
    val mesure = rememberTextMeasurer()
    val petit = mots(27); val grand = mots(50, graisse = FontWeight.Light)
    // Les largeurs qu'auront les mots une fois en place : la rangée part tout de suite au bon endroit.
    val largeurs = remember(titres, petit, choisi) { titres.mapIndexed { i, t -> mesure.measure(t, if (i == choisi) grand else petit, maxLines = 1, softWrap = false).size.width.toFloat() } }
    val ecart = with(LocalDensity.current) { 34.u.toPx() }
    val defile = rememberScrollState(MesuresCroquis.defilement(largeurs, choisi, ecart).toInt())
    var pret by remember { mutableStateOf(false) }
    val fige = LocalInspectionMode.current || animationsReduites()
    LaunchedEffect(largeurs, defile.maxValue) {
        val but = MesuresCroquis.defilement(largeurs, choisi, ecart).toInt()
        if (!pret || fige) defile.scrollTo(but) else defile.animateScrollTo(but, tween(400, easing = CourbeIgor))
        pret = true
    }
    Row(
        Modifier.fillMaxWidth().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            // La rangée s'efface vers la droite : il y a une suite.
            if (defile.canScrollForward) drawRect(Brush.horizontalGradient(0f to Color.Black, 0.8f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
        }.horizontalScroll(defile).padding(start = if (LocalForme.current.deplie) 44.u else 28.u, end = 120.u),
        horizontalArrangement = Arrangement.spacedBy(34.u),
    ) {
        titres.forEachIndexed { i, t ->
            val part by animateFloatAsState(if (i == choisi) 1f else 0f, if (fige) tween(0) else tween(300), label = "onglet")
            Text(
                t, maxLines = 1, softWrap = false,
                style = mots(27 + 23 * part, lerp(Tons.eteint, Tons.clair, part), if (part > 0.5f) FontWeight.Light else FontWeight.Normal),
                modifier = Modifier.alignByBaseline().semantics { selected = i == choisi }.clickable(interactionSource = null, indication = work.igor.theme.AppuiIgor, role = Role.Tab) { onChoix(i) },
            )
        }
    }
}

/** Le titre d'une page hors de la rangée ; « ‹ » ramène à « Tout ». */
@Composable
private fun TitreSeul(titre: String, onRetour: (() -> Unit)?) = Row(
    Modifier.padding(start = if (LocalForme.current.deplie) 44.u else 28.u).then(if (onRetour != null) Modifier.semantics { contentDescription = "Retour" }.clickable(role = Role.Button, onClick = onRetour) else Modifier),
) {
    if (onRetour != null) Text("‹", style = mots(50, Tons.pale, FontWeight.Light), modifier = Modifier.padding(end = 18.u))
    Text(titre, style = mots(50, Tons.clair, FontWeight.Light), maxLines = 1)
}

/**
 * Une page du croquis : [objet], ce qu'on vient voir, puis [reste]. Plié : l'un sous l'autre, et tout défile ; déplié : l'objet
 * à gauche, tenu, le reste à droite, qui défile seul. Sans [objet], le reste prend toute la largeur.
 */
@Composable
fun PageObjet(objet: (@Composable ColumnScope.() -> Unit)?, defile: ScrollState = rememberScrollState(DefilementDeDepart.px), reste: @Composable ColumnScope.() -> Unit) {
    val m = LocalMargesSocle.current
    if (!LocalForme.current.deplie) {
        Column(
            Modifier.fillMaxSize().effaceAuxBords(m.haut, m.bas) { defile.value.toFloat() }.auDessusDuClavier().verticalScroll(defile)
                .padding(start = 28.u, end = 28.u, top = m.haut + 6.u, bottom = m.bas),
        ) {
            if (objet != null) { Column(Modifier.fillMaxWidth(), content = objet); Spacer(Modifier.height(26.u)) }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.u), content = reste)
        }
    } else if (objet == null) BoxWithConstraints(Modifier.fillMaxSize().auDessusDuClavier().padding(horizontal = 44.u)) { Droite(defile, maxHeight, reste) }
    else Row(Modifier.fillMaxSize().auDessusDuClavier().padding(horizontal = 44.u)) {
        Box(Modifier.width(636.u).fillMaxHeight().padding(top = m.haut + 6.u, bottom = m.bas - 10.u), contentAlignment = Alignment.Center) {
            val seul = rememberScrollState()
            // L'objet tient dans l'écran ; sur une fenêtre trop basse, il défile au lieu d'être coupé.
            Column(Modifier.fillMaxWidth().then(if (LocalForme.current.hauteur < 560.dp) Modifier.verticalScroll(seul) else Modifier), content = objet)
        }
        Spacer(Modifier.width(44.u))
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) { Droite(defile, maxHeight, reste) }
    }
}

/** Le reste d'une page, déplié : 12 % plus gros, au milieu de la hauteur, et il défile seul quand il est trop long. */
@Composable
private fun Droite(defile: ScrollState, libre: Dp, reste: @Composable ColumnScope.() -> Unit) {
    val m = LocalMargesSocle.current
    CompositionLocalProvider(LocalUnite provides LocalUnite.current * 1.12f) {
        Column(
            Modifier.fillMaxWidth().effaceAuxBords(m.haut, m.bas) { defile.value.toFloat() }.verticalScroll(defile).heightIn(min = libre).padding(top = m.haut + 6.u, bottom = m.bas),
            verticalArrangement = Arrangement.spacedBy(20.u, Alignment.CenterVertically), content = reste,
        )
    }
}

/** Le trou où l'objet se dessine d'un bord à l'autre (la maquette) : [hauteur] plié ; déplié, il grandit d'autant qu'il peut. */
@Composable
fun hauteurDuTrou(hauteur: Number): Dp {
    val f = LocalForme.current; val m = LocalMargesSocle.current
    if (!f.deplie) return hauteur.u
    return minOf(900.u, (hauteur.toFloat() * 1.42f).u, f.hauteur - m.haut - m.bas)
}

/** Une page d'avant le croquis, telle quelle, entre les onglets et la barre : elle garde ses marges et son défilement. */
@Composable
fun PageExistante(contenu: @Composable () -> Unit) {
    val m = LocalMargesSocle.current
    val bas = placeDuClavier().union(WindowInsets(bottom = (m.bas - 46.u).coerceAtLeast(0.dp)))
    // Les marges d'Android sont déjà prises ici : la page ne les compte pas une seconde fois.
    Box(Modifier.fillMaxSize().padding(top = m.haut).windowInsetsPadding(bas).consumeWindowInsets(margesHaut()).consumeWindowInsets(margesBas()).fonduBas(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = READING).fillMaxSize(), contentAlignment = Alignment.TopCenter) { contenu() }
    }
}

/** « Tout » : chaque page et chaque application, en tuiles. */
@Composable
private fun PageTout(cases: List<CaseTout>) = PageObjet(null) {
    Grille(if (LocalForme.current.deplie) 6 else 3, cases.map { c -> { m: Modifier -> CaseVue(c, m) } })
}

@Composable
private fun CaseVue(c: CaseTout, modifier: Modifier) = Column(
    modifier.height(158.u).relief(30.u).semantics(mergeDescendants = true) { contentDescription = c.nom }.clickable(role = Role.Button, onClick = c.onClick),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.u, Alignment.CenterVertically),
) {
    Picto(c.trait, Color(0xFFB8B2A7), 46.u)
    Text(c.nom, style = mots(24, Tons.doux), maxLines = 1)
}
