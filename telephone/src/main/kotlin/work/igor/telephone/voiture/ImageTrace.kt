package work.igor.telephone.voiture

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import work.igor.commun.explorer.PointGeo
import kotlin.math.cos
import kotlin.math.max

/**
 * La grande image de la notification de fin de trajet (croquis 147, B) : le tracé dessiné par le téléphone sur un fond
 * uni, aux couleurs d'Igor (fond sombre, tracé cyan, départ vert, arrivée ambre). Sans carte : rien ne part à un
 * service de fonds de carte. null : pas de quoi dessiner.
 */
internal object ImageTrace {
    private const val L = 1024
    private const val H = 512
    private const val MARGE = 48f

    fun dessine(trace: List<PointGeo>): Bitmap? {
        val pts = trace.filter { it.lat.isFinite() && it.lon.isFinite() }
        if (pts.size < 2) return null
        val k = cos(Math.toRadians(pts.sumOf { it.lat } / pts.size))
        val xs = pts.map { it.lon * k }; val ys = pts.map { it.lat }
        val x0 = xs.min(); val y0 = ys.min()
        val ech = minOf((L - 2 * MARGE) / max(xs.max() - x0, 1e-6), (H - 2 * MARGE) / max(ys.max() - y0, 1e-6))
        val dx = (L - (xs.max() - x0) * ech) / 2; val dy = (H - (ys.max() - y0) * ech) / 2
        fun x(i: Int) = (dx + (xs[i] - x0) * ech).toFloat()
        fun y(i: Int) = (H - dy - (ys[i] - y0) * ech).toFloat()
        val b = Bitmap.createBitmap(L, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(FOND)
        val chemin = Path().apply { moveTo(x(0), y(0)); for (i in 1 until pts.size) lineTo(x(i), y(i)) }
        c.drawPath(chemin, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = CYAN; style = Paint.Style.STROKE; strokeWidth = 8f; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
        })
        val point = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawCircle(x(0), y(0), 12f, point.apply { color = VERT })
        c.drawCircle(x(pts.lastIndex), y(pts.lastIndex), 12f, point.apply { color = AMBRE })
        return b
    }

    // La palette d'Igor (IgorColors) : fond, cyan, vert, ambre.
    private const val FOND = 0xFF131211.toInt()
    private const val CYAN = 0xFF59D0E0.toInt()
    private const val VERT = 0xFF5CC28F.toInt()
    private const val AMBRE = 0xFFE2A94A.toInt()
}
