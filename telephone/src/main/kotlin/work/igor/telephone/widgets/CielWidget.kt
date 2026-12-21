package work.igor.telephone.widgets

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.PathParser
import work.igor.telephone.meteo.FormeDoux
import work.igor.telephone.meteo.PeintureDoux
import work.igor.telephone.meteo.PictosDoux
import work.igor.telephone.meteo.SorteCiel
import work.igor.telephone.meteo.TraceDoux

/**
 * Le ciel d'une heure dans la frise du widget : les mêmes dessins « Doux » que l'écran Météo (croquis 166), en
 * variante mini sous 32 dp, tracés sur un Canvas d'Android puisque le widget est une image. Immobile. La lune est un
 * croissant : plus rien n'est découpé dans la couleur du fond.
 */
object CielWidget {
    /** Les chemins d'Android, lus une fois. */
    private val chemins = HashMap<String, android.graphics.Path>()

    private fun chemin(d: String): android.graphics.Path = synchronized(chemins) {
        chemins.getOrPut(d) { PathParser().parsePathString(d).toPath().asAndroidPath() }
    }

    /**
     * Dessine [sorte] dans le carré de côté [w] (pixels) dont le coin haut gauche est ([x], [y]) ; [dp] : la taille en
     * dp, qui choisit la variante. [fond] n'est plus employé (gardé pour les appels d'avant).
     */
    @Suppress("UNUSED_PARAMETER")
    fun dessine(c: Canvas, sorte: SorteCiel, x: Float, y: Float, w: Float, fond: Int, dp: Float = 17f) {
        val k = w / PictosDoux.COTE
        for (f in PictosDoux.formes(sorte, dp)) {
            c.save()
            c.translate(x, y); c.scale(k, k); c.translate(f.tx, f.ty); c.scale(f.echelle, f.echelle)
            trace(c, f)
            c.restore()
        }
    }

    private fun trace(c: Canvas, f: FormeDoux) {
        val t = f.trace
        val p = if (t is TraceDoux.Chemin) chemin(t.d) else null
        val boite = when (t) {
            is TraceDoux.Cercle -> RectF(t.cx - t.r, t.cy - t.r, t.cx + t.r, t.cy + t.r)
            is TraceDoux.Chemin -> RectF().also { @Suppress("DEPRECATION") p!!.computeBounds(it, true) }
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for ((peinture, trait) in listOf(f.remplissage to false, f.trait to true)) {
            if (peinture == null) continue
            paint.reset(); paint.isAntiAlias = true
            paint.style = if (trait) Paint.Style.STROKE else Paint.Style.FILL
            if (trait) { paint.strokeWidth = f.epaisseur; paint.strokeCap = Paint.Cap.ROUND; paint.strokeJoin = Paint.Join.ROUND }
            when (peinture) {
                is PeintureDoux.Uni -> paint.color = peinture.argb.toInt()
                is PeintureDoux.Lineaire -> paint.shader = LinearGradient(
                    boite.left + peinture.x1 * boite.width(), boite.top + peinture.y1 * boite.height(),
                    boite.left + peinture.x2 * boite.width(), boite.top + peinture.y2 * boite.height(),
                    peinture.arrets.map { it.argb.toInt() }.toIntArray(), peinture.arrets.map { it.position }.toFloatArray(), Shader.TileMode.CLAMP,
                )
                is PeintureDoux.Radiale -> paint.shader = RadialGradient(
                    boite.left + peinture.cx * boite.width(), boite.top + peinture.cy * boite.height(),
                    (peinture.r * maxOf(boite.width(), boite.height())).coerceAtLeast(0.01f),
                    peinture.arrets.map { it.argb.toInt() }.toIntArray(), peinture.arrets.map { it.position }.toFloatArray(), Shader.TileMode.CLAMP,
                )
            }
            if (f.opacite < 1f) paint.alpha = (paint.alpha * f.opacite).toInt()
            when (t) {
                is TraceDoux.Cercle -> c.drawCircle(t.cx, t.cy, t.r, paint)
                is TraceDoux.Chemin -> c.drawPath(p!!, paint)
            }
        }
    }
}
