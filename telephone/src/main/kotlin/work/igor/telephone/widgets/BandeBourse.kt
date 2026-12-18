package work.igor.telephone.widgets

import android.app.PendingIntent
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
 * La bande Bourse du widget vivant (croquis 138, option A validée : flèches, et défilement seul toutes les 10 s). Vos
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
    const val HAUTEUR = PlaceLibre.BOURSE
    /** La largeur (dp) de chaque flèche ‹ ›. */
    const val FLECHE = 26f

    /**
     * Les pages de la bande (une par valeur) dans le ViewFlipper, à [hauteur] dp ; [page] est celle que les flèches ont
     * choisie (le défilement seul repart de là). Toucher une valeur ouvre l'écran Bourse.
     */
    fun vues(ctx: Context, valeurs: List<LigneBourse>, largeur: Float, hauteur: Float, dessin: Dessin, page: Int): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_bourse)
        val ouvre = PendingIntent.getActivity(ctx, 7138, Intent(ctx, MainActivity::class.java)
            .putExtra(Ouverture.EXTRA_OUVRE, "panneau/bourse").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val pageL = largeur - if (valeurs.size > 1) 2 * FLECHE else 0f
        valeurs.forEachIndexed { i, v ->
            val vue = RemoteViews(ctx.packageName, R.layout.widget_bourse_page)
            vue.setImageViewBitmap(R.id.bourse_image, dessin.pageBourse(v.nom, "${prix(v.cours)} ${v.devise}".trim(), variation(v.variation),
                v.variation?.let { it >= 0 }, v.mini, i, valeurs.size, pageL, hauteur))
            vue.setContentDescription(R.id.bourse_image, "${v.nom} : ${prix(v.cours)}, ${variation(v.variation)}")
            vue.setOnClickPendingIntent(R.id.bourse_image, ouvre)
            rv.addView(R.id.bourse_flipper, vue)
        }
        if (valeurs.isNotEmpty()) rv.setDisplayedChild(R.id.bourse_flipper, PageBourse.montree(page, valeurs.size))
        return rv
    }
}

/**
 * La page de la bande Bourse choisie par les flèches (16 décembre : la mise à jour partielle ne passait pas dans un
 * widget Glance). Le numéro est gardé dans l'état du widget ; la flèche le change et redessine le widget entier.
 */
object PageBourse {
    fun apres(page: Int, n: Int, sens: Int): Int = if (n <= 0) 0 else Math.floorMod(page + sens, n)
    fun montree(page: Int, n: Int): Int = if (n <= 0) 0 else Math.floorMod(page, n)
}
