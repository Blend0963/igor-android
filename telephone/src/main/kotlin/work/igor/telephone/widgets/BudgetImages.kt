package work.igor.telephone.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import android.hardware.display.DisplayManager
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
 * celle de l'écran (3 au plus) quand il y a la place, moins pour un très grand widget, jamais sous [PLANCHER].
 */
object BudgetImages {
    /**
     * La part de la limite d'Android que les images d'Igor s'autorisent. Le compte est déjà large (toute la surface du
     * widget, alors que les dessins n'en couvrent qu'une partie) : 0,8 laisse encore de la marge.
     */
    const val PART = 0.8
    /** 3 : la densité des écrans les plus fins (2,5 laissait un léger agrandissement à 2,625 ou 2,75). */
    const val PLAFOND = 3f
    /** La Bourse ne dépasse jamais 2 (Dessin.pageBourse). */
    const val PLAFOND_BOURSE = 2f
    const val PLANCHER = 0.75f
    /** Retour du 21 décembre (soir) : « très flou ». La Bourse cède d'abord, jusqu'ici, avant la phrase et la météo. */
    const val PLANCHER_BOURSE = 1.25f

    /** Les deux finesses : la phrase, la météo, les jauges ([principale]) ; les pages de la bande Bourse ([bourse]). */
    data class Echelles(val principale: Float, val bourse: Float)

    private fun surfacePrincipale(tailles: List<Pair<Float, Float>>) = tailles.sumOf { (l, h) -> l.toDouble() * h }
    private fun surfaceBourse(tailles: List<Pair<Float, Float>>) =
        tailles.sumOf { (l, _) -> l.toDouble() * PlaceLibre.BOURSE_MAX * PageBourse.MAX_IMAGES }

    /** Les octets de toutes les images pour ces tailles (dp), chacune à sa finesse. */
    fun octets(e: Echelles, tailles: List<Pair<Float, Float>>, bourse: Boolean): Long {
        val p = surfacePrincipale(tailles) * e.principale * e.principale
        val b = if (bourse) surfaceBourse(tailles) * e.bourse * e.bourse else 0.0
        return ((p + b) * 4).toLong()
    }

    /**
     * Les finesses qui tiennent dans [PART] de la limite : celle de l'écran (bornée) quand il y a la place ; sinon la
     * Bourse baisse d'abord (jusqu'à [PLANCHER_BOURSE]), puis seulement la phrase et la météo (jamais sous [PLANCHER]).
     */
    fun echelles(densite: Float, tailles: List<Pair<Float, Float>>, bourse: Boolean, maxOctets: Long): Echelles {
        val e = min(max(densite, 1f), PLAFOND)
        val pleine = Echelles(e, min(e, PLAFOND_BOURSE))
        if (tailles.isEmpty() || maxOctets <= 0) return pleine
        val budget = maxOctets * PART / 4 * 0.999   // en dp² × échelle²
        val a = surfacePrincipale(tailles)
        val bo = if (bourse) surfaceBourse(tailles) else 0.0
        if (a <= 0) return pleine
        fun racine(x: Double) = if (x <= 0) 0f else sqrt(x).toFloat()
        if (a * e * e + bo * pleine.bourse * pleine.bourse <= budget) return pleine
        // 1. La Bourse baisse seule.
        if (bo > 0) {
            val b = racine((budget - a * e * e) / bo)
            if (b >= PLANCHER_BOURSE) return Echelles(e, min(b, pleine.bourse))
        }
        // 2. La Bourse à son plancher, la phrase et la météo prennent le reste.
        val b = if (bo > 0) min(PLANCHER_BOURSE, pleine.bourse) else 0f
        val p = racine((budget - bo * b * b) / a)
        if (p >= PLANCHER) return Echelles(min(p, e), if (bo > 0) min(b, p) else pleine.bourse)
        // 3. Très petit écran : les planchers (mieux vaut un peu flou que pas de widget).
        return Echelles(PLANCHER, if (bo > 0) max(PLANCHER, min(b, racine((budget - a * PLANCHER * PLANCHER) / bo))) else pleine.bourse)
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

    /**
     * La limite d'Android : 6 × la surface en pixels du PLUS GRAND écran (retour du 21 décembre, nuit : sur un pliable
     * plié, l'écran extérieur réduisait le budget à 59 % de la vraie limite, d'où une phrase et une météo floues).
     * [ecrans] : largeur × hauteur en pixels ; [dejaVue] : la plus grande limite déjà rencontrée (gardée sur le téléphone).
     */
    fun limite(ecrans: List<Pair<Int, Int>>, dejaVue: Long = 0L): Long =
        max(dejaVue, ecrans.maxOfOrNull { (l, h) -> 6L * l * h } ?: 0L)

    private const val PREFS = "widget-budget"
    private const val CLE = "limite-max"

    /** Les écrans du téléphone : l'actuel et tous les modes de chaque écran connu (l'écran intérieur d'un pliable compris). */
    private fun ecrans(ctx: Context): List<Pair<Int, Int>> {
        val liste = mutableListOf(ctx.resources.displayMetrics.let { it.widthPixels to it.heightPixels })
        runCatching {
            ctx.getSystemService(DisplayManager::class.java)?.displays?.forEach { d ->
                d.supportedModes.forEach { m -> liste += m.physicalWidth to m.physicalHeight }
            }
        }
        return liste
    }

    /** La limite d'Android pour ce téléphone ; la plus grande vue est gardée (un pliable déplié une fois suffit). */
    fun maxOctets(ctx: Context): Long {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val l = limite(ecrans(ctx), prefs.getLong(CLE, 0L))
        if (l > prefs.getLong(CLE, 0L)) prefs.edit().putLong(CLE, l).apply()
        return l
    }

    /** Les finesses pour ce widget, lues sur le téléphone. */
    fun pour(ctx: Context, appWidgetId: Int?, bourse: Boolean): Echelles {
        val d = ctx.resources.displayMetrics.density
        val t = appWidgetId?.let { tailles(ctx, it) }.orEmpty()
        return echelles(d, t, bourse, maxOctets(ctx))
    }
}
