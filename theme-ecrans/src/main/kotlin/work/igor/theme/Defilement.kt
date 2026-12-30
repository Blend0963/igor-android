package work.igor.theme

import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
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

/** Le nombre de segments droits qui dessinent la courbe du fondu. */
private const val PALIERS = 8

/** La longueur du fondu sous le haut d'une zone qui défile : ce qui monte s'y efface AVANT l'élément fixe posé au-dessus. */
val FONDU_DEFILEMENT = 28.dp

/**
 * Le masque du haut d'une zone qui défile, en chiffres (essayés dans DefilementTest). La zone est haussée de l'[air] : de
 * 0 à [air], elle recouvre ce qui est posé au-dessus d'elle (un sélecteur, un titre, des onglets). Au repos, rien n'est
 * masqué (l'ombre claire de la première ligne s'y dessine). Dès que la page défile, tout ce qui entre dans l'air est
 * effacé (rien ne passe jamais sur l'élément fixe) et le contenu se fond sur [fondu] SOUS le haut de la zone.
 */
object MasqueHaut {
    /** La part du masque (0 au repos, 1 dès que la page a défilé de [fondu] pixels) : le fondu arrive sans saut. */
    fun part(defile: Float, fondu: Float): Float = if (fondu <= 0f) (if (defile > 0f) 1f else 0f) else (defile / fondu).coerceIn(0f, 1f)

    /** La même part pour une liste paresseuse : [premier] élément visible, son [decalage] en pixels. */
    fun partListe(premier: Int, decalage: Int, peutRemonter: Boolean, fondu: Float): Float =
        if (!peutRemonter) 0f else if (premier > 0) 1f else part(decalage.toFloat(), fondu)

    /** Ce qui reste visible (0 à 1) à la hauteur [y] de la zone haussée, pour la part [t] du masque. */
    fun alpha(y: Float, air: Float, fondu: Float, t: Float): Float {
        val v = if (y <= air) 0f else if (fondu <= 0f) 1f else ((y - air) / fondu).coerceIn(0f, 1f)
        // Douce aux deux bouts : un grand chiffre s'éteint avant l'élément fixe, au lieu d'y paraître coupé net.
        val k = v * v * (3f - 2f * v)
        return 1f - t * (1f - k)
    }
}

/**
 * Pour les captures d'écran seulement : de combien (px) les pages s'ouvrent déjà défilées, afin de voir CHAQUE page en
 * cours de défilement sous son élément fixe. Zéro partout ailleurs ; aucune application ne le change.
 */
object DefilementDeDepart { @Volatile var px: Int = 0 }

/**
 * Un défilement vertical qui ne coupe pas ce qui dépasse de sa première ligne (l'ombre claire d'un relief, la lueur d'une
 * plaque allumée). Un défilement ordinaire rogne net à son bord : l'ombre du haut disparaît et laisse un TRAIT droit
 * au-dessus des cartes. Ici la zone qui défile remonte de [air] et son contenu redescend d'autant : rien ne bouge dans la
 * page, mais l'ombre de la première ligne a la place de se fondre. Dès que la page défile, ce qui monte s'efface en fondu
 * avant le haut de la zone ([MasqueHaut]) : un élément fixe posé au-dessus n'est jamais recouvert.
 */
@Composable
fun Modifier.defileSansCouper(etat: ScrollState = rememberScrollState(DefilementDeDepart.px), air: Dp = AIR_DEFILEMENT): Modifier =
    zoneHaussee(air).fonduHaut(air) { f -> MasqueHaut.part(etat.value.toFloat(), f) }.verticalScroll(etat).padding(top = air)

/**
 * La même chose pour une liste paresseuse, qui rogne elle aussi à son bord : la zone remonte de [AIR_DEFILEMENT] et le
 * contenu redescend d'autant (`contentPadding`). S'emploie comme `LazyColumn`.
 */
@Composable
fun ListeSansCouper(
    modifier: Modifier = Modifier, state: LazyListState = rememberLazyListState(0, DefilementDeDepart.px),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top, content: LazyListScope.() -> Unit,
) = LazyColumn(
    Modifier.zoneHaussee().fonduHaut(AIR_DEFILEMENT) { f -> MasqueHaut.partListe(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset, state.canScrollBackward, f) }.then(modifier), state,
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
 * Le masque du haut d'une zone haussée de [air] ([MasqueHaut]) : [part] donne, pour la longueur du fondu en pixels, de
 * combien la page a défilé (0 au repos : rien n'est dessiné en plus, l'ombre de la première ligne reste entière ; 1 : plus
 * rien dans l'air, donc rien sur ce qui est posé au-dessus, et un fondu de [fondu] sous le haut de la zone).
 */
fun Modifier.fonduHaut(air: Dp, fondu: Dp = FONDU_DEFILEMENT, part: (fonduPx: Float) -> Float): Modifier = this
    .graphicsLayer { compositingStrategy = if (part(fondu.toPx()) > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
    .drawWithContent {
        drawContent()
        val f = fondu.toPx()
        val t = part(f)
        if (t > 0f) {
            // Au point entier : à cheval sur un point, ni l'un ni l'autre des deux masques ne l'effaçait entièrement (un filet restait).
            val a = kotlin.math.round(air.toPx()).coerceAtMost(size.height)
            val bas = (a + f).coerceAtMost(size.height)
            if (a > 0f) drawRect(Color.Black.copy(alpha = MasqueHaut.alpha(0f, a, f, t)), size = Size(size.width, a), blendMode = BlendMode.DstIn)
            if (bas > a) drawRect(
                Brush.verticalGradient((0..PALIERS).map { Color.Black.copy(alpha = MasqueHaut.alpha(a + f * it / PALIERS, a, f, t)) }, startY = a, endY = a + f),
                topLeft = Offset(0f, a), size = Size(size.width, bas - a), blendMode = BlendMode.DstIn,
            )
        }
    }

/**
 * Le bas d'une zone qui défile se fond sur [hauteur] au lieu d'être coupé net : ce qui défile s'efface avant la barre
 * posée dessous (« Demander à Igor »), sans arête ni bande de fond. Le calque du fondu est haussé de [air] : un calque
 * hors écran rogne à son bord, et l'ombre claire de la première carte y laissait un TRAIT sous les onglets (retour du
 * 23 décembre 2026) ; elle a maintenant la place de se fondre. [suite] : faux, rien ne suit dessous, rien ne se fond.
 */
fun Modifier.fonduBas(hauteur: Dp = 28.dp, air: Dp = AIR_DEFILEMENT, suite: () -> Boolean = { true }): Modifier = this
    .zoneHaussee(air)
    .graphicsLayer { compositingStrategy = if (suite()) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
    .drawWithContent {
        drawContent()
        if (!suite()) return@drawWithContent
        val h = hauteur.toPx().coerceAtMost(size.height)
        drawRect(
            Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - h, endY = size.height),
            topLeft = Offset(0f, size.height - h), size = Size(size.width, h), blendMode = BlendMode.DstIn,
        )
    }
    .padding(top = air)

/** Le masque des deux côtés d'une rangée qui défile de côté, en chiffres (essayés dans DefilementTest). */
object MasqueCotes {
    /**
     * Ce qui reste visible (0 à 1) à l'abscisse [x] d'une zone de [largeur] pixels élargie de [air] de chaque côté, quand la
     * rangée a [avant] pixels cachés à gauche et [apres] à droite. Un côté où rien n'est caché n'est jamais masqué.
     */
    fun alpha(x: Float, largeur: Float, air: Float, fondu: Float, avant: Float, apres: Float): Float =
        MasqueHaut.alpha(x, air, fondu, MasqueHaut.part(avant, fondu)) * MasqueHaut.alpha(largeur - x, air, fondu, MasqueHaut.part(apres, fondu))
}

/**
 * Une rangée qui défile de côté sans couper l'ombre de ses pastilles (retour du 23 décembre 2026 : des TRAITS droits au bord
 * des boutons, sur le schéma du réseau et les favoris de la musique). Un défilement ordinaire rogne net à ses deux bouts,
 * et un appareil injoignable (la rangée pâlie) rognait aussi au-dessus et au-dessous. Ici la zone dépasse de [air] de tous
 * les côtés, sans rien déplacer ; ce qui sort de la rangée s'efface en fondu au lieu d'être coupé. [opacite] : pour pâlir
 * la rangée entière ; ne jamais lui ajouter un `alpha`, qui rogne les ombres.
 */
@Composable
fun Modifier.defileEnLigne(etat: ScrollState = rememberScrollState(), opacite: Float = 1f, air: Dp = AIR_DEFILEMENT, fondu: Dp = 24.dp): Modifier = this
    .masqueCotes(fondu, opacite, air, { etat.value.toFloat() }) { (etat.maxValue - etat.value).toFloat() }
    // La hauteur ajoutée ne sert qu'au dessin : le doigt, lui, garde les lignes du dessus et du dessous.
    .padding(vertical = air).horizontalScroll(etat).padding(horizontal = air)

/** La zone élargie de [air] et ses deux fondus ; [avant] et [apres] : ce qui est caché de chaque côté, en pixels. */
private fun Modifier.masqueCotes(fondu: Dp, opacite: Float, air: Dp, avant: () -> Float, apres: () -> Float): Modifier = this
    .zoneElargie(air)
    .graphicsLayer {
        alpha = opacite
        compositingStrategy = if (avant() > 0f || apres() > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    }
    .drawWithContent {
        drawContent()
        val f = fondu.toPx(); val a = kotlin.math.round(air.toPx())
        // Au bord exact de la zone, puis en fondu vers l'intérieur : de chaque côté, seulement s'il y a une suite.
        fun cote(debut: Float, sens: Float, cache: Float) {
            if (cache <= 0f) return
            val t = MasqueHaut.part(cache, f)
            val arrets = (0..PALIERS).map { Color.Black.copy(alpha = MasqueHaut.alpha(a + f * it / PALIERS, a, f, t)) }
            val x0 = debut + sens * a; val x1 = debut + sens * (a + f)
            drawRect(Color.Black.copy(alpha = 1f - t), Offset(minOf(debut, x0), 0f), Size(a, size.height), blendMode = BlendMode.DstIn)
            drawRect(Brush.horizontalGradient(arrets, startX = x0, endX = x1), Offset(minOf(x0, x1), 0f), Size(f, size.height), blendMode = BlendMode.DstIn)
        }
        cote(0f, 1f, avant()); cote(size.width, -1f, apres())
    }

/** Comme [defileEnLigne], pour de longues rangées : seules les pièces à l'écran existent. [bord] : la place aux deux bouts. */
@Composable
fun RangeeSansCouper(
    modifier: Modifier = Modifier, etat: LazyListState = rememberLazyListState(), bord: PaddingValues = PaddingValues(0.dp), espace: Dp = 0.dp, fondu: Dp = 24.dp,
    air: Dp = AIR_DEFILEMENT, contenu: LazyListScope.() -> Unit,
) = LazyRow(
    modifier.masqueCotes(fondu, 1f, air, { cacheAvant(etat) }) { cacheApres(etat) }.padding(vertical = air), etat,
    contentPadding = LocalLayoutDirection.current.let { d -> PaddingValues(bord.calculateStartPadding(d) + air, bord.calculateTopPadding(), bord.calculateEndPadding(d) + air, bord.calculateBottomPadding()) },
    horizontalArrangement = Arrangement.spacedBy(espace), content = contenu,
)

/** Ce qu'une rangée cache avant son bord, en pixels ; au-delà d'une pièce, seulement « beaucoup ». */
private fun cacheAvant(l: LazyListState): Float = if (l.firstVisibleItemIndex > 0) BEAUCOUP else l.firstVisibleItemScrollOffset.toFloat()
private fun cacheApres(l: LazyListState): Float {
    val i = l.layoutInfo; val d = i.visibleItemsInfo.lastOrNull() ?: return 0f
    return if (d.index < i.totalItemsCount - 1) BEAUCOUP else (d.offset + d.size + i.afterContentPadding - i.viewportEndOffset).coerceAtLeast(0).toFloat()
}
private const val BEAUCOUP = 1e5f

/** Pâlit une pièce entière sans couper son ombre (un `alpha` ordinaire rogne au bord de la pièce). */
fun Modifier.palit(opacite: Float, air: Dp = AIR_DEFILEMENT): Modifier =
    if (opacite >= 1f) this else zoneElargie(air).graphicsLayer { alpha = opacite }.padding(air)

/** La zone dépasse de [air] de tous les côtés sans rien déplacer autour d'elle (son contenu revient d'autant, par une marge). */
private fun Modifier.zoneElargie(air: Dp): Modifier = layout { m, c ->
    val d = air.roundToPx(); val e = 2 * d
    fun plus(v: Int) = if (v == androidx.compose.ui.unit.Constraints.Infinity) v else v + e
    val p = m.measure(androidx.compose.ui.unit.Constraints(c.minWidth + e, plus(c.maxWidth), c.minHeight + e, plus(c.maxHeight)))
    layout((p.width - e).coerceAtLeast(0), (p.height - e).coerceAtLeast(0)) { p.place(-d, -d) }
}
