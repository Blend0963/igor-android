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
import work.igor.commun.bourse.LecturePortefeuille
import work.igor.commun.bourse.Portefeuille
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

    /** « Masquer les montants » (croquis 145 E) : éteint par défaut ; réglé sur l'écran Bourse. */
    fun masque(ctx: Context): Boolean = ctx.getSharedPreferences(PREFS_REGLAGE, Context.MODE_PRIVATE).getBoolean("masque", false)
    fun masque(ctx: Context, oui: Boolean) { ctx.getSharedPreferences(PREFS_REGLAGE, Context.MODE_PRIVATE).edit().putBoolean("masque", oui).apply() }
    private const val PREFS_REGLAGE = "igor-bourse-reglage"

    /** Les pages à montrer, ou rien (pas appairé, pas le droit, aucune valeur suivie). */
    suspend fun pages(ctx: Context): List<PageBande> {
        val valeurs = charge(ctx)
        if (valeurs.isEmpty()) return emptyList()
        val pf = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("portefeuille", null)?.let(LecturePortefeuille::portefeuille)
        return PagesBourse.de(valeurs, pf, masque(ctx))
    }

    /** Les valeurs à montrer, ou rien (pas appairé, pas le droit, aucune valeur suivie). */
    suspend fun charge(ctx: Context): List<LigneBourse> {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (Store(ctx).saved == null) { p.edit().clear().apply(); return emptyList() }
        if (System.currentTimeMillis() - p.getLong("lu", 0) !in 0..FRAIS_MS) {
            withTimeoutOrNull(10_000) {
                try {
                    val c = Site.client(ctx) ?: return@withTimeoutOrNull
                    val client = ClientBourse(c.porte())
                    // Le portefeuille : seulement au propriétaire d'Igor ; un refus (403) ou une panne le retire du widget.
                    val (corps, pf) = try {
                        client.listeEtCorps().second to (try { client.portefeuilleEtCorps().second } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null })
                    } finally { Site.keep(ctx, c) }
                    if (Store(ctx).saved != null) p.edit().putString("liste", corps).putLong("lu", System.currentTimeMillis())
                        .apply { if (pf != null) putString("portefeuille", pf) else remove("portefeuille") }.apply()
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

/** Une page de la bande : une valeur suivie, ou le portefeuille (croquis 145 E). */
data class PageBande(val nom: String, val prix: String, val variation: String, val hausse: Boolean?, val mini: List<Double>, val description: String)

/**
 * Les pages de la bande (croquis 145 E) : le portefeuille en tête quand il existe, puis chaque valeur ; une valeur
 * détenue dit sa plus-value depuis l'achat. [masque] (« Masquer les montants ») : seuls les pourcentages restent.
 */
object PagesBourse {
    fun de(valeurs: List<LigneBourse>, p: Portefeuille?, masque: Boolean): List<PageBande> {
        val tete = p?.takeIf { it.lignes.isNotEmpty() }?.let { pf ->
            val t = pf.total
            val sans = if (pf.manquantes > 0) " · sans ${pf.manquantes} valeur${if (pf.manquantes > 1) "s" else ""}" else ""
            val d = symbole(pf.devise)
            val prixT = when { t == null -> "—"; masque -> variation(t.plusValuePct); else -> "${prix(t.valeur)} $d" }
            val varT = when { t == null -> ""; masque -> "depuis l'achat"; else -> "${signe(t.plusValue)}${prix(kotlin.math.abs(t.plusValue))} $d · ${variation(t.plusValuePct)}" }
            PageBande("Portefeuille$sans", prixT, varT, t?.let { it.plusValue >= 0 }, emptyList(),
                if (t == null) "Portefeuille : aucun cours connu" else "Portefeuille : $prixT, $varT")
        }
        return listOfNotNull(tete) + valeurs.map { v ->
            val pv = p?.ligne(v.nom)?.plusValuePct
            val nom = if (pv != null) "${v.nom} · ${variation(pv)} depuis l'achat" else v.nom
            PageBande(nom, "${prix(v.cours)} ${v.devise}".trim(), variation(v.variation), v.variation?.let { it >= 0 }, v.mini,
                "${v.nom} : ${prix(v.cours)}, ${variation(v.variation)}")
        }
    }

    fun symbole(devise: String): String = when (devise.uppercase()) { "EUR" -> "€"; "USD" -> "$"; "GBP" -> "£"; else -> devise }
    private fun signe(v: Double) = if (v >= 0) "+" else "−"
}

object BandeBourse {
    const val HAUTEUR = PlaceLibre.BOURSE
    /** La largeur (dp) de chaque flèche ‹ ›. */
    const val FLECHE = 26f

    /**
     * Les pages de la bande (une par valeur) dans le ViewFlipper, à [hauteur] dp ; [page] est celle que les flèches ont
     * choisie (le défilement seul repart de là). Toucher une valeur ouvre l'écran Bourse.
     */
    fun vues(ctx: Context, valeurs: List<PageBande>, largeur: Float, hauteur: Float, dessin: Dessin, page: Int): RemoteViews {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_bourse)
        val ouvre = PendingIntent.getActivity(ctx, 7138, Intent(ctx, MainActivity::class.java)
            .putExtra(Ouverture.EXTRA_OUVRE, "panneau/bourse").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val pageL = largeur - if (valeurs.size > 1) 2 * FLECHE else 0f
        // Pas plus de [PageBourse.MAX_IMAGES] images à la fois, à partir de la page montrée : chaque page est une image,
        // et un portefeuille de 25 valeurs dépassait la mémoire des images d'un widget (« exceeds maximum bitmap memory »,
        // 20 décembre). Les flèches parcourent toujours toutes les valeurs (le widget est redessiné à partir d'elles).
        val montree = PageBourse.montree(page, valeurs.size)
        PageBourse.fenetre(montree, valeurs.size).forEach { i ->
            val v = valeurs[i]
            // Au pixel de l'écran, la page se pose telle quelle ; réduite par la mémoire permise, elle est agrandie à sa boîte.
            val vue = RemoteViews(ctx.packageName, if (dessin.bourseExacte) R.layout.widget_bourse_page_nette else R.layout.widget_bourse_page)
            // (Au-delà de [BudgetImages.PAGE_MAX], la page n'est plus dessinée plus haute : elle se centre dans sa bande.)
            vue.setImageViewBitmap(R.id.bourse_image, dessin.pageBourse(v.nom, v.prix, v.variation, v.hausse, v.mini, i, valeurs.size, pageL, minOf(hauteur, BudgetImages.PAGE_MAX)))
            vue.setContentDescription(R.id.bourse_image, v.description)
            vue.setOnClickPendingIntent(R.id.bourse_image, ouvre)
            rv.addView(R.id.bourse_flipper, vue)
        }
        if (valeurs.isNotEmpty()) rv.setDisplayedChild(R.id.bourse_flipper, 0)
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

    /** Les images dessinées à la fois, au plus. */
    const val MAX_IMAGES = 5

    /** Les pages dessinées : la montrée, puis les suivantes (en boucle), [MAX_IMAGES] au plus. */
    fun fenetre(montree: Int, n: Int): List<Int> = if (n <= 0) emptyList() else List(minOf(n, MAX_IMAGES)) { (montree + it) % n }
}
