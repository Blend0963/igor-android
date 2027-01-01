package work.igor.frise

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import work.igor.commun.guidage.frise.IconeFrise
import work.igor.commun.guidage.frise.TeinteFrise

/*
 * Les icônes de la frise (croquis 79) : une par sorte, sur une grille de 24, dessinées pour Igor (aucune n'est reprise
 * d'un jeu d'icônes ni d'une application), sans aucun caractère ni émoji. Chacune est faite de pleins et de traits
 * (bouts ronds) de la couleur de l'icône, et de « creux » de la couleur du fond (l'objectif du radar, la vitre de la
 * pompe…). Les chemins sont lus une fois et gardés.
 */

private class Morceau(val chemin: Path, val trait: Float?, val creux: Boolean, val bout: StrokeCap = StrokeCap.Round)

private fun d(s: String): Path = PathParser().parsePathString(s).toPath()
private fun rect(x: Float, y: Float, w: Float, h: Float, r: Float) = Path().apply { addRoundRect(RoundRect(Rect(x, y, x + w, y + h), CornerRadius(r))) }
private fun rond(cx: Float, cy: Float, r: Float) = Path().apply { addOval(Rect(cx - r, cy - r, cx + r, cy + r)) }
private fun plein(p: Path, creux: Boolean = false) = Morceau(p, null, creux)
private fun trait(p: Path, e: Float, creux: Boolean = false, bout: StrokeCap = StrokeCap.Round) = Morceau(p, e, creux, bout)

object IconesFrise {
    private val traces: Map<IconeFrise, List<Morceau>> by lazy {
        val voitures = listOf(
            plein(rect(2.5f, 10f, 9f, 6.5f, 2f)), plein(rect(12.5f, 10f, 9f, 6.5f, 2f)),
            plein(rond(5f, 17.4f, 1.6f)), plein(rond(9f, 17.4f, 1.6f)), plein(rond(15f, 17.4f, 1.6f)), plein(rond(19f, 17.4f, 1.6f)),
            trait(d("M4 10l1.2-3h3.6l1.2 3M14 10l1.2-3h3.6l1.2 3"), 1.6f),
        )
        mapOf(
            IconeFrise.Radar to listOf(
                plein(rect(3.5f, 8f, 13f, 9f, 2.2f)), plein(d("M16.5 10.5l4-2.2v8.4l-4-2.2z")), plein(rond(10f, 12.5f, 2.4f), creux = true),
                plein(rect(6f, 5.2f, 5f, 2.3f, 1f)),
            ),
            IconeFrise.Station to listOf(
                plein(rect(4.5f, 4f, 9.5f, 16f, 1.8f)), plein(rect(6.5f, 6.2f, 5.5f, 4.2f, 0.8f), creux = true),
                trait(d("M14 9h2.2a1.6 1.6 0 0 1 1.6 1.6v6.2a1.3 1.3 0 0 0 2.6 0V8.5L18 6"), 1.9f), plein(rect(3f, 18.6f, 12.5f, 2.2f, 1f)),
            ),
            IconeFrise.Bouchon to voitures,
            IconeFrise.Ralenti to voitures,
            IconeFrise.Peage to listOf(
                plein(d("M2.5 8.5L6.5 5l4 3.5V20h-8z")), plein(rect(4.6f, 10f, 3.8f, 3.4f, 0.6f), creux = true), plein(rect(10.5f, 11f, 11f, 3.4f, 1.2f)),
                trait(d("M13.8 11.2v3M17.6 11.2v3"), 1.6f, creux = true, bout = StrokeCap.Butt), plein(rect(1.5f, 19f, 10f, 2f, 0.8f)),
            ),
            // Croquis 247 : au trait, comme dessinées sur la planche.
            IconeFrise.Accident to listOf(trait(d("M4 15l1.5-4.5h6L14 15M4 15h10v3.5H4zM6 18.5V20M12 18.5V20M17 4l-1.5 4M20.5 6.5l-3.5 3M21 11.5h-4"), 1.7f)),
            IconeFrise.Danger to listOf(trait(d("M12 3.5l9 16H3zM12 10v4.5M12 17v0.3"), 1.7f)),
            IconeFrise.Panne to listOf(trait(d("M5 16l1.5-5h11L19 16v3H5zM7 19v1.5M17 19v1.5M9 7.5h6M12 4.5v3"), 1.7f)),
            IconeFrise.Ferme to listOf(trait(d("M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17zM7.5 12h9"), 1.7f)),
            IconeFrise.Voie to listOf(trait(d("M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17zM7.5 12h9"), 1.7f)),
            IconeFrise.Travaux to listOf(trait(d("M5 20h14M8 20l3-15h2l3 15M9.2 14h5.6"), 1.7f)),
            IconeFrise.Aire to listOf(trait(d("M7 20V4h6a4.5 4.5 0 0 1 0 9H7"), 2f)),
            IconeFrise.Etape to listOf(trait(d("M6 21V4"), 2.2f), plein(d("M7 4.5h11l-2.5 4 2.5 4H7z"))),
            IconeFrise.Arrivee to listOf(
                trait(d("M6 21V4"), 2.2f), plein(d("M7 4.5h12v8H7z")),
                plein(d("M7 4.5h3v2.7H7zM13 4.5h3v2.7h-3zM10 7.2h3v2.6h-3zM16 7.2h3v2.6h-3zM7 9.8h3v2.7H7zM13 9.8h3v2.7h-3z"), creux = true),
            ),
            IconeFrise.Suite to listOf(trait(d("M9 6l6 6-6 6"), 2.6f)),
            IconeFrise.Brouillard to listOf(
                trait(d("M6.5 10.5a5.5 5.5 0 0 1 10.6-1.6A3.6 3.6 0 0 1 19.5 12"), 2f), trait(d("M3.5 14.5h17M5.5 18h13M7.5 21.3h9"), 2f),
            ),
            IconeFrise.Pluie to listOf(
                plein(d("M6 13.5a4 4 0 0 1 .6-7.9 5.6 5.6 0 0 1 10.6 1.2A3.4 3.4 0 0 1 18.5 13.5z")),
                trait(d("M8 16.3l-1.2 3.4M12.5 16.3l-1.2 3.4M17 16.3l-1.2 3.4"), 2f),
            ),
            IconeFrise.Neige to listOf(
                trait(d("M12 3v18M4.2 7.5l15.6 9M4.2 16.5l15.6-9"), 2f), trait(d("M9.6 4.6L12 6.6l2.4-2M9.6 19.4L12 17.4l2.4 2"), 2f),
            ),
            IconeFrise.Verglas to listOf(
                trait(d("M12 2.8v10.4M7.5 5.4l9 5.2M7.5 10.6l9-5.2"), 1.8f),
                trait(d("M3 18.2c2 0 2-1.6 4.5-1.6s2.5 1.6 4.5 1.6 2-1.6 4.5-1.6 2.5 1.6 4.5 1.6"), 2.2f), trait(d("M3 21.4h18"), 2f),
            ),
            IconeFrise.Vent to listOf(trait(d("M3 9h11a3 3 0 1 0-3-3M3 13.5h15a3 3 0 1 1-3 3M3 18h7"), 2.1f)),
            IconeFrise.Orage to listOf(
                trait(d("M6 13a4 4 0 0 1 .6-7.9 5.6 5.6 0 0 1 10.6 1.2A3.4 3.4 0 0 1 18.5 13"), 2f),
                plein(d("M12.8 11l-3.6 5.6h3.2l-1.6 5.4 5-7h-3.4l1.8-4z")),
            ),
        )
    }

    /** L'icône [i] dans un carré de [taille] px posé en [coin] : en [k], ses creux en [fond]. */
    fun DrawScope.dessine(i: IconeFrise, k: Color, fond: Color, coin: Offset, taille: Float) {
        val morceaux = traces[i] ?: return
        translate(coin.x, coin.y) {
            scale(taille / 24f, pivot = Offset.Zero) {
                for (m in morceaux) {
                    val c = if (m.creux) fond else k
                    if (m.trait == null) drawPath(m.chemin, c) else drawPath(m.chemin, c, style = Stroke(m.trait, cap = m.bout, join = StrokeJoin.Round))
                }
            }
        }
    }

    /**
     * Une pastille (croquis 79) : pleine de la teinte de [i], cerclée de sombre ([contour] px), l'icône sombre dessus.
     * Ronde pour la route, carrée arrondie pour la météo.
     */
    fun DrawScope.pastille(i: IconeFrise, centre: Offset, rayon: Float, contour: Float, alpha: Float = 1f) {
        val k = teinteIgor(i.teinte).copy(alpha = alpha)
        val sombre = CouleursFrise.fond.copy(alpha = alpha)
        if (i.meteo) {
            val r = rayon + contour / 2
            drawRoundRect(sombre, Offset(centre.x - r, centre.y - r), Size(2 * r, 2 * r), CornerRadius(r * 0.42f))
            drawRoundRect(k, Offset(centre.x - rayon + contour / 2, centre.y - rayon + contour / 2), Size(2 * rayon - contour, 2 * rayon - contour), CornerRadius(rayon * 0.36f))
        } else {
            drawCircle(sombre, rayon + contour / 2, centre)
            drawCircle(k, rayon - contour / 2, centre)
        }
        val t = rayon * 1.25f
        dessine(i, sombre, k, Offset(centre.x - t / 2, centre.y - t / 2), t)
    }
}

/** L'icône seule (vignettes, légende), en [couleur], ses creux en [fond]. */
@Composable
fun IconeDessinee(i: IconeFrise, couleur: Color, taille: Dp, fond: Color = CouleursFrise.carte2, modifier: Modifier = Modifier) {
    Canvas(modifier.size(taille)) { with(IconesFrise) { dessine(i, couleur, fond, Offset.Zero, size.minDimension) } }
}

/** Une pastille seule (légende), de [taille] de côté. */
@Composable
fun PastilleFrise(i: IconeFrise, taille: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(taille)) { with(IconesFrise) { pastille(i, center, size.minDimension / 2 - 1.5.dp.toPx(), 3.dp.toPx()) } }
}

/** Les teintes de la frise dans la palette d'Igor : une par sens (croquis 79). */
fun teinteIgor(t: TeinteFrise): Color = when (t) {
    TeinteFrise.Route -> CouleursFrise.cyan
    TeinteFrise.Radar, TeinteFrise.Vent -> CouleursFrise.ambre
    TeinteFrise.Station -> CouleursFrise.vert
    TeinteFrise.Ralenti, TeinteFrise.TronconRalenti -> ORANGE
    TeinteFrise.Aire -> CouleursFrise.vert
    TeinteFrise.Bouchon, TeinteFrise.Alerte -> CouleursFrise.rouge
    TeinteFrise.Orage -> CouleursFrise.violet
    TeinteFrise.Pluie, TeinteFrise.Peage -> CouleursFrise.bleu
    TeinteFrise.Neige -> CouleursFrise.texte
    // Les couleurs du trajet (croquis 116) : l'étape en violet, l'arrivée en turquoise, comme la route qui y mène.
    TeinteFrise.Etape -> CouleursFrise.violet
    TeinteFrise.Arrivee -> TURQUOISE
    TeinteFrise.Verglas -> CouleursFrise.cyan
    TeinteFrise.Brouillard -> CouleursFrise.pale
    TeinteFrise.Suite -> CouleursFrise.sourd
}

/** Le turquoise du trajet vers l'arrivée (croquis 116 ; CouleursTrajet.ARRIVEE). */
val TURQUOISE = Color(0xFF8BEBFA)

/** L'orange du ralenti (croquis 68). */
val ORANGE = Color(0xFFF08C1A)

/** Le nombre d'un groupe : un petit rond clair cerclé de sombre. */
fun DrawScope.badge(mesure: TextMeasurer, n: Int, c: Offset, r: Float, taille: Float, police: FontFamily) {
    drawCircle(CouleursFrise.fond, r + 1.25.dp.toPx(), c)
    drawCircle(CouleursFrise.texte, r - 1.dp.toPx(), c)
    val t = mesure.measure(if (n > 9) "9+" else "$n", TextStyle(color = CouleursFrise.fond, fontSize = taille.sp, fontFamily = police, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center))
    drawText(t, topLeft = Offset(c.x - t.size.width / 2f, c.y - t.size.height / 2f))
}
