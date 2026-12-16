package work.igor.telephone.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.SiteException
import work.igor.commun.bourse.ClientBourse
import work.igor.commun.bourse.LectureBourse
import work.igor.commun.bourse.LigneBourse
import work.igor.telephone.MainActivity
import work.igor.telephone.Ouverture
import work.igor.telephone.R
import work.igor.telephone.Site
import work.igor.telephone.Store
import work.igor.telephone.bourse.prix
import work.igor.telephone.bourse.variation

/*
 * La bande Bourse du widget vivant (croquis 138, option A validée : flèches, et défilement seul toutes les 8 s). Vos
 * valeurs, celles de la liste du mur (`GET /site/app/bourse`), relues au plus toutes les 15 min quand Android redessine
 * le widget ; hors ligne, la dernière lecture. Le défilement est celui d'Android (ViewFlipper) : aucun réveil du
 * téléphone. Toucher une valeur ouvre l'écran Bourse. Des cours indicatifs.
 */
object DonneesBourse {
    private const val PREFS = "igor-bourse"
    private const val FRAIS_MS = 15 * 60_000L

    /** Les valeurs à montrer, ou rien (pas appairé, pas le droit, aucune valeur suivie). */
    suspend fun charge(ctx: Context): List<LigneBourse> {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (Store(ctx).saved == null) { p.edit().clear().apply(); return emptyList() }
        if (System.currentTimeMillis() - p.getLong("lu", 0) !in 0..FRAIS_MS) {
            withTimeoutOrNull(10_000) {
                try {
                    val c = Site.client(ctx) ?: return@withTimeoutOrNull
                    val (_, corps) = try { ClientBourse(c.porte()).listeEtCorps() } finally { Site.keep(ctx, c) }
                    if (Store(ctx).saved != null) p.edit().putString("liste", corps).putLong("lu", System.currentTimeMillis()).apply()
                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: SiteException) {
                    // Plus de droit (401, 403) ou un site sans bourse (404) : la bande disparaît.
                    if (e.status == 401 || e.status == 403 || e.status == 404) p.edit().clear().putLong("lu", System.currentTimeMillis()).apply()
                } catch (_: Exception) {}
            }
        }
        return p.getString("liste", null)?.let(LectureBourse::liste)?.valeurs.orEmpty()
    }

    fun oublie(ctx: Context) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply() }
}

object BandeBourse {
    const val HAUTEUR = 56f
    const val ACTION_PREC = "work.igor.telephone.bourse.PREC"
    const val ACTION_SUIV = "work.igor.telephone.bourse.SUIV"

    /** Les vues de la bande : une page par valeur dans le ViewFlipper, les flèches, le toucher qui ouvre l'écran Bourse. */
    fun vues(ctx: Context, valeurs: List<LigneBourse>, largeur: Float, dessin: Dessin, widgetId: Int?): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_bourse)
        val ouvre = PendingIntent.getActivity(ctx, 7138, Intent(ctx, MainActivity::class.java)
            .putExtra(Ouverture.EXTRA_OUVRE, "panneau/bourse").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val pageL = largeur - 52f
        valeurs.forEachIndexed { i, v ->
            val page = RemoteViews(ctx.packageName, R.layout.widget_bourse_page)
            page.setImageViewBitmap(R.id.bourse_image, dessin.pageBourse(v.nom, "${prix(v.cours)} ${v.devise}".trim(), variation(v.variation),
                v.variation?.let { it >= 0 }, v.mini, i, valeurs.size, pageL, HAUTEUR))
            page.setContentDescription(R.id.bourse_image, "${v.nom} : ${prix(v.cours)}, ${variation(v.variation)}")
            page.setOnClickPendingIntent(R.id.bourse_image, ouvre)
            rv.addView(R.id.bourse_flipper, page)
        }
        if (valeurs.size > 1 && widgetId != null) {
            fun fleche(action: String, code: Int) = PendingIntent.getBroadcast(ctx, code + widgetId, Intent(ctx, FlecheBourse::class.java).setAction(action)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            rv.setOnClickPendingIntent(R.id.bourse_prec, fleche(ACTION_PREC, 71_380_000))
            rv.setOnClickPendingIntent(R.id.bourse_suiv, fleche(ACTION_SUIV, 71_390_000))
        } else {
            rv.setTextColor(R.id.bourse_prec, 0x00000000); rv.setTextColor(R.id.bourse_suiv, 0x00000000)
        }
        return rv
    }
}

/**
 * Les flèches ‹ › : une mise à jour partielle qui fait tourner le ViewFlipper d'une page (le défilement seul continue
 * de là). Non exportée : seules les flèches du widget l'atteignent.
 */
class FlecheBourse : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val id = i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val rv = RemoteViews(ctx.packageName, R.layout.widget_bourse)
        when (i.action) {
            BandeBourse.ACTION_PREC -> rv.showPrevious(R.id.bourse_flipper)
            BandeBourse.ACTION_SUIV -> rv.showNext(R.id.bourse_flipper)
            else -> return
        }
        runCatching { AppWidgetManager.getInstance(ctx).partiallyUpdateAppWidget(id, rv) }
    }
}
