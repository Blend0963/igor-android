package work.igor.explorer.ecrans.bloc

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import work.igor.commun.explorer.Distance
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.bloc.FamilleBloc
import work.igor.commun.explorer.bloc.ReperesBloc
import work.igor.commun.explorer.bloc.SceneBloc
import work.igor.explorer.ecrans.ui.Texte

/*
 * Ce qui se pose sur la carte de la maquette (croquis 200) : la brume du haut, la Terre qui s'arrondit, les noms sur leur
 * tige et la position. Tout lit la vue de la dernière image dessinée, au placement ou au dessin seulement : la carte bouge,
 * rien n'est recomposé.
 */

private val BRUME = Color(0xFF2B2A29)

/** La brume du haut, d'un bord à l'autre et jusqu'à rien : elle ne s'arrête derrière aucune barre. */
@Composable
internal fun VoileDuHaut(pilote: PiloteBloc) = Canvas(Modifier.fillMaxSize()) {
    val a = pilote.voile.toFloat()
    if (a <= 0.002f) return@Canvas
    val h = size.height * if (pilote.scene == SceneBloc.EXPLORER) 0.13f else 0.46f
    drawRect(Brush.verticalGradient(0f to BRUME, 0.18f to BRUME, 1f to BRUME.copy(alpha = 0f), startY = 0f, endY = h), size = Size(size.width, h), alpha = a)
}

/** La Terre vue de loin : une lumière en haut à gauche, l'ombre au bord. */
@Composable
internal fun Bille(pilote: PiloteBloc) = Canvas(Modifier.fillMaxSize()) {
    val v = pilote.vue.value ?: return@Canvas
    val a = ((3.6 - v.zoom) / 1.6).coerceIn(0.0, 1.0).toFloat()
    if (a <= 0f) return@Canvas
    val d = 1.5 * v.hauteur; val g = 512 * 2.0.pow(v.zoom) / (2 * PI) / cos(Math.toRadians(v.centre.lat))
    val r = (g * d / sqrt((d + g) * (d + g) - g * g)).dp.toPx()
    val m = v.milieu; val c = Offset(m.x.dp.toPx(), m.y.dp.toPx())
    // « circle at 34% 26% » du croquis : jusqu'au coin le plus loin de la boîte de la Terre.
    val foyer = Offset(c.x - 0.32f * r, c.y - 0.48f * r)
    val loin = r * sqrt(1.32f * 1.32f + 1.48f * 1.48f)
    drawCircle(Brush.radialGradient(0f to Color(1f, .941f, .843f, .2f), .42f to Color(0x00000000), .96f to Color.Black.copy(alpha = .6f), center = foyer, radius = loin), r, c, alpha = a)
}

/** Les noms posés sur la carte, 12 dp au-dessus de leur point, serrés dans la place libre. */
@Composable
internal fun NomsSurCarte(pilote: PiloteBloc, onNom: (NomPose) -> Unit) {
    val noms = pilote.noms
    Layout({
        for (n in noms) key(n.nom, n.position) { Nom(n, pilote, onNom) }
    }, Modifier.fillMaxSize()) { mesurables, c ->
        val libre = Constraints()
        val poses = mesurables.map { it.measure(libre) }
        layout(c.maxWidth, c.maxHeight) {
            val v = pilote.vue.value ?: return@layout
            val (g, _, d, _) = pilote.camera.zone()
            // Du plus loin au plus proche : le nom de devant passe par-dessus.
            poses.forEachIndexed { i, p ->
                val e = v.ecran(noms[i].position) ?: return@forEachIndexed
                val l = p.width / 2f; val gauche = g.dp.toPx() + l; val droite = d.dp.toPx() - l
                val x = e.x.dp.toPx().let { if (droite > gauche) it.coerceIn(gauche, droite) else it }
                // La boîte du nom porte sa tige (11 dp) sous elle ; le point est 1 dp plus bas.
                val haut = e.y.dp.toPx() - 42.dp.toPx()
                pilote.boite(noms[i], (x - l).toDp().value.toDouble(), haut.toDp().value.toDouble(), (x + l).toDp().value.toDouble(), e.y)
                p.placeWithLayer((x - l).roundToInt(), haut.roundToInt(), zIndex = e.y.toFloat())
            }
        }
    }
}

@Composable
private fun Nom(n: NomPose, pilote: PiloteBloc, onNom: (NomPose) -> Unit) {
    val la by remember(n) { derivedStateOf { pilote.montre(n) } }
    val alpha = animateFloatAsState(if (la) 1f else 0f, tween(200), label = "nom")
    val famille = n.lieu?.let { FamilleBloc.de(it) ?: pilote.famille }
    val k = famille?.couleur ?: if (pilote.scene == SceneBloc.EXPLORER && n.descend != null) Color(0xFFFFBE6E) else Color(0xFF25A9DC)
    val choisi = n.but || n.lieu != null && n.lieu.id == pilote.choisi?.id
    Row(
        Modifier.graphicsLayer { this.alpha = alpha.value; compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha }.height(30.dp)
            .drawBehind {
                // La tige, sous le milieu du nom.
                drawRect(k, Offset(size.width / 2 - .75.dp.toPx(), size.height), Size(1.5.dp.toPx(), 11.dp.toPx()))
                drawRoundRect(NOM, cornerRadius = CornerRadius(size.height / 2))
            }
            .then(if (choisi) Modifier.contour() else Modifier)
            // Pas de geste ici : le doigt va à la carte, qui glisse depuis un nom comme ailleurs et rend le toucher (PiloteBloc.touche).
            .semantics(mergeDescendants = true) { if (la) { role = Role.Button; onClick { onNom(n); true } } }
            .padding(start = 8.dp, end = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (famille != null) Trait(pictoDe(famille), k, 16.dp, lettre = 13.sp)
        Texte(ReperesBloc.court(n.nom), CLAIR, 13.5.sp, if (famille == null) Modifier.padding(start = 3.dp) else Modifier, FontWeight.Medium, lignes = 1)
    }
}

/** Le contour clair du lieu choisi, 2 dp autour. */
private fun Modifier.contour() = drawBehind {
    val e = 1.5.dp.toPx(); val m = 2.dp.toPx() + e / 2
    drawRoundRect(CLAIR, Offset(-m, -m), Size(size.width + 2 * m, size.height + 2 * m), CornerRadius(size.height / 2 + m), style = Stroke(e))
}

/** Où l'on est, hors guidage : le point bleu, qui glisse d'un relevé au suivant. */
@Composable
internal fun PositionSurCarte(pilote: PiloteBloc, position: PointGeo?) {
    if (position == null || pilote.scene == SceneBloc.GUIDAGE) return
    var de by remember { mutableStateOf(position) }
    var vers by remember { mutableStateOf(position) }
    val part = remember { Animatable(1f) }
    fun ici(): PointGeo { val x = part.value; return PointGeo(de.lat + (vers.lat - de.lat) * x, de.lon + (vers.lon - de.lon) * x) }
    LaunchedEffect(position) {
        val d = Distance.metres(vers, position)
        if (d < 2) return@LaunchedEffect
        de = ici(); vers = position
        if (d > 200) part.snapTo(1f) else { part.snapTo(0f); part.animateTo(1f, tween(900, easing = LinearEasing)) }
    }
    Canvas(Modifier.fillMaxSize()) {
        val v = pilote.vue.value ?: return@Canvas
        val p = ici()
        if (v.zoom <= 9 || !pilote.surLeCarre(p)) return@Canvas
        val e = v.ecran(p) ?: return@Canvas
        val c = Offset(e.x.dp.toPx(), e.y.dp.toPx())
        drawCircle(Color(0x4025A9DC), 17.dp.toPx(), c); drawCircle(Color.White, 9.dp.toPx(), c); drawCircle(Color(0xFF25A9DC), 6.dp.toPx(), c)
    }
}
