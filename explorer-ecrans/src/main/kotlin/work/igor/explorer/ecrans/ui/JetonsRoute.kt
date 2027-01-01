package work.igor.explorer.ecrans.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import work.igor.commun.guidage.frise.IconeFrise
import work.igor.commun.guidage.frise.TeinteFrise
import work.igor.explorer.ecrans.carte.JetonRoute
import work.igor.frise.IconesFrise
import kotlin.math.ceil

/**
 * Une pastille de la route (croquis 247) : ronde et sombre, cerclée de sa teinte, l'icône au trait, et son mot sur une
 * étiquette sombre à droite. L'image est symétrique (du vide à gauche) : son milieu est le centre de la pastille, sur la route.
 */
object DessinJeton {
    private const val ROND = 34f
    private const val HAUT = 40f
    private val FOND = Color(0xFF262525)

    /** Deux icônes que la frise dessine autrement : ici celles de la planche. */
    private val TRAITS by lazy {
        mapOf(IconeFrise.Bouchon to "M4 8h10M4 12h16M4 16h7", IconeFrise.Peage to "M4 20V8h7v12M11 10l9-4M7.5 11.5v2M3 20h18")
            .mapValues { androidx.compose.ui.graphics.vector.PathParser().parsePathString(it.value).toPath() }
    }

    /** Le cercle et l'icône de chaque teinte. */
    fun teintes(t: TeinteFrise): Pair<Color, Color> = when (t) {
        TeinteFrise.Alerte, TeinteFrise.Bouchon -> Color(0xFFEF5350) to Color(0xFFFF9A90)
        TeinteFrise.Peage -> Color(0xFF6FB2E4) to Color(0xFF9AD0F5)
        TeinteFrise.Aire -> Color(0xFF7FC79A) to Color(0xFF9BE0B6)
        else -> Color(0xFFE9B04A) to Color(0xFFF0C069)
    }

    fun nom(j: JetonRoute): String = "igor-jeton-${j.icone.name}-${j.mot}"

    fun image(j: JetonRoute, densite: Float, police: Typeface): Bitmap {
        val d = densite.coerceAtLeast(1f)
        val texte = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = police; textSize = 14f * d; color = android.graphics.Color.rgb(236, 231, 222) }
        val mot = if (j.mot.isEmpty()) 0f else texte.measureText(j.mot) + 24 * d
        val demi = HAUT / 2 * d + (if (mot > 0) mot - 3 * d else 0f)
        val l = ceil(demi * 2).toInt(); val h = ceil(HAUT * d).toInt()
        val image = Bitmap.createBitmap(l, h, Bitmap.Config.ARGB_8888)
        val cx = l / 2f; val cy = h / 2f; val r = ROND / 2 * d
        val c = android.graphics.Canvas(image)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (mot > 0) {
            p.color = 0xF0262525.toInt()
            c.drawRoundRect(RectF(cx, cy - 13 * d, cx + r + mot, cy + 13 * d), 13 * d, 13 * d, p)
            val m = texte.fontMetrics
            c.drawText(j.mot, cx + r + 7 * d, cy - (m.ascent + m.descent) / 2, texte)
        }
        val (cercle, encre) = teintes(j.icone.teinte)
        CanvasDrawScope().draw(Density(d), LayoutDirection.Ltr, Canvas(image.asImageBitmap()), Size(l.toFloat(), h.toFloat())) {
            drawCircle(Color.Black.copy(alpha = 0.35f), r + 2 * d, Offset(cx, cy + d))
            drawCircle(FOND, r, Offset(cx, cy))
            drawCircle(cercle, r - d, Offset(cx, cy), style = Stroke(2 * d))
            val t = 20 * d
            val trait = TRAITS[j.icone]
            if (trait != null) {
                val p2 = androidx.compose.ui.graphics.Path().apply { addPath(trait); transform(androidx.compose.ui.graphics.Matrix().apply { translate(cx - t / 2, cy - t / 2); scale(t / 24f, t / 24f) }) }
                drawPath(p2, encre, style = Stroke(1.8f * t / 24f, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            } else with(IconesFrise) { dessine(j.icone, encre, FOND, Offset(cx - t / 2, cy - t / 2), t) }
        }
        return image
    }
}
