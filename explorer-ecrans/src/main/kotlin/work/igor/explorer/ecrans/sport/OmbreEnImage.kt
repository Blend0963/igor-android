package work.igor.explorer.ecrans.sport

import android.util.LruCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import kotlin.math.round

/**
 * Les ombres d'Igor Sport, peintes UNE fois puis reposées en image. Neuf dégradés et une découpe par ombre, deux ombres
 * par pièce, refaits par la puce graphique à chaque image : au défilement, la page saccadait et des carrés de l'image
 * s'abîmaient (retour du 23 décembre). Ici, la plus petite boîte qui a les mêmes coins est peinte en blanc, à pleine
 * force ; chaque pièce en repose les coins et en étire les bords, avec sa couleur. Une même image sert à toutes les
 * pièces de même rayon, quelle que soit leur taille.
 */
internal object OmbreEnImage {
    internal data class Cle(val l: Int, val h: Int, val dx: Float, val dy: Float, val flou: Float, val etendue: Float, val rayon: Float)
    /** L'image, et de combien l'ombre dépasse de la boîte à gauche et en haut. */
    private class Peinte(val image: ImageBitmap, val gauche: Int, val haut: Int)

    private val peintes = object : LruCache<Cle, Peinte>(12 * 1024 * 1024) {
        override fun sizeOf(key: Cle, value: Peinte) = value.image.width * value.image.height * 4
    }

    /** Une dimension découpée : [petite] (celle de l'image), et le point à étirer, compté depuis le bord de la boîte. */
    internal data class Coupe(val petite: Int, val point: Int)

    /** La plus petite longueur qui garde les deux bouts intacts : ce que l'ombre fondue et l'arrondi occupent de chaque côté. */
    internal fun coupe(longueur: Int, autre: Int, d: Float, flou: Float, etendue: Float, rayon: Float): Coupe {
        val demi = (minOf(longueur, autre) + 2 * etendue) / 2f
        val m = maxOf(rayon + etendue, round(flou.coerceAtLeast(1f))).coerceAtMost(demi).coerceAtLeast(0f)
        val debut = ceil(maxOf(d - etendue + m, rayon, 0f)).toInt() + 2
        val fin = ceil(maxOf(-d - etendue + m, rayon, 0f)).toInt() + 2
        val petite = maxOf(debut + 1 + fin, ceil(2 * m - 2 * etendue).toInt() + 3)
        return if (longueur <= petite) Coupe(longueur, -1) else Coupe(petite, debut)
    }

    fun pose(s: DrawScope, c: Color, dx: Float, dy: Float, flou: Float, etendue: Float, rayon: Float): Unit = with(s) {
        val l = round(size.width).toInt(); val h = round(size.height).toInt()
        val force = c.alpha * forceDeBoite(size, dx, dy, flou, etendue)
        if (l <= 0 || h <= 0 || force <= 0f) return
        val cx = coupe(l, h, dx, flou, etendue, rayon); val cy = coupe(h, l, dy, flou, etendue, rayon)
        val cle = Cle(cx.petite, cy.petite, dx, dy, flou, etendue, rayon)
        val p = peintes.get(cle) ?: peins(cle)?.also { peintes.put(cle, it) } ?: return
        val teinte = ColorFilter.tint(c.copy(alpha = 1f))
        // Les bandes : (début dans l'image, longueur dans l'image, début dans la page, longueur dans la page).
        fun bandes(k: Coupe, avant: Int, totale: Int, longueur: Int): List<IntArray> {
            if (k.point < 0) return listOf(intArrayOf(0, totale, -avant, totale))
            val a = avant + k.point; val plus = longueur - k.petite
            return listOf(intArrayOf(0, a, -avant, a), intArrayOf(a, 1, k.point, 1 + plus), intArrayOf(a + 1, totale - a - 1, k.point + 1 + plus, totale - a - 1))
        }
        val bx = bandes(cx, p.gauche, p.image.width, l); val by = bandes(cy, p.haut, p.image.height, h)
        for ((j, y) in by.withIndex()) for ((i, x) in bx.withIndex()) {
            // Le milieu est sous la pièce : l'ombre n'y est jamais dessinée.
            if (bx.size == 3 && by.size == 3 && i == 1 && j == 1) continue
            drawImage(p.image, IntOffset(x[0], y[0]), IntSize(x[1], y[1]), IntOffset(x[2], y[2]), IntSize(x[3], y[3]), alpha = force.coerceIn(0f, 1f), colorFilter = teinte, filterQuality = FilterQuality.None)
        }
    }

    private fun DrawScope.peins(k: Cle): Peinte? {
        val f = round(k.flou.coerceAtLeast(1f))
        val gauche = ceil(maxOf(0f, f + k.etendue - k.dx)).toInt() + 1; val haut = ceil(maxOf(0f, f + k.etendue - k.dy)).toInt() + 1
        val droite = ceil(maxOf(0f, f + k.etendue + k.dx)).toInt() + 1; val bas = ceil(maxOf(0f, f + k.etendue + k.dy)).toInt() + 1
        val image = try { ImageBitmap(gauche + k.l + droite, haut + k.h + bas) } catch (_: OutOfMemoryError) { return null }
        val toile = Canvas(image).apply { translate(gauche.toFloat(), haut.toFloat()) }
        CanvasDrawScope().draw(this, layoutDirection, toile, Size(k.l.toFloat(), k.h.toFloat())) { ombrePeinte(Color.White, k.dx, k.dy, k.flou, k.etendue, k.rayon) }
        return Peinte(image, gauche, haut)
    }
}
