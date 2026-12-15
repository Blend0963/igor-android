package work.igor.explorer.ecrans.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import work.igor.commun.explorer.DetailTransports
import work.igor.commun.explorer.Gares
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.ItineraireTransports
import work.igor.explorer.ecrans.carte.PointPosition
import work.igor.explorer.ecrans.etat.TransportsDuGuidage
import kotlin.math.cos
import kotlin.math.min

/**
 * Un trajet en transports sur la carte factice (captures) : comme CarteMapbox le dessine avec les couches
 * ITINERAIRE_TRANSPORTS et ARRETS_TRAJET (TransportsDuGuidage) — chaque ligne dans sa couleur sur son liseré, la
 * marche en pointillé, les stations en pastilles du mode, le nom de celles où l'on monte, descend ou change. Une
 * imitation à l'œil (pas la forme exacte des épingles de Mapbox), projetée dans la bande [zone] de la hauteur.
 */
internal fun DrawScope.dessineTransportsFactices(d: DetailTransports, sombre: Boolean, zone: ClosedFloatingPointRange<Float>, ici: PointGeo?) {
    val pts = ItineraireTransports.cadre(d)
    if (pts.isEmpty()) return
    val w = size.width; val h = size.height
    val kx = cos(Math.toRadians(pts.map { it.lat }.average()))
    val minX = pts.minOf { it.lon } * kx; val maxX = pts.maxOf { it.lon } * kx
    val minY = pts.minOf { it.lat }; val maxY = pts.maxOf { it.lat }
    val haut = h * zone.start; val bas = h * zone.endInclusive
    val marge = 46.dp.toPx()
    val echelle = min((w - 2 * marge) / (maxX - minX).coerceAtLeast(1e-6), (bas - haut - marge) / (maxY - minY).coerceAtLeast(1e-6))
    val cx = (minX + maxX) / 2; val cy = (minY + maxY) / 2
    fun ecran(p: PointGeo) = Offset((w / 2 + (p.lon * kx - cx) * echelle).toFloat(), ((haut + bas) / 2 - (p.lat - cy) * echelle).toFloat())

    ItineraireTransports.traits(d, sombre).forEach { t ->
        val o = t.points.map(::ecran)
        val path = androidx.compose.ui.graphics.Path().apply { moveTo(o[0].x, o[0].y); o.drop(1).forEach { lineTo(it.x, it.y) } }
        val l = t.largeur.dp.toPx()
        if (t.pointille) drawPath(path, hex(t.couleur), style = Stroke(l, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, l * 2.2f))))
        else {
            t.lisere?.let { drawPath(path, hex(it), style = Stroke(l * 1.75f, cap = StrokeCap.Round)) }
            drawPath(path, hex(t.couleur), style = Stroke(l, cap = StrokeCap.Round))
        }
    }
    val texte = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11.5f * density; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = android.graphics.Color.parseColor(if (sombre) "#F2F0EA" else "#1B1F29")
    }
    val halo = Paint(texte).apply { style = Paint.Style.STROKE; strokeWidth = 3f * density; color = android.graphics.Color.parseColor(if (sombre) "#10131C" else "#FFFFFF") }
    ItineraireTransports.arrets(d).sortedBy { it.principal }.forEach { a ->
        val c = ecran(a.position)
        if (!a.principal) {
            // Un arrêt traversé : la petite pastille de CarteMapbox (rayon RAYON_TRAVERSE_DP, filet clair), sans picto.
            val rt = TransportsDuGuidage.RAYON_TRAVERSE_DP.dp.toPx()
            drawCircle(hex(work.igor.commun.explorer.PaletteExplorer.TEXTE), rt + 1.dp.toPx(), c)
            drawCircle(hex(Gares.couleurEpingle(a.mode)), rt, c)
            return@forEach
        }
        val r = 11.dp.toPx()
        drawCircle(Color.White, r + 2.dp.toPx(), c)
        drawCircle(hex(Gares.couleurEpingle(a.mode)), r, c)
        Pictos.chemin(Gares.picto(a.mode))?.let { p ->
            val cote = r * 1.3f
            translate(c.x - cote / 2, c.y - cote / 2) { scale(cote / 24f, cote / 24f, Offset.Zero) { drawPath(p, Color.White) } }
        }
        a.titre?.let { t ->
            drawIntoCanvas { cv ->
                cv.nativeCanvas.drawText(t, c.x + r + 5.dp.toPx(), c.y + 4.dp.toPx(), halo)
                cv.nativeCanvas.drawText(t, c.x + r + 5.dp.toPx(), c.y + 4.dp.toPx(), texte)
            }
        }
    }
    // L'arrivée, et le point bleu.
    d.etapes.lastOrNull()?.trace?.lastOrNull()?.let { drawCircle(hex(Couleurs.trajetArrivee.enHex()), 7.dp.toPx(), ecran(it)); drawCircle(Color.White, 3.dp.toPx(), ecran(it)) }
    ici?.let { p -> val o = ecran(p); drawIntoCanvas { PointPosition.dessine(it.nativeCanvas, o.x, o.y, density) } }
}
