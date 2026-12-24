package work.igor.telephone.maquette

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import work.igor.commun.TileSpec
import work.igor.commun.maquette.AppareilsMaquette
import work.igor.commun.maquette.PageMaquette
import work.igor.commun.maquette.PlanMaison
import work.igor.commun.maquette.Pastille
import work.igor.commun.maquette.SignePastille
import work.igor.telephone.Haptics
import work.igor.telephone.cards.CardEnv
import work.igor.telephone.page205.LocalForme
import work.igor.telephone.page205.Picto
import work.igor.telephone.page205.Traits205
import work.igor.telephone.page205.hauteurDuTrou
import work.igor.telephone.page205.u
import kotlin.math.roundToInt

/** La maquette à montrer ; null : pas de plan ici, ou pas de carte graphique : la page garde ses tuiles. */
@Composable
fun maquetteIci(visible: Boolean): MaquettePrete? {
    LocalMaquettePrete.current?.let { return it }
    if (LocalInspectionMode.current) return null
    val ctx = LocalContext.current
    LaunchedEffect(visible) { if (visible) PlanMaquette.relis(ctx) }
    return if (MaquetteGl.indisponible) null else PlanMaquette.prete
}

/**
 * Le trou de la maquette dans une page (croquis 205) : d'un bord à l'autre, [hauteur] points du croquis plié. Les pastilles se
 * touchent (allumer, éteindre) et se tiennent (les options) par les mêmes chemins que les tuiles : [tuiles] donne celle qu'un
 * appareil a déjà. [jour], [volet] : à la place de ceux de la maison (la page Réveil montre le matin).
 */
@Composable
fun TrouMaquette(
    prete: MaquettePrete, page: PageMaquette, env: CardEnv, hauteur: Number, visible: Boolean, modifier: Modifier = Modifier,
    tuiles: Map<String, TileSpec> = emptyMap(), jour: Float? = null, volet: Float? = null, onVoix: (() -> Unit)? = null,
) {
    val plan = prete.geometrie.plan
    val lampes = remember(plan, env.states) { AppareilsMaquette.lampes(plan, env.states) }
    val pastilles = remember(plan, env.states, page) { AppareilsMaquette.pastilles(plan, env.states, page) }
    MaquetteVue(
        prete, page.angle, lampes, jour ?: AppareilsMaquette.jour(env.states, env.now().hour), volet ?: AppareilsMaquette.volet(plan, env.states), visible,
        modifier.bordABord(if (LocalForme.current.deplie) 28.u else 28.u).hauteurFixe(hauteurDuTrou(hauteur)),
    ) { projection ->
        pastilles.forEach { p ->
            val t = tuiles[p.id] ?: TileSpec(p.id, null, null)
            PastilleVue(p, Modifier.align(Alignment.TopStart).offset {
                val o = projection.ecran(p.place.x, p.place.y, p.place.z)
                if (o == null) IntOffset(-10_000, 0) else IntOffset(o.x.roundToInt(), o.y.roundToInt())
            }, attente = p.id in env.pending, onClick = { if (p.id == PlanMaison.VOIX) onVoix?.invoke() else env.onTap(t) }, onLong = if (p.id == PlanMaison.VOIX) null else ({ env.onLong(t) }))
        }
    }
}

/** Déborde de [marge] de chaque côté : la maquette va d'un bord à l'autre de l'écran. */
internal fun Modifier.bordABord(marge: Dp): Modifier = layout { m, c ->
    val e = marge.roundToPx() * 2; val l = c.maxWidth + e
    val p = m.measure(c.copy(minWidth = l, maxWidth = l))
    layout(c.maxWidth, p.height) { p.place(-e / 2, 0) }
}
private fun Modifier.hauteurFixe(h: Dp): Modifier = layout { m, c -> val v = h.roundToPx(); val p = m.measure(c.copy(minHeight = v, maxHeight = v)); layout(p.width, v) { p.place(0, 0) } }

internal fun trait(s: SignePastille) = when (s) {
    SignePastille.LAMPE -> Traits205.lampe
    SignePastille.VENTILO -> Traits205.ventilo
    SignePastille.VOLET -> Traits205.volet
    SignePastille.ASPI -> Traits205.aspi
    SignePastille.THERMO -> Traits205.thermo
    SignePastille.PRISE -> Traits205.prise
    SignePastille.TELE -> Traits205.film
    SignePastille.ENCEINTE -> Traits205.enceinte
    SignePastille.IGOR -> Traits205.micro
}

/** Un appareil sur la maquette. Le doigt a 14 de plus tout autour. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PastilleVue(p: Pastille, place: Modifier, attente: Boolean, onClick: () -> Unit, onLong: (() -> Unit)?) {
    val vue = LocalView.current
    val d = tailleDe(p).u
    Box(
        place.parSonMilieu().size(d + airPastille(d) * 2).semantics { contentDescription = p.nom; stateDescription = p.detail }
            .combinedClickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick, hapticFeedbackEnabled = false,
                onLongClick = onLong?.let { f -> { Haptics.long(vue); f() } }),
        contentAlignment = Alignment.Center,
    ) { RondPastille(p, d, Modifier.alpha(if (attente) .8f else 1f)) }
}

internal fun tailleDe(p: Pastille): Int = if (p.grande) 58 else 48
/** Ce que le doigt a de plus, tout autour d'une pastille de [d]. */
@Composable internal fun airPastille(d: Dp): Dp = maxOf(14.u, (48.dp - d) / 2)
/** Posée par son milieu, et non par son coin. */
internal fun Modifier.parSonMilieu(): Modifier = layout { m, k -> val x = m.measure(k); layout(0, 0) { x.place(-x.width / 2, -x.height / 2) } }

/** Le rond de verre d'un appareil ; allumé, il prend sa couleur et luit. */
@Composable
internal fun RondPastille(p: Pastille, d: Dp, modifier: Modifier = Modifier) {
    val c = Color(p.couleur.first, p.couleur.second, p.couleur.third)
    val part = work.igor.theme.partGlissante(if (p.allumee) 1f else 0f, 400)
    val portee = 38.u
    Box(modifier.size(d).drawBehind {
        val r = size.minDimension / 2; val x = part.value
        // Éteinte, son ombre ; allumée, sa lueur.
        if (x < 1f) drawCircle(Brush.radialGradient(.45f to Color.Black.copy(alpha = .42f * (1 - x)), 1f to Color.Transparent, center = center + Offset(0f, r * .35f), radius = r * 1.75f), r * 1.75f, center + Offset(0f, r * .35f))
        if (x > 0f) { val g = r + portee.toPx(); drawCircle(Brush.radialGradient(r / g * .9f to c.copy(alpha = .55f * x), (r / g + 1) / 2 to c.copy(alpha = .17f * x), 1f to c.copy(alpha = 0f), center = center, radius = g), g) }
    }.clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0xE0464646), Color(0xE81E1E1E)))).drawBehind {
        if (part.value > 0f) drawRect(Brush.radialGradient(listOf(Color(0xFFFFF3D8), c), center = Offset(size.width * .4f, size.height * .3f), radius = size.width * .92f), alpha = part.value)
    }.border(1.dp, Color.White.copy(alpha = if (p.allumee) 0f else .14f), CircleShape), contentAlignment = Alignment.Center) {
        Picto(trait(p.signe), if (p.allumee) Color(0xFF1A1408) else Color(0xFFD8D2C8), 26.u)
    }
}
