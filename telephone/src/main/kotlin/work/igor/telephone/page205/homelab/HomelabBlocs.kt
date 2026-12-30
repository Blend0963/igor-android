package work.igor.telephone.page205.homelab

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import work.igor.commun.homelab.BlocLab
import work.igor.commun.homelab.BlocsReseau
import work.igor.commun.homelab.VueBlocs
import work.igor.commun.maquette.Angle
import work.igor.telephone.maquette.LocalDessinMaquette
import work.igor.telephone.maquette.MaquetteGl
import work.igor.telephone.maquette.MaquettePrete
import work.igor.telephone.maquette.MaquetteVue
import work.igor.telephone.maquette.Projection
import work.igor.telephone.maquette.bordABord
import work.igor.telephone.page205.Carte
import work.igor.telephone.page205.LocalForme
import work.igor.telephone.page205.LocalMargesSocle
import work.igor.telephone.page205.Tons
import work.igor.telephone.page205.mots
import work.igor.telephone.page205.u
import work.igor.theme.animationsReduites
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Le réseau en blocs, dessiné par le moteur de la maquette (croquis 235). Le regard est fixe : le doigt touche un bloc, ou fait
 * défiler la page. Sans carte graphique, les mêmes blocs en liste.
 */
internal class Prets(val vue: VueBlocs, val choix: String?, val maquette: MaquettePrete)

@Composable
internal fun BlocsVue(v: VueBlocs, choix: String?, visible: Boolean, onBloc: (String) -> Unit) {
    val capture = LocalDessinMaquette.current != null
    if (!capture && (LocalInspectionMode.current || MaquetteGl.indisponible)) return ListeBlocs(v, onBloc)
    val f = LocalForme.current; val m = LocalMargesSocle.current
    // Toute la largeur ; la hauteur suit celle du socle, vu en biais. Déplié, il tient entier à gauche.
    val h = ((v.profond / v.large * 625 + 40).roundToInt()).u
    // Au-delà de ce qu'une carte graphique dessine d'un seul tenant (une soixantaine de machines) : la liste, sans en cacher une.
    if (h > 1400.dp) return ListeBlocs(v, onBloc)
    // Déplié, le socle reste à gauche pendant que la page défile : plus haut que l'écran, il défile dans sa place, sans rétrécir.
    val place = if (f.deplie) (f.hauteur - m.haut - m.bas).value.dp - 90.dp else h
    val p = prets(v, choix, visible, capture)
    val d = rememberScrollState()
    Box(Modifier.bordABord(28.u).then(if (h > place) Modifier.height(place).bordsFondus(d).verticalScroll(d) else Modifier).height(h)) {
        if (p == null) return@Box
        val circule = !capture && !animationsReduites() && p.vue.circule
        val lampes = remember(p.vue.cadre) { BlocsReseau.lampes(p.vue.cadre) }
        // Un autre socle, une autre surface : la fabrique d'une TextureView ne tourne qu'une fois.
        key(p.maquette) { MaquetteVue(
            p.maquette, remember(p.vue.zoom) { Angle(0f, BlocsReseau.INCLINE, p.vue.zoom) }, lampes, BlocsReseau.JOUR, 1f, visible, Modifier.fillMaxSize(), vif = BlocsReseau.VIF, vif2 = BlocsReseau.VIF2,
            change = p, gestes = false, mobiles = if (circule) remember(p) { { ms: Long -> p.vue.paquets(ms, p.choix) } } else null,
        ) { projection -> p.vue.blocs.forEach { b -> Etiquette3d(b, p, projection) { onBloc(b.id) } } } }
    }
}

/** Pose les blocs, un calcul à la fois. Il retient ce qui est vraiment posé, même si l'écran a déjà changé d'avis entre-temps. */
internal class AtelierBlocs {
    private val verrou = Mutex()
    private var pose: Prets? = null
    suspend fun pose(v: VueBlocs, choix: String?): Prets = withContext(Dispatchers.Default) {
        verrou.withLock {
            val avant = pose
            if (avant != null && avant.vue === v && avant.choix == choix) return@withLock avant
            val plan = v.plan(choix); val volumes = v.volumes(choix)
            val m = avant?.maquette?.takeIf { avant.vue.cadre == v.cadre }?.also { it.bouge(plan, volumes); it.ombres(plan) } ?: MaquettePrete(plan, BlocsReseau.PORTEE, volumes)
            Prets(v, choix, m).also { pose = it }
        }
    }
}

/** Les blocs calculés hors du fil de l'écran ; les précédents restent jusque-là. La lumière n'est refaite que si le socle change. */
@Composable
private fun prets(v: VueBlocs, choix: String?, visible: Boolean, capture: Boolean): Prets? {
    // Une capture ne bouge pas : ses paquets sont posés avec le reste.
    if (capture) return remember(v, choix) { Prets(v, choix, MaquettePrete(v.plan(choix), BlocsReseau.PORTEE, v.volumes(choix) + v.paquets(1200, choix))) }
    var p by remember { mutableStateOf<Prets?>(null) }
    val atelier = remember { AtelierBlocs() }
    LaunchedEffect(v, choix, visible) { if (visible) p = atelier.pose(v, choix) }
    return p
}

/** Le nom écrit sur le dessus du bloc, et la place où le doigt le touche (le bloc vu à l'écran, 48 dp au moins). */
@Composable
private fun Etiquette3d(b: BlocLab, p: Prets, projection: Projection, onClick: () -> Unit) {
    val z = p.vue.dessus(b, p.choix); val x0 = b.x - b.large / 2; val x1 = b.x + b.large / 2; val y0 = b.y - b.profond / 2; val y1 = b.y + b.profond / 2
    val pale = b.eteint || p.vue.loin(b.id, p.choix)
    Layout(modifier = Modifier.fillMaxSize(), content = {
        Dessus(b, true, pale, p); Dessus(b, false, pale, p)
        Box(Modifier.semantics { contentDescription = b.nom; stateDescription = listOfNotNull(b.pourcent?.let { "$it %" }, b.sous.ifEmpty { null }).joinToString(", ") }.clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick))
    }) { mesurables, c ->
        val coins = listOfNotNull(projection.ecran(x0, y0, z), projection.ecran(x1, y0, z), projection.ecran(x0, y1, z), projection.ecran(x1, y1, z), projection.ecran(x0, y1, BlocsReseau.SOCLE), projection.ecran(x1, y1, BlocsReseau.SOCLE))
        val centre = projection.ecran(b.x, b.y, z)
        layout(c.maxWidth, c.maxHeight) {
            if (centre == null || coins.size < 6) return@layout
            val g = coins.minOf { it.x }; val d = coins.maxOf { it.x }; val h = coins.minOf { it.y }; val bas = coins.maxOf { it.y }; val mini = 48.dp.toPx()
            val l = max(d - g, mini).roundToInt(); val k = max(bas - h, mini).roundToInt()
            // Un nom long s'écrit plus petit, à la largeur du dessus de son bloc, avant d'être coupé.
            val place = (projection.ecran(x1, b.y, z)?.x ?: d) - (projection.ecran(x0, b.y, z)?.x ?: g) - 8.dp.toPx()
            // Trop long encore : le nom d'abord, le pourcentage se lit sur sa jauge et dans sa fiche.
            val large = (place / PETIT).roundToInt().coerceAtLeast(1); val i = if (mesurables[0].maxIntrinsicWidth(Constraints.Infinity) > large) 1 else 0
            val t = mesurables[i].measure(Constraints(maxWidth = large)); val e = min(1f, place / t.width.coerceAtLeast(1))
            t.placeWithLayer((centre.x - t.width / 2f).roundToInt(), (centre.y - t.height / 2f).roundToInt()) { scaleX = e; scaleY = e }
            mesurables[2].measure(Constraints.fixed(l, k)).place(((g + d - l) / 2).roundToInt(), ((h + bas - k) / 2).roundToInt())
        }
    }
}

private const val PETIT = .7f

@Composable
private fun Dessus(b: BlocLab, part: Boolean, pale: Boolean, p: Prets) {
    val taille = if (b.fort) 25 else 22
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clearAndSetSemantics {}.alpha(if (p.vue.loin(b.id, p.choix)) .4f else if (b.eteint) .6f else 1f)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.u)) {
            Text(b.nom, style = mots(taille, Tons.clair, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (part) b.pourcent?.let { Text("$it %", style = mots(taille, if (b.alerte) Tons.ambre else Tons.gris), maxLines = 1) }
        }
        if (b.sous.isNotEmpty()) Text(b.sous, style = mots(18, if (b.alerte && !pale) Tons.ambre else Tons.doux), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Les mêmes blocs, sans carte graphique. */
@Composable
private fun ListeBlocs(v: VueBlocs, onBloc: (String) -> Unit) = Carte {
    v.blocs.forEachIndexed { i, b -> LigneLab(b.nom, null, listOfNotNull(b.pourcent?.let { "$it %" }, b.sous.ifEmpty { null }).joinToString(", "), if (b.alerte) Tons.ambre else if (b.eteint) Tons.pale else Color(0xFFC9C3B8), i == 0, { onBloc(b.id) }) }
}
