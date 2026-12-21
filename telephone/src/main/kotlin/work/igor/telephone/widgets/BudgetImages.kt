package work.igor.telephone.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Build
import android.util.SizeF
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * La mémoire des images d'un widget (retour du 21 décembre 2026 : « RemoteViews for widget update exceeds maximum
 * bitmap memory usage (used: 36182088, max: 26805312) »). Android additionne les images de TOUTES les tailles qu'un
 * widget doit avoir (portrait, paysage ; plié, déplié sur un pliable) et refuse le tout au-delà de 6 × la surface de
 * l'écran en pixels. Les dessins d'Igor ([Dessin]) prennent donc une finesse qui tient dans [PART] de cette limite :
 * celle de l'écran (2,5 au plus) quand il y a la place, moins pour un très grand widget, jamais sous [PLANCHER].
 */
object BudgetImages {
    /** La part de la limite d'Android que les images d'Igor s'autorisent (le reste : marge, icônes, imprévus). */
    const val PART = 0.6
    const val PLAFOND = 2.5f
    const val PLANCHER = 0.75f

    /** Les octets de toutes les images, à l'échelle [e], pour ces tailles (dp) : la surface du widget, plus les pages de la Bourse. */
    fun octets(e: Float, tailles: List<Pair<Float, Float>>, bourse: Boolean): Long {
        var dp2 = 0.0
        for ((l, h) in tailles) {
            dp2 += l.toDouble() * h
            if (bourse) dp2 += l.toDouble() * PlaceLibre.BOURSE_MAX * PageBourse.MAX_IMAGES
        }
        return (dp2 * e * e * 4).toLong()
    }

    /** L'échelle des dessins : la densité de l'écran bornée, réduite pour tenir dans la limite ; inconnue : la densité bornée. */
    fun echelle(densite: Float, tailles: List<Pair<Float, Float>>, bourse: Boolean, maxOctets: Long): Float {
        val e = min(max(densite, 1f), PLAFOND)
        if (tailles.isEmpty() || maxOctets <= 0) return e
        val a1 = octets(1f, tailles, bourse)
        if (a1 <= 0) return e
        val possible = (sqrt(maxOctets * PART / a1) * 0.999).toFloat()
        return max(PLANCHER, min(e, possible))
    }

    /** Les tailles (dp) qu'Android demande pour ce widget ; vide si inconnues. */
    fun tailles(ctx: Context, appWidgetId: Int): List<Pair<Float, Float>> = runCatching {
        val o = AppWidgetManager.getInstance(ctx).getAppWidgetOptions(appWidgetId)
        val liste = if (Build.VERSION.SDK_INT >= 31) {
            @Suppress("DEPRECATION")
            o.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)?.map { it.width to it.height }
        } else null
        liste?.takeIf { it.isNotEmpty() } ?: run {
            // Avant Android 12 : la plus large en paysage, la plus haute en portrait.
            val minW = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).toFloat()
            val maxW = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH).toFloat()
            val minH = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT).toFloat()
            val maxH = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).toFloat()
            listOf(minW to maxH, maxW to minH).filter { it.first > 0 && it.second > 0 }
        }
    }.getOrDefault(emptyList())

    /** La limite d'Android (6 × la surface de l'écran en pixels), lue au plus petit : l'écran tel qu'il est maintenant. */
    fun maxOctets(ctx: Context): Long = ctx.resources.displayMetrics.let { 6L * it.widthPixels * it.heightPixels }

    /** L'échelle pour ce widget, lue sur le téléphone. */
    fun pour(ctx: Context, appWidgetId: Int?, bourse: Boolean): Float {
        val d = ctx.resources.displayMetrics.density
        val t = appWidgetId?.let { tailles(ctx, it) }.orEmpty()
        return echelle(d, t, bourse, maxOctets(ctx))
    }
}
