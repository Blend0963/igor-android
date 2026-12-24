package work.igor.telephone.page205

import androidx.compose.animation.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.commun.ecran.MesuresCroquis
import work.igor.theme.MasqueHaut
import work.igor.theme.Matiere

/*
 * ===== Le fond et la lueur (croquis 205) =====
 *
 * UN fond et UNE lueur, peints une fois derrière TOUT l'écran, barre d'état comprise ([fondSocle], posé par MainActivity).
 * Aucune page, ni la rangée d'onglets, ni la barre du bas ne repeint de fond : c'était la « barre invisible » qui coupait la
 * lumière sous les onglets. Ce qui défile passe DESSOUS et s'efface ([effaceAuxBords]) sur un calque aussi grand que la
 * page, élargi de chaque côté : aucune ombre n'est coupée, ni en haut, ni sur les côtés, ni pendant un glissement.
 */

/** La couleur que la page montrée veut derrière elle (null : aucune) ; elle change en fondu. */
class LueurSocle(depart: Color? = null) {
    var voulue by mutableStateOf(depart)
    internal val vue = Animatable(depart ?: Color.Transparent)
}

/** La lueur de l'écran en cours, que [Socle] règle selon sa page. */
val LocalLueurSocle = staticCompositionLocalOf<LueurSocle?> { null }

@Composable
fun rememberLueurSocle(): LueurSocle {
    val l = remember { LueurSocle() }
    val figee = LocalInspectionMode.current || work.igor.theme.animationsReduites()
    LaunchedEffect(l.voulue) {
        val v = l.voulue
        val cible = v ?: l.vue.value.copy(alpha = 0f)
        if (figee) { l.vue.snapTo(cible); return@LaunchedEffect }
        // Rien n'était allumé : la couleur monte sur place, sans passer par une autre teinte.
        if (v != null && l.vue.value.alpha == 0f) l.vue.snapTo(v.copy(alpha = 0f))
        l.vue.animateTo(cible, tween(1_600))
    }
    return l
}

/** Le cœur de la lueur : 42 % de sa couleur, à 80 % d'opacité. */
private const val FORCE = 0.42f * 0.8f

/** Le fond d'Igor et sa lueur, venue du milieu du bord haut. À poser sur tout l'écran, une seule fois. */
fun Modifier.fondSocle(l: LueurSocle): Modifier = drawBehind {
    drawRect(Matiere.Igor.fond)
    val c = l.vue.value
    if (c.alpha > 0f) {
        val rx = size.width * 0.9f
        val ry = 640f * MesuresCroquis.unite(size.width / density) * density
        val coeur = c.copy(alpha = c.alpha * FORCE)
        scale(1f, ry / rx, Offset(size.width / 2, 0f)) {
            drawRect(Brush.radialGradient(0f to coeur, 0.72f to coeur.copy(alpha = 0f), 1f to coeur.copy(alpha = 0f), center = Offset(size.width / 2, 0f), radius = rx), size = Size(size.width, rx))
        }
    }
}

/** L'air laissé de chaque côté d'un calque de page : la portée des ombres et des lueurs de ses cartes. */
internal val AIR_COTES = 48.dp
private const val PALIERS = 24

/**
 * Le calque d'une page qui défile sous les onglets et sous la barre du bas. Il prend toute la hauteur de l'écran et déborde
 * de [AIR_COTES] sur les côtés, sans rien déplacer. En haut, le contenu s'efface sur [fondu] juste sous les onglets
 * ([haut]) dès que la page a [defile] ; au repos rien n'est masqué. En bas, il s'efface derrière la barre ([bas] : la place
 * qu'elle prend). Des dégradés seulement : aucune arête.
 */
fun Modifier.effaceAuxBords(haut: Dp, bas: Dp, fondu: Dp = 30.dp, defile: () -> Float): Modifier = this
    .layout { m, c ->
        val d = AIR_COTES.roundToPx()
        fun plus(v: Int) = if (v == Constraints.Infinity) v else v + 2 * d
        val p = m.measure(c.copy(minWidth = plus(c.minWidth), maxWidth = plus(c.maxWidth)))
        layout((p.width - 2 * d).coerceAtLeast(0), p.height) { p.place(-d, 0) }
    }
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val f = fondu.toPx(); val t = MasqueHaut.part(defile(), f)
        // En haut : effacé avant le milieu des onglets, entier un peu sous eux.
        val h = haut.toPx() - f * 0.4f
        if (t > 0f && h > 0f) drawRect(
            Brush.verticalGradient((0..PALIERS).map { Color.Black.copy(alpha = MasqueHaut.alpha(2 * f * it / PALIERS, f * 0.6f, f * 1.4f, t)) }, startY = h - f, endY = h + f),
            size = Size(size.width, h + f), blendMode = BlendMode.DstIn,
        )
        // En bas : le contenu commence à s'effacer un peu au-dessus de la barre et a disparu à son pied.
        val b = bas.toPx()
        if (b > 0f) drawRect(
            Brush.verticalGradient((0..PALIERS).map { val x = it.toFloat() / PALIERS; Color.Black.copy(alpha = 1f - x * x * (3 - 2 * x)) }, startY = size.height - b, endY = size.height),
            topLeft = Offset(0f, size.height - b), size = Size(size.width, b), blendMode = BlendMode.DstIn,
        )
    }
    .padding(horizontal = AIR_COTES)
