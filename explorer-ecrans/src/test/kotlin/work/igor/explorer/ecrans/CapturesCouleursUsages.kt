package work.igor.explorer.ecrans

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.PaletteUsages
import work.igor.commun.explorer.SelecteurThemePerso
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.SelecteurTheme

/*
 * Croquis 94 : les couleurs des thèmes par usage, prises dans la table de l'application (PaletteUsages, le miroir
 * d'igor-geo). Deux vues : le sélecteur de thèmes réel (rubans d'aperçu et pastille de lisibilité calculée par
 * l'application) et une petite carte fictive dessinée avec chaque palette (pas un rendu Mapbox).
 */
private val USAGES = listOf("conduite" to "Conduite", "ville" to "Ville", "randonnee" to "Randonnée", "transports" to "Transports")

private fun vignettesUsages() = SelecteurThemePerso.vignettes(
    USAGES.map { (u, n) -> Triple("depart:$u", "", PaletteUsages.theme(u, n)) }, emptyList(), sansStandard = true,
)

private fun col(s: String): Color = if (s.startsWith("rgba")) {
    val p = s.substringAfter("(").substringBefore(")").split(",").map { it.trim().toFloat() }
    Color(p[0] / 255f, p[1] / 255f, p[2] / 255f, p[3])
} else Color(android.graphics.Color.parseColor(s))

/** Une petite carte fictive à la palette d'un usage : sol, bois, eau, ville, rues, autoroute, rail, chemin, itinéraire. */
@Composable
private fun MiniCarte(usage: String, variante: String, modifier: Modifier) {
    val c = PaletteUsages.palette(usage, variante)!!
    val k = { key: String -> col(c.getValue(key)) }
    val traceEp = (PaletteUsages.TAILLES.getValue(usage)["trace_px"] ?: 7.0).toFloat()
    Canvas(modifier) {
        val w = size.width; val h = size.height
        drawRect(k("earth"))
        drawPath(Path().apply { moveTo(0f, 0f); lineTo(w * .45f, 0f); lineTo(w * .35f, h * .35f); lineTo(0f, h * .42f); close() }, k("wood"))
        drawRect(k("urban"), Offset(w * .4f, h * .3f), Size(w * .6f, h * .4f))
        drawRect(k("park"), Offset(w * .55f, h * .45f), Size(w * .14f, h * .1f))
        for (i in 0 until 6) for (j in 0 until 4) if ((i + j) % 3 != 0)
            drawRect(k(if (i % 2 == 0) "bld" else "bld2"), Offset(w * (.43f + i * .09f), h * (.33f + j * .09f)), Size(w * .05f, h * .05f))
        for (i in 0..6) drawLine(k("minor"), Offset(w * (.42f + i * .09f), h * .3f), Offset(w * (.42f + i * .09f), h * .7f), 2.dp.toPx())
        drawPath(Path().apply { moveTo(0f, h * .82f); cubicTo(w * .3f, h * .76f, w * .6f, h * .9f, w, h * .8f) }, k("water"), style = Stroke(7.dp.toPx()))
        drawPath(Path().apply { moveTo(w * .05f, h * .55f); cubicTo(w * .15f, h * .4f, w * .25f, h * .25f, w * .3f, h * .05f) }, k("path"),
            style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))))
        drawLine(k("rail"), Offset(0f, h * .62f), Offset(w, h * .5f), 2.5.dp.toPx())
        drawLine(k("major"), Offset(0f, h * .74f), Offset(w, h * .68f), 5.dp.toPx(), cap = StrokeCap.Round)
        drawLine(k("hwcase"), Offset(w * .2f, 0f), Offset(w, h * .18f), 9.dp.toPx())
        drawLine(k("hw"), Offset(w * .2f, 0f), Offset(w, h * .18f), 6.dp.toPx())
        val it = Path().apply { moveTo(w * .62f, h); lineTo(w * .64f, h * .71f); lineTo(w * .9f, h * .67f); lineTo(w * .85f, h * .14f) }
        drawPath(it, k("trace_case"), style = Stroke((traceEp + 3f).dp.toPx() / 2, cap = StrokeCap.Round))
        drawPath(it, k("trace"), style = Stroke(traceEp.dp.toPx() / 2, cap = StrokeCap.Round))
        drawCircle(k("position_halo"), 8.dp.toPx(), Offset(w * .63f, h * .86f))
        drawCircle(k("position"), 6.dp.toPx(), Offset(w * .63f, h * .86f))
        drawCircle(k("radar"), 5.dp.toPx(), Offset(w * .6f, h * .1f))
        drawCircle(k("pin"), 5.dp.toPx(), Offset(w * .2f, h * .6f))
    }
}

@Composable
private fun Planche(colonnes: Boolean) {
    val titre = TextStyle(color = Couleurs.texte, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    Column(Modifier.fillMaxSize().background(Couleurs.fond).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (v in listOf("nuit", "jour")) {
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((u, n) in USAGES) Column(Modifier.weight(1f)) {
                    Text("$n · $v", style = titre)
                    MiniCarte(u, v, Modifier.fillMaxWidth().weight(1f).padding(top = 3.dp))
                }
            }
        }
        if (colonnes) Box(Modifier.weight(1.2f)) { SelecteurTheme(vignettesUsages(), "depart:conduite", Modifier.fillMaxSize()) }
    }
}

abstract class CapturesCouleursUsages(config: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config)

    /** Les quatre palettes, nuit et jour, et le sélecteur réel (rubans d'aperçu, pastille « lisible »). */
    @Test fun palettes() = paparazzi.snapshot { Planche(colonnes = true) }
}

class CouleursUsagesTelephoneShots : CapturesCouleursUsages(DeviceConfig.PIXEL_5)

class CouleursUsages1024Shots : CapturesCouleursUsages(DeviceConfig.NEXUS_7.copy(
    screenWidth = 1024, screenHeight = 600, xdpi = 160, ydpi = 160, density = Density.MEDIUM, orientation = ScreenOrientation.LANDSCAPE,
))

class CouleursUsages1280Shots : CapturesCouleursUsages(DeviceConfig.NEXUS_7.copy(
    screenWidth = 1280, screenHeight = 720, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE,
))
