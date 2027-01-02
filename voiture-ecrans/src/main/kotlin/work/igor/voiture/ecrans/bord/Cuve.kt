package work.igor.voiture.ecrans.bord

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin
import work.igor.voiture.can.JaugeBord
import work.igor.voiture.ecrans.Mot
import work.igor.theme.Lettres
import work.igor.voiture.ecrans.Textes
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.lettres

/** La cuve du croquis 251, dans son repère de 470 × 560 : le fond à 528, le plein à 78. */
private const val LARGE = 470f
private const val HAUTE = 560f
private const val FOND = 528f
private const val PLEINE = 450f
private const val CUVE = "M70 78H330C366 78 388 100 388 136V470C388 506 366 528 330 528H70C34 528 12 506 12 470V136C12 100 34 78 70 78Z"
private val VERRE = Brush.horizontalGradient(0f to Color(0x2BFFFFFF), 0.18f to Color(0x05FFFFFF), 0.86f to Color.Transparent, 1f to Color(0x1CFFFFFF), startX = 12f, endX = 388f)
private val BORD = Color(0xFF6A665F)
/** Abscisse, vitesse (par seconde), rayon, départ : des bulles posées une fois pour toutes. */
private val BULLES = List(12) { i -> floatArrayOf(40f + i * 97 % 320, 30f + i * 31 % 50, 2f + i * 13 % 40 / 10f, i * 137f % 400) }

/**
 * Le réservoir : [litres] dedans, toujours approchés ; null : niveau inconnu, la cuve reste vide. [depuis] : il se remplit de ce
 * niveau au nouveau, une fois. [pose] : sans mouvement.
 */
@Composable
internal fun Cuve(litres: Double?, depuis: Double?, pose: Boolean, modifier: Modifier = Modifier) {
    val vise = ((litres ?: 0.0) / JaugeBord.RESERVOIR_L).toFloat().coerceIn(0f, 0.98f)
    val niveau = remember { Animatable(if (pose || depuis == null) vise else (depuis / JaugeBord.RESERVOIR_L).toFloat().coerceIn(0f, 0.98f)) }
    val premier = remember { booleanArrayOf(depuis != null) }
    LaunchedEffect(vise, pose) {
        if (pose) niveau.snapTo(vise) else niveau.animateTo(vise, if (premier[0]) tween(5_000, 800, FastOutSlowInEasing) else tween(600))
        premier[0] = false
    }
    var temps by remember { mutableFloatStateOf(0.6f) }
    // Trente images par seconde suffisent à une vague, sur la puce de l'autoradio.
    if (!pose) LaunchedEffect(Unit) { var avant = 0L; while (true) withFrameMillis { t -> if (avant == 0L || t - avant >= 32) { if (avant != 0L) temps += (t - avant) / 1000f; avant = t } } }
    val montre by remember(litres == null) { derivedStateOf { if (litres == null) null else Math.round(niveau.value * JaugeBord.RESERVOIR_L).toInt() } }
    val forme = remember { PathParser().parsePathString(CUVE).toPath() }
    val vague = remember { Path() }
    BoxWithConstraints(modifier, Alignment.Center) {
        val k = minOf(maxWidth / LARGE.dp, maxHeight / HAUTE.dp)
        fun d(v: Float): Dp = (v * k).dp
        Box(Modifier.size(d(LARGE), d(HAUTE)).semantics { contentDescription = litres?.let { "Réservoir, environ ${Textes.nombre(it)} litres" } ?: "Réservoir, niveau inconnu" }) {
            Canvas(Modifier.size(d(LARGE), d(HAUTE))) { scale(size.width / LARGE, size.height / HAUTE, Offset.Zero) { cuve(forme, vague, niveau.value, temps, litres != null, niveau.isRunning && depuis != null) } }
            for ((q, t) in listOf(1 to "1/4", 2 to "1/2", 3 to "3/4")) Mot(t, 19f, Tons.gris, modifier = Modifier.offset(d(402f), d(FOND - PLEINE * q / 4) - 12.dp))
            Mot("réserve", 19f, Tons.or, modifier = Modifier.offset(d(402f), d(FOND - PLEINE * 0.1f) - 12.dp))
            Box(Modifier.width(d(400f)).offset(y = d(255f)), Alignment.Center) {
                // Lisible sur le carburant clair comme sur la cuve vide.
                val ombre = Shadow(Color(0xCC000000), Offset(0f, 3f), 18f)
                Text(buildAnnotatedString {
                    withStyle(SpanStyle(fontFamily = Lettres.rubik, fontWeight = FontWeight.Light, fontSize = 104.sp)) { append(montre?.toString() ?: Textes.VIDE) }
                    if (montre != null) withStyle(SpanStyle(fontSize = 30.sp)) { append(" L ≈") }
                }, maxLines = 1, softWrap = false, style = lettres(104f, interligne = 1f).copy(shadow = ombre))
            }
        }
    }
}

private fun DrawScope.cuve(forme: Path, vague: Path, niveau: Float, t: Float, connu: Boolean, remplit: Boolean) {
    drawPath(GOULOT, Color(0xFF242423)); drawPath(GOULOT, Color(0xFF55524D), style = Stroke(3f))
    drawRoundRect(Color(0xFF3C3A37), Offset(250f, 16f), Size(96f, 20f), CornerRadius(10f))
    drawPath(forme, Color(0xFF1B1B1B))
    val bas = niveau < 0.1f
    val haut = if (bas) Color(0xFFE8963A) else Color(0xFFF2C56C); val fond = if (bas) Color(0xFF8A4A12) else Color(0xFFA8701F)
    if (connu) clipPath(forme) {
        val y = FOND - PLEINE * niveau; val a = if (remplit) 9f else 4f
        if (remplit) drawRoundRect(haut.copy(alpha = 0.85f), Offset(288f, 30f), Size(20f, 500f), CornerRadius(10f))
        vague.pose(y - 4, -t * 1.5f + 1, a, 58f); drawPath(vague, Color(0x8CC98D34))
        vague.pose(y, t * 2, a, 46f); drawPath(vague, Brush.verticalGradient(listOf(haut, fond), y, FOND))
        for (b in BULLES) {
            val h = (b[3] + t * b[1]) % (FOND - y).coerceAtLeast(1f)
            drawCircle(Color.White.copy(alpha = if (remplit) 0.36f else 0.10f), b[2], Offset(b[0] + sin(t * 2 + b[3]) * 5, FOND - h))
        }
    }
    drawLine(Tons.or, Offset(14f, FOND - PLEINE * 0.1f), Offset(386f, FOND - PLEINE * 0.1f), 2f, pathEffect = POINTILLES)
    drawPath(forme, VERRE); drawPath(forme, BORD, style = Stroke(4f))
    for ((q, l) in listOf(1 to 26f, 2 to 40f, 3 to 26f)) { val y = FOND - PLEINE * q / 4; drawLine(Color(0x44FFFFFF), Offset(388 - l, y), Offset(388f, y), 2f) }
}

private val GOULOT = PathParser().parsePathString("M258 78V44a14 14 0 0114-14h52a14 14 0 0114 14v40").toPath()
private val POINTILLES = PathEffect.dashPathEffect(floatArrayOf(3f, 8f))

/** La surface : une sinusoïde d'amplitude [a], puis le fond. */
private fun Path.pose(y: Float, phase: Float, a: Float, longueur: Float) {
    reset(); moveTo(0f, y + sin(phase) * a)
    var x = 10f
    while (x <= 400f) { lineTo(x, y + sin((x / longueur + phase) % (2 * PI.toFloat())) * a); x += 10f }
    lineTo(400f, HAUTE); lineTo(0f, HAUTE); close()
}
