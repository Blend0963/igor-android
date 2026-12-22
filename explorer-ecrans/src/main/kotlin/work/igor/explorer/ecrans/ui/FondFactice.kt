package work.igor.explorer.ecrans.ui

import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.remember
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.StrokeCap
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.guidage.CouleursTrajet
import work.igor.explorer.ecrans.carte.FlechePosition
import work.igor.explorer.ecrans.carte.PointPosition
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas

/**
 * Les couleurs du sol de la carte factice, imitant Mapbox Standard à chaque lumière (croquis 119) : le jour et l'aube
 * dans son thème « faded » (gris clairs, peu saturés), le crépuscule mauve, la nuit bleu nuit. Des approximations à
 * l'œil, pas les vraies couleurs de Mapbox.
 */
private class SolFactice(
    val sol: String, val ilot: String, val rue: String, val grandAxe: String, val autoroute: String,
    val eau: String, val vegetation: String, val batimentHaut: String,
)

/** Le satellite (12 décembre 2026) : les photos ne se voient pas ici, un sol sombre de terre et de forêt suffit. */
private val SATELLITE = SolFactice("#2E3226", "#3A3B30", "#5A5A52", "#6E6A5E", "#7A7466", "#1E2A33", "#26361F", "#4A4A44")

private fun solFactice(e: Eclairage): SolFactice = when (e) {
    Eclairage.JOUR -> SolFactice("#E9E8E5", "#F2F1EE", "#FFFFFF", "#F5EEDC", "#EFDDB0", "#B7D0E2", "#D3E2CC", "#DDDAD4")
    Eclairage.AUBE -> SolFactice("#E5DEDE", "#EDE7E6", "#FBF7F5", "#F0E1D5", "#EACDB2", "#B2C4D8", "#CDD7C5", "#D9D0CF")
    Eclairage.CREPUSCULE -> SolFactice("#463A54", "#51435D", "#6C5C77", "#8A6D79", "#A57C6B", "#2D3350", "#3D4848", "#5C4D66")
    Eclairage.NUIT, Eclairage.AUTO -> SolFactice("#1D2640", "#232D4A", "#34406A", "#46507A", "#5C6189", "#111930", "#1B2B38", "#2B3556")
}

/**
 * Une carte dessinée (captures, et en attendant le moteur) : îlots, rues, eau, parc, un grand axe, une autoroute, aux
 * couleurs d'un sol Mapbox selon la lumière (ou sombre : [satellite]) ; le point de la position (PointPosition). En
 * [guidage] : le tracé vers l'arrivée dans les teintes de la carte (CouleursTrajet.Teintes, sa lueur dessous) et la
 * flèche de position (FlechePosition) au lieu du point. Rien de Mapbox.
 */
@Composable
fun FondFactice(
    eclairage: Eclairage = Eclairage.NUIT, modifier: Modifier = Modifier, position: Boolean = true, guidage: Boolean = false, satellite: Boolean = false,
    /** Un trajet en transports dessiné comme sur la carte (TrajetFactice.kt), dans la bande [zoneTransports] de la hauteur ; [ici] : le point bleu. */
    transports: work.igor.commun.explorer.DetailTransports? = null, zoneTransports: ClosedFloatingPointRange<Float> = 0.10f..0.48f,
    ici: work.igor.commun.explorer.PointGeo? = null,
) {
    // Dans Explorer, avec la carte factice (captures) : son reflet, pour le flou derrière le verre, calculé une fois.
    val carte = LocalCarteExplorer.current.let { (it as? work.igor.explorer.ecrans.carte.CarteSportive)?.vraie ?: it } as? work.igor.explorer.ecrans.carte.CarteFactice
    if (carte == null) { Canvas(modifier.fillMaxSize()) { dessineFondFactice(eclairage, position, guidage, satellite, transports, zoneTransports, ici) }; return }
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxSize()) {
        val l = constraints.maxWidth; val h = constraints.maxHeight
        val densite = androidx.compose.ui.platform.LocalDensity.current
        val reflet = remember(l, h, densite, eclairage, position, guidage, satellite, transports, zoneTransports, ici) {
            if (l <= 0 || h <= 0 || l == androidx.compose.ui.unit.Constraints.Infinity || h == androidx.compose.ui.unit.Constraints.Infinity) null
            else refletFactice(l, h, densite) { dessineFondFactice(eclairage, position, guidage, satellite, transports, zoneTransports, ici) }
        }
        androidx.compose.runtime.SideEffect { carte.montreReflet(reflet) }
        Canvas(Modifier.fillMaxSize()) { dessineFondFactice(eclairage, position, guidage, satellite, transports, zoneTransports, ici) }
    }
}

/** La carte d'Explorer, pour la carte dessinée (FondFactice) : elle y pose son reflet quand c'est la carte factice. */
internal val LocalCarteExplorer = androidx.compose.runtime.staticCompositionLocalOf<work.igor.explorer.ecrans.carte.Carte?> { null }

/**
 * Le reflet d'une carte dessinée de [l] × [h] pixels : le même [dessin] à 1/8, flouté et saturé comme le fera Mapbox
 * (Reflets, Flou). Rien si l'image ne peut pas se faire (une capture n'en dépend pas).
 */
private fun refletFactice(l: Int, h: Int, densite: androidx.compose.ui.unit.Density, dessin: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit): work.igor.explorer.ecrans.carte.RefletCarte? = runCatching {
    val k = work.igor.explorer.ecrans.carte.Reflets.REDUCTION
    val pl = (l / k).coerceAtLeast(1); val ph = (h / k).coerceAtLeast(1)
    val image = android.graphics.Bitmap.createBitmap(pl, ph, android.graphics.Bitmap.Config.ARGB_8888)
    androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(
        androidx.compose.ui.unit.Density(densite.density / k, densite.fontScale), androidx.compose.ui.unit.LayoutDirection.Ltr,
        androidx.compose.ui.graphics.Canvas(image.asImageBitmap()), Size(pl.toFloat(), ph.toFloat()), dessin,
    )
    work.igor.explorer.ecrans.carte.Reflets.floute(image, IntArray(pl * ph), work.igor.commun.theme.Flou(pl, ph), work.igor.explorer.ecrans.carte.Reflets.rayon(densite.density))
    work.igor.explorer.ecrans.carte.RefletCarte(image.asImageBitmap(), l, h)
}.getOrNull()

/** Le dessin de la carte factice (voir [FondFactice]). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.dessineFondFactice(
    eclairage: Eclairage, position: Boolean, guidage: Boolean, satellite: Boolean,
    transports: work.igor.commun.explorer.DetailTransports?, zoneTransports: ClosedFloatingPointRange<Float>, ici: work.igor.commun.explorer.PointGeo?,
) {
    val p = if (satellite) SATELLITE else solFactice(eclairage)
    val teintes = CouleursTrajet.Teintes.de(eclairage, satellite)
    run {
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
        drawPath(Path().apply { moveTo(w * .1f, h); cubicTo(w * .3f, h * .7f, w * .2f, h * .45f, w * .55f, h * .2f); cubicTo(w * .8f, h * .05f, w * .9f, 0f, w, -10f) },
            hex(p.grandAxe), style = Stroke(16.dp.toPx()))
        drawLine(hex(p.autoroute), Offset(-10f, h * .15f), Offset(w + 10f, h * .08f), 16.dp.toPx())
        val x = w * .5f; val yp = h * .62f
        if (transports != null) {
            dessineTransportsFactices(transports, eclairage == Eclairage.NUIT || eclairage == Eclairage.CREPUSCULE || satellite, zoneTransports, ici)
            return
        }
        if (guidage) {
            // Le tracé : de la flèche vers le haut, sa lueur dessous (largeur 2,2 fois, opacité 0,28, comme CarteMapbox).
            val trace = Path().apply { moveTo(x, yp); lineTo(x, h * .45f); cubicTo(x, h * .30f, w * .72f, h * .28f, w * .74f, -10f) }
            drawPath(trace, hex(teintes.lueur, 0.28f), style = Stroke(9.dp.toPx() * 2.2f, cap = StrokeCap.Round))
            drawPath(trace, hex(teintes.arrivee), style = Stroke(9.dp.toPx(), cap = StrokeCap.Round))
        }
        if (guidage && position) {
            val cote = FlechePosition.COTE_DP.dp.toPx()
            drawIntoCanvas { c -> c.nativeCanvas.save(); c.nativeCanvas.translate(x - cote / 2, yp - cote / 2); FlechePosition.dessine(c.nativeCanvas, cote); c.nativeCanvas.restore() }
        } else if (position) {
            drawIntoCanvas { PointPosition.dessine(it.nativeCanvas, x, yp, density) }
        }
    }
}
