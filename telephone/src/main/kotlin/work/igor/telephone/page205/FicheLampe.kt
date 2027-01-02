package work.igor.telephone.page205

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import work.igor.commun.EntityState
import work.igor.commun.Option
import work.igor.commun.ServiceCall
import work.igor.commun.TileSpec
import work.igor.commun.optionsFor
import work.igor.commun.tileLook
import work.igor.theme.AppuiIgor
import work.igor.theme.CourbeIgor
import work.igor.theme.animationsReduites

/*
 * La fiche d'une lampe (croquis 205), tenue du doigt sur sa pastille ou sa tuile : son nom, son éclat, une réglette, six teintes.
 * La réglette à zéro l'éteint. Tout ce qu'une lampe sait faire d'autre (blancs, roue des couleurs, ambiances, marche ou arrêt)
 * reste derrière son nom : « › » ouvre la feuille complète d'avant. Une lampe sans éclat réglable l'ouvre directement.
 */

/** Les six teintes du croquis. */
internal val TEINTES_LAMPE = listOf(Color(255, 214, 170), Color(255, 176, 92), Color(240, 96, 60), Color(214, 92, 190), Color(98, 140, 250), Color(79, 200, 189))

/** Une lampe dont l'éclat se règle : elle a sa fiche. */
internal fun aSaFiche(s: EntityState?): Boolean = s != null && s.domain == "light" && optionsFor(s).any { it is Option.Slider }

/** La fiche qui monte au-dessus de la barre ; [spec] null : elle redescend. Touchée à côté, elle se ferme. */
@Composable
internal fun BoxScope.FicheLampe(spec: TileSpec?, etat: EntityState?, onCall: (ServiceCall) -> Unit, onTout: () -> Unit, onFermer: () -> Unit, onDisposition: (() -> Unit)? = null) {
    val ouverte = spec != null && etat != null
    var derniere by remember { mutableStateOf<Pair<TileSpec, EntityState>?>(null) }
    if (spec != null && etat != null) derniere = spec to etat
    val fige = LocalInspectionMode.current || animationsReduites()
    val part by animateFloatAsState(if (ouverte) 1f else 0f, if (fige) tween(0) else tween(450, easing = CourbeIgor), label = "fiche")
    if (ouverte) Box(Modifier.matchParentSize().semantics { contentDescription = "Fermer" }.clickable(interactionSource = null, indication = null, onClick = onFermer))
    val (s, e) = derniere ?: return
    if (part <= 0f) return
    val deplie = LocalForme.current.deplie
    Box(
        Modifier.align(if (deplie) Alignment.BottomEnd else Alignment.BottomCenter)
            .padding(start = 22.u, end = if (deplie) 44.u else 22.u, bottom = LocalMargesSocle.current.bas - 28.u)
            .then(if (deplie) Modifier.width(660.u) else Modifier.fillMaxWidth())
            .graphicsLayer { translationY = (1 - part) * size.height * 1.2f; alpha = part },
    ) { CorpsFiche(s, e, onCall, onTout, onDisposition) }
}

@Composable
private fun CorpsFiche(spec: TileSpec, etat: EntityState, onCall: (ServiceCall) -> Unit, onTout: () -> Unit, onDisposition: (() -> Unit)?) {
    val options = optionsFor(etat, spec)
    val eclat = options.filterIsInstance<Option.Slider>().firstOrNull() ?: return
    val teinte = options.filterIsInstance<Option.Hue>().firstOrNull()
    val look = tileLook(spec, etat)
    var tenue by remember(etat.entityId, eclat.value) { mutableStateOf<Float?>(null) }
    val part = tenue ?: if (look.on) eclat.value / 100f else 0f
    fun eteint(v: Float) = v <= .02f
    Column(
        Modifier.fillMaxWidth().flottant(44.u, listOf(Color(58, 58, 58, 242), Color(32, 32, 32, 246)), .1f)
            .clickable(interactionSource = null, indication = null) {}.padding(start = 32.u, end = 32.u, top = 18.u, bottom = 30.u),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 68.u).clickable(interactionSource = null, indication = AppuiIgor, role = Role.Button, onClickLabel = "Tous les réglages", onClick = onTout),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.weight(1f)) {
                Text(spec.name ?: etat.name, style = mots(42, Tons.clair, FontWeight.Light), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).alignByBaseline())
                Text("›", style = mots(34, Tons.pale, FontWeight.Light), modifier = Modifier.padding(start = 14.u, end = 14.u).alignByBaseline())
            }
            Text(if (tenue != null) (if (eteint(part)) "éteinte" else "${(part * 100).roundToInt()} %") else look.detail, style = chiffres(40, Tons.clair), maxLines = 1)
        }
        Curseur(
            part, Tons.clair, "Luminosité", Modifier.padding(top = 26.u, bottom = 30.u), hauteur = 34, bouton = 56, actif = !look.gone,
            remplissage = Brush.horizontalGradient(listOf(Color(236, 231, 222, 51), Color(236, 231, 222, 153))), onChange = { tenue = it },
        ) { v ->
            if (!eteint(v)) { tenue = v; onCall(eclat.call(v * 100f)) }
            else { tenue = null; if (look.on) options.filterIsInstance<Option.Toggle>().firstOrNull()?.let { onCall(it.call) } }
        }
        if (teinte != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val actuelle = teinte.current?.let { Color(it) }
            TEINTES_LAMPE.forEachIndexed { i, c ->
                val (h, sat) = remember(c) { teinteDe(c) }
                Teinte(c, "Teinte ${i + 1}", look.on && actuelle != null && memeTeinte(actuelle, c)) { onCall(teinte.call(h.toDouble(), sat.toDouble())) }
            }
        }
        if (onDisposition != null) Pilule("Modifier la disposition", Modifier.padding(top = 30.u).fillMaxWidth(), onClick = onDisposition)
    }
}

@Composable
private fun Teinte(c: Color, nom: String, choisie: Boolean, onClick: () -> Unit) = Box(
    Modifier.size(66.u).drawBehind {
        if (choisie) drawCircle(Tons.clair, size.minDimension / 2 + 8.dp.toPx() * (size.width / 66.dp.toPx()), style = Stroke(4f * size.width / 66f))
        else drawCircle(Brush.radialGradient(.6f to Color.Black.copy(alpha = .4f), 1f to Color.Transparent, center = center + Offset(0f, size.height * .1f), radius = size.width * .66f), size.width * .66f, center + Offset(0f, size.height * .1f))
    }.clip(CircleShape).drawBehind {
        drawRect(Brush.radialGradient(0f to Color.White.copy(alpha = .5f), .55f to c, center = Offset(size.width * .38f, size.height * .3f), radius = size.width * .93f))
    }.semantics { contentDescription = nom; selected = choisie }.clickable(role = Role.RadioButton, onClick = onClick),
)

/** Teinte (0 à 360) et force (0 à 100) d'une couleur. */
internal fun teinteDe(c: Color): Pair<Float, Float> {
    val max = maxOf(c.red, c.green, c.blue); val min = minOf(c.red, c.green, c.blue); val d = max - min
    if (d <= 0f) return 0f to 0f
    val h = when (max) { c.red -> ((c.green - c.blue) / d).mod(6f); c.green -> (c.blue - c.red) / d + 2; else -> (c.red - c.green) / d + 4 } * 60
    return h to d / max * 100
}
internal fun memeTeinte(a: Color, b: Color): Boolean {
    val (h, s) = teinteDe(a); val (g, t) = teinteDe(b); val e = abs(h - g).let { minOf(it, 360 - it) }
    return e < 9 && abs(s - t) < 14
}
