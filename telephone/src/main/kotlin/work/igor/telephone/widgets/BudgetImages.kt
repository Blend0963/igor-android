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
 * La taille en pixels d'une image de widget (retour du 23 décembre 2026 : « le widget est toujours flou »). L'image est
 * dessinée à la densité EXACTE de l'écran et posée sans être étirée ni réduite (`centerInside`) : un pixel de l'image
 * est un pixel de l'écran. Avant, elle était dessinée à une finesse plafonnée (3 ; 2 pour la Bourse) ou réduite par un
 * compte de mémoire trop prudent, puis ajustée à sa boîte par Android (`fitCenter`), qui la rééchantillonnait.
 */
object TailleImage {
    /** Les pixels d'une longueur de [dp] à cette [echelle] : jamais plus que la boîte qu'Android pose pour elle. */
    fun pixels(dp: Float, echelle: Float): Int = max(1, (dp * echelle + 0.001f).toInt())

    /** Vrai quand l'image est à la finesse de l'écran : elle se pose telle quelle, sans ajustement. */
    fun exacte(echelle: Float, densite: Float): Boolean = echelle >= densite - 0.001f
}

/**
 * La mémoire des images d'un widget (retour du 21 décembre 2026 : « RemoteViews for widget update exceeds maximum
 * bitmap memory usage (used: 36182088, max: 26805312) »). Android additionne les images de TOUTES les tailles qu'un
 * widget doit avoir (portrait, paysage ; plié, déplié sur un pliable) et refuse le tout au-delà de 6 × la surface de
 * l'écran en pixels. Les dessins d'Igor ([Dessin]) prennent la finesse de l'ÉCRAN ; seulement si le tout dépasse [PART]
 * de cette limite, la Bourse baisse d'abord (jusqu'à [PLANCHER_BOURSE]), puis le reste, le moins possible.
 *
 * Le compte (23 décembre) majore ce qui est réellement dessiné, sans plus compter deux fois : la phrase, la météo et les
 * cases tiennent sous l'en-tête et hors de la bande Bourse ; la Bourse compte ses pages réelles, à leur vraie largeur.
 */
object BudgetImages {
    /** La part de la limite d'Android que les images d'Igor s'autorisent (le compte majore déjà ce qui est dessiné). */
    const val PART = 0.8
    /** Garde-fou seulement : aucun écran n'est plus fin. */
    const val PLAFOND = 4.5f
    const val PLANCHER = 0.75f
    /** Retour du 21 décembre (soir) : « très flou ». La Bourse cède d'abord, jusqu'ici, avant la phrase et la météo. */
    const val PLANCHER_BOURSE = 1.25f
    /** Ce que le cadre et l'en-tête prennent en hauteur (dp) : aucune image n'y est dessinée. */
    const val ENTETE = 40f
    /** La hauteur (dp) au-delà de laquelle une page de la Bourse n'est plus dessinée (elle se centre dans sa bande). */
    const val PAGE_MAX = 120f

    /** Les deux finesses : la phrase, la météo, les jauges ([principale]) ; les pages de la bande Bourse ([bourse]). */
    data class Echelles(val principale: Float, val bourse: Float)

    /** La hauteur (dp) d'une page de la Bourse dans un widget haut de [h], au plus. */
    fun hauteurPage(h: Float): Float = min(max(h - ENTETE - 36f, PlaceLibre.BOURSE), PAGE_MAX)

    private fun surfacePrincipale(tailles: List<Pair<Float, Float>>, pages: Int) =
        tailles.sumOf { (l, h) -> l.toDouble() * max(0f, h - ENTETE - if (pages > 0) PlaceLibre.BOURSE + RepartitionVivant.ECART else 0f) }
    private fun surfaceBourse(tailles: List<Pair<Float, Float>>, pages: Int): Double {
        val n = min(pages, PageBourse.MAX_IMAGES)
        return tailles.sumOf { (l, h) -> n * max(0f, l - 26f - if (pages > 1) 2 * BandeBourse.FLECHE else 0f).toDouble() * hauteurPage(h) }
    }

    /** Les octets de toutes les images pour ces tailles (dp), chacune à sa finesse ; [pages] : les valeurs de la Bourse. */
    fun octets(e: Echelles, tailles: List<Pair<Float, Float>>, pages: Int): Long {
        val p = surfacePrincipale(tailles, pages) * e.principale * e.principale
        val b = surfaceBourse(tailles, pages) * e.bourse * e.bourse
        return ((p + b) * 4).toLong()
    }

    /**
     * Les finesses : celle de l'écran partout quand le tout tient dans [PART] de la limite ; sinon la Bourse baisse
     * d'abord (jusqu'à [PLANCHER_BOURSE]), puis seulement la phrase et la météo (jamais sous [PLANCHER]).
     */
    fun echelles(densite: Float, tailles: List<Pair<Float, Float>>, pages: Int, maxOctets: Long): Echelles {
        val e = min(max(densite, 1f), PLAFOND)
        val pleine = Echelles(e, e)
        if (tailles.isEmpty() || maxOctets <= 0) return pleine
        val budget = maxOctets * PART / 4 * 0.999   // en dp² × échelle²
        val a = surfacePrincipale(tailles, pages)
        val bo = surfaceBourse(tailles, pages)
        if (a <= 0 && bo <= 0) return pleine
        fun racine(x: Double) = if (x <= 0) 0f else sqrt(x).toFloat()
        if (a * e * e + bo * e * e <= budget) return pleine
        // 1. La Bourse baisse seule.
        if (bo > 0) {
            val b = racine((budget - a * e * e) / bo)
            if (b >= PLANCHER_BOURSE) return Echelles(e, min(b, e))
        }
        // 2. La Bourse à son plancher, la phrase et la météo prennent le reste.
        val b = if (bo > 0) min(PLANCHER_BOURSE, e) else 0f
        val p = if (a > 0) racine((budget - bo * b * b) / a) else e
        if (p >= PLANCHER) return Echelles(min(p, e), if (bo > 0) min(b, p) else e)
        // 3. Très petit écran : les planchers (mieux vaut un peu flou que pas de widget).
        return Echelles(PLANCHER, if (bo > 0) max(PLANCHER, min(b, racine((budget - a * PLANCHER * PLANCHER) / bo))) else e)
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
    fun pour(ctx: Context, appWidgetId: Int?, pages: Int): Echelles {
        val d = ctx.resources.displayMetrics.density
        val t = appWidgetId?.let { tailles(ctx, it) }.orEmpty()
        return echelles(d, t, pages, maxOctets(ctx))
    }
}
