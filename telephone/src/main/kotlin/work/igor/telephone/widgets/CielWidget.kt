package work.igor.telephone.widgets

import work.igor.commun.theme.ThemeIgor
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import work.igor.telephone.meteo.SorteCiel
import kotlin.math.cos
import kotlin.math.sin

/**
 * Le ciel d'une heure dans la frise du widget (16 décembre : « pas d'images du ciel ») : les mêmes formes que
 * l'icône de l'écran Météo (IconeCiel), tracées sur un Canvas d'Android puisque le widget est une image. Soleil ambre,
 * nuage pâle, pluie cyan ; la lune est découpée dans la couleur du [fond].
 */
object CielWidget {
    private const val AMBRE = ThemeIgor.AMBRE.toInt()
    private const val CYAN = ThemeIgor.SARCELLE.toInt()

    /** Dessine [sorte] dans le carré de côté [w] dont le coin haut gauche est ([x], [y]). */
    fun dessine(c: Canvas, sorte: SorteCiel, x: Float, y: Float, w: Float, fond: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun rond(couleur: Int, r: Float, cx: Float, cy: Float) { p.style = Paint.Style.FILL; p.color = couleur; c.drawCircle(x + cx * w, y + cy * w, r * w, p) }
        fun trait(couleur: Int, x0: Float, y0: Float, x1: Float, y1: Float, e: Float) {
            p.style = Paint.Style.STROKE; p.color = couleur; p.strokeWidth = e * w; p.strokeCap = Paint.Cap.ROUND
            c.drawLine(x + x0 * w, y + y0 * w, x + x1 * w, y + y1 * w, p)
        }
        fun soleil(cx: Float, cy: Float, r: Float) {
            rond(AMBRE, r, cx, cy)
            for (i in 0 until 8) {
                val a = Math.PI * i / 4
                trait(AMBRE, cx + (cos(a) * r * 1.4f).toFloat(), cy + (sin(a) * r * 1.4f).toFloat(),
                    cx + (cos(a) * r * 1.85f).toFloat(), cy + (sin(a) * r * 1.85f).toFloat(), r * 0.28f)
            }
        }
        fun nuage(dy: Float) {
            val ny = 0.55f + dy
            rond(Dessin.PALE, 0.17f, 0.36f, ny); rond(Dessin.PALE, 0.22f, 0.56f, ny - 0.07f); rond(Dessin.PALE, 0.15f, 0.72f, ny + 0.02f)
            p.style = Paint.Style.FILL; p.color = Dessin.PALE
            c.drawRoundRect(RectF(x + 0.2f * w, y + ny * w, x + 0.86f * w, y + (ny + 0.17f) * w), 0.08f * w, 0.08f * w, p)
        }
        when (sorte) {
            SorteCiel.SOLEIL -> soleil(0.5f, 0.5f, 0.22f)
            SorteCiel.LUNE -> { rond(Dessin.TEXTE, 0.3f, 0.5f, 0.5f); rond(fond, 0.26f, 0.64f, 0.38f) }
            SorteCiel.PEU_NUAGEUX -> { soleil(0.36f, 0.36f, 0.15f); nuage(0.12f) }
            SorteCiel.NUAGE -> nuage(0f)
            SorteCiel.BROUILLARD -> for (i in 0..2) trait(Dessin.PALE, 0.15f, 0.35f + i * 0.15f, 0.85f, 0.35f + i * 0.15f, 0.06f)
            SorteCiel.PLUIE -> { nuage(-0.1f); for (i in 0..2) { val px = 0.32f + i * 0.18f; trait(CYAN, px, 0.68f, px - 0.06f, 0.88f, 0.055f) } }
            SorteCiel.NEIGE -> { nuage(-0.1f); for (i in 0..2) rond(Dessin.TEXTE, 0.04f, 0.32f + i * 0.18f, 0.76f + (i % 2) * 0.08f) }
            SorteCiel.ORAGE -> {
                nuage(-0.1f)
                p.style = Paint.Style.STROKE; p.color = AMBRE; p.strokeWidth = 0.05f * w; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
                c.drawPath(Path().apply {
                    moveTo(x + 0.52f * w, y + 0.6f * w); lineTo(x + 0.42f * w, y + 0.78f * w); lineTo(x + 0.52f * w, y + 0.78f * w); lineTo(x + 0.44f * w, y + 0.95f * w)
                }, p)
            }
        }
    }
}
