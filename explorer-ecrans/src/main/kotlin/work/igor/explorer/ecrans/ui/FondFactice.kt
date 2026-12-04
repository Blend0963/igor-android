package work.igor.explorer.ecrans.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.PaletteExplorer

/**
 * Une carte dessinée (captures, et en attendant le moteur) : îlots, rues, eau, parc et ses arbres, voie ferrée, un grand axe, une autoroute,
 * aux couleurs de la palette ; le point rouge de la position. Rien de Mapbox.
 */
@Composable
fun FondFactice(eclairage: Eclairage = Eclairage.NUIT, modifier: Modifier = Modifier, position: Boolean = true) {
    val p = PaletteExplorer.sol(eclairage)
    Canvas(modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        drawRect(hex(p.sol))
        val cellule = 92.dp.toPx()
        var y = -cellule
        var rang = 0
        while (y < h + cellule) {
            var x = -cellule + (rang % 2) * 18.dp.toPx()
            while (x < w + cellule) {
                drawRoundRect(hex(p.ilot), Offset(x + 10.dp.toPx(), y + 10.dp.toPx()), Size(cellule - 20.dp.toPx(), cellule - 20.dp.toPx()),
                    androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
                if (((x / cellule).toInt() + rang) % 3 == 0) drawRect(hex(p.batimentHaut), Offset(x + 24.dp.toPx(), y + 22.dp.toPx()), Size(cellule * 0.4f, cellule * 0.35f))
                x += cellule
            }
            y += cellule; rang++
        }
        var ly = 0f
        while (ly < h) { drawLine(hex(p.rue), Offset(0f, ly), Offset(w, ly), (if ((ly / cellule).toInt() % 4 == 0) 12 else 6).dp.toPx()); ly += cellule }
        var lx = 0f
        while (lx < w) { drawLine(hex(p.rue), Offset(lx, 0f), Offset(lx, h), (if ((lx / cellule).toInt() % 3 == 0) 12 else 6).dp.toPx()); lx += cellule }
        // L'eau, un parc.
        drawPath(Path().apply {
            moveTo(0f, h * .30f); cubicTo(w * .3f, h * .26f, w * .55f, h * .38f, w, h * .31f); lineTo(w, h * .36f)
            cubicTo(w * .55f, h * .43f, w * .3f, h * .31f, 0f, h * .35f); close()
        }, hex(p.eau))
        drawPath(Path().apply { moveTo(w * .08f, h * .58f); lineTo(w * .30f, h * .56f); lineTo(w * .33f, h * .70f); lineTo(w * .12f, h * .73f); close() }, hex(p.vegetation))
        // Les arbres du parc, et une voie ferrée (croquis 65 : ils se distinguent des rues).
        for ((ax, ay) in listOf(.13f to .61f, .19f to .60f, .25f to .59f, .16f to .66f, .23f to .65f, .28f to .67f, .18f to .70f))
            drawCircle(hex(p.arbres), 7.dp.toPx(), Offset(w * ax, h * ay))
        drawLine(hex(p.rail), Offset(-10f, h * .86f), Offset(w + 10f, h * .80f), 3.dp.toPx(),
            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(14.dp.toPx(), 6.dp.toPx())))
        drawPath(Path().apply { moveTo(w * .1f, h); cubicTo(w * .3f, h * .7f, w * .2f, h * .45f, w * .55f, h * .2f); cubicTo(w * .8f, h * .05f, w * .9f, 0f, w, -10f) },
            hex(p.grandAxe), style = Stroke(16.dp.toPx()))
        drawLine(hex(p.autoroute), Offset(-10f, h * .15f), Offset(w + 10f, h * .08f), 16.dp.toPx())
        if (position) {
            val c = Offset(w * .5f, h * .62f)
            drawCircle(hex(PaletteExplorer.ROUGE, 0x30 / 255f), 21.dp.toPx(), c)
            drawCircle(hex(PaletteExplorer.TEXTE), 12.dp.toPx(), c)
            drawCircle(hex(PaletteExplorer.ROUGE), 9.dp.toPx(), c)
        }
    }
}
