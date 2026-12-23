package work.igor.telephone.widgets

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.BankAccount
import work.igor.commun.Board
import work.igor.commun.ComptesCourants
import work.igor.commun.SiteException
import work.igor.telephone.Site
import work.igor.telephone.Store

/** Ce que le widget montre des comptes ; [masque] : « Masquer les montants », le même réglage que la Bourse. */
data class ComptesAffiches(val c: ComptesCourants, val masque: Boolean)

/**
 * Les comptes courants du widget (croquis 189 A), lus sur le site au plus toutes les 15 minutes. Seulement sur le
 * téléphone du propriétaire d'Igor (`admin`) : pour un autre membre, rien n'est demandé ni gardé.
 */
object DonneesComptes {
    const val PREFS = "igor-comptes"
    private const val FRAIS_MS = 15 * 60_000L
    /** Où est la carte Banque : cherché une fois par jour (cela lit tous les tableaux). */
    private const val CARTE_MS = 24 * 3_600_000L

    suspend fun lis(ctx: Context): ComptesAffiches? {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (Store(ctx).saved == null) { oublie(ctx); return null }
        val maintenant = System.currentTimeMillis()
        if (maintenant - p.getLong("lu", 0) !in 0..FRAIS_MS) withTimeoutOrNull(12_000) {
            try {
                val c = Site.client(ctx) ?: return@withTimeoutOrNull
                try {
                    if (c.me()?.admin != true) { p.edit().clear().putLong("lu", maintenant).apply(); return@withTimeoutOrNull }
                    var carte = comptes(p.getStringSet("carte", null))
                    if (carte.isEmpty() || maintenant - p.getLong("carteLue", 0) !in 0..CARTE_MS) {
                        carte = emptyList()
                        for (t in c.tableaux().take(12)) {
                            val ici = try { ComptesCourants.trouve(Board.of(c.tableau(t.urlPath))) } catch (e: CancellationException) { throw e } catch (e: SiteException) { if (e.status == 401) throw e else emptyList() }
                            if (ici.size > carte.size) carte = ici
                        }
                        p.edit().putStringSet("carte", carte.mapIndexed { i, a -> "$i|${a.balance}|${a.name}" }.toSet()).putLong("carteLue", maintenant).apply()
                    }
                    val soldes = if (carte.isEmpty()) null else ComptesCourants.de(carte, c.states())
                    if (Store(ctx).saved != null) p.edit().putLong("lu", maintenant).apply { if (soldes != null) putString("soldes", ComptesCourants.ecris(soldes)) else remove("soldes") }.apply()
                } finally { Site.keep(ctx, c) }
            } catch (e: CancellationException) { throw e } catch (e: SiteException) {
                if (e.status == 401 || e.status == 403) p.edit().clear().putLong("lu", maintenant).apply()
            } catch (_: Exception) {}
        }
        return ComptesCourants.lis(p.getString("soldes", null))?.let { ComptesAffiches(it, DonneesBourse.masque(ctx)) }
    }

    private fun comptes(s: Set<String>?): List<BankAccount> = s.orEmpty().sorted().mapNotNull { l ->
        l.split('|', limit = 3).takeIf { it.size == 3 }?.let { BankAccount(it[2], it[1]) }
    }

    fun oublie(ctx: Context) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply() }
}
