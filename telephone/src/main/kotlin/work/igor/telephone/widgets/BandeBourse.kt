package work.igor.telephone.widgets

import android.content.Context
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.SiteException
import work.igor.commun.bourse.ClientBourse
import work.igor.commun.bourse.LectureBourse
import work.igor.commun.bourse.LigneBourse
import work.igor.commun.bourse.LecturePortefeuille
import work.igor.commun.bourse.Portefeuille
import work.igor.telephone.Site
import work.igor.telephone.Store
import work.igor.telephone.bourse.prix
import work.igor.telephone.bourse.variation

/*
 * La Bourse du widget vivant (croquis 186 : une liste, sans flèches ; elle montre les valeurs qui tiennent, dans l'ordre
 * de la liste du mur). Vos valeurs (`GET /site/app/bourse`), relues au plus toutes les 15 min quand Android redessine le
 * widget ; hors ligne, la dernière lecture. Toucher la liste ouvre l'écran Bourse. Des cours indicatifs.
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
data class PageBande(val nom: String, val prix: String, val variation: String, val hausse: Boolean?, val mini: List<Double>, val description: String,
    /** La petite ligne sous le nom : la plus-value depuis l'achat d'une valeur détenue. */
    val sous: String? = null)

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
            // « Masquer les montants » : le pourcentage seul, jamais une somme.
            val prixT = when { t == null -> "—"; masque -> ""; else -> "${prix(t.valeur)} $d" }
            val varT = t?.let { variation(it.plusValuePct) }.orEmpty()
            val sous = when { t == null -> null; masque -> "depuis l'achat$sans"; else -> "${signe(t.plusValue)}${prix(kotlin.math.abs(t.plusValue))} $d depuis l'achat$sans" }
            PageBande("Portefeuille", prixT, varT, t?.let { it.plusValue >= 0 }, emptyList(),
                if (t == null) "Portefeuille : aucun cours connu" else "Portefeuille : " + listOf(prixT, varT, sous).filter { !it.isNullOrEmpty() }.joinToString(", "), sous)
        }
        return listOfNotNull(tete) + valeurs.map { v ->
            val pv = p?.ligne(v.nom)?.plusValuePct
            PageBande(v.nom, "${prix(v.cours)} ${v.devise}".trim(), variation(v.variation), v.variation?.let { it >= 0 }, v.mini,
                "${v.nom} : ${prix(v.cours)}, ${variation(v.variation)}", pv?.let { "${variation(it)} depuis l'achat" })
        }
    }

    fun symbole(devise: String): String = when (devise.uppercase()) { "EUR" -> "€"; "USD" -> "$"; "GBP" -> "£"; else -> devise }
    private fun signe(v: Double) = if (v >= 0) "+" else "−"
}
