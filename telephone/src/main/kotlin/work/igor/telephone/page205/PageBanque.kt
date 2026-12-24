package work.igor.telephone.page205

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import work.igor.commun.BankCard
import work.igor.commun.BankModeCard
import work.igor.commun.BankShow
import work.igor.commun.Board
import work.igor.commun.Card
import work.igor.commun.Level
import work.igor.commun.Money
import work.igor.commun.OpLine
import work.igor.commun.TileSpec
import work.igor.commun.View
import work.igor.commun.bankCategories
import work.igor.commun.bankOperations
import work.igor.commun.selectCall
import work.igor.telephone.VueDuTableau
import work.igor.telephone.cards.CardEnv
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * ===== Banque (croquis 205) =====
 * Le tableau de la banque, une seule page : le total, le mois, les catégories, les dernières opérations. Les trois tuiles
 * ouvrent ses vues telles qu'elles sont (dépenses, budgets, comptes), avec le retour vers cette page.
 */

private val View.cartes: List<Card> get() = columns.flatten()

/** Le tableau de la banque : celui dont une vue porte son total. */
internal fun Board.estLaBanque(): Boolean = tabs.any { v -> v.cartes.any { it is BankCard && it.total != null } } && tabs.any { v -> v.cartes.any { it is BankModeCard } }

/** Le mois : dépensé, budget, et leur part ; null quand rien n'est connu. */
internal data class MoisBanque(val depense: Double?, val budget: Double?, val recu: Double?) {
    val reste get() = if (depense != null && budget != null) budget - depense else null
    val part: Float? get() = if (depense != null && budget != null && budget > 0) (depense / budget).toFloat().coerceIn(0f, 1f) else null
}
internal fun moisDeLaBanque(c: BankCard, env: CardEnv): MoisBanque? {
    fun n(id: String?, attribut: String? = null) = id?.let(env.states::get)?.let { s -> (if (attribut == null) s.state else (s.attributes[attribut] as? kotlinx.serialization.json.JsonPrimitive)?.content)?.toDoubleOrNull()?.takeIf(Double::isFinite) }
    val budget = n(c.budgets, "total_budget")?.takeIf { it > 0 }
    // La jauge compare ce qui se compare : la dépense suivie par les budgets, s'il y en a.
    val m = MoisBanque((if (budget != null) n(c.budgets, "total_spent_budgeted") else null) ?: n(c.spent), budget, n(c.income))
    return m.takeIf { it.depense != null || it.recu != null }
}

private const val OPERATIONS_MONTREES = 5
private const val CATEGORIES_MONTREES = 6

@Composable
fun PageBanque(b: Board, courante: String, onPage: (String) -> Unit, env: CardEnv) {
    val vueDuTotal = b.tabs.firstOrNull { v -> v.cartes.any { it is BankCard } } ?: return
    // Une vue de la banque ouverte depuis une tuile (ou un lien) : telle quelle.
    b.view(courante)?.takeIf { it.path != vueDuTotal.path }?.let { v -> PageExistante { VueDuTableau(v, env, false) }; return }
    val toutes = b.views.flatMap { it.cartes }
    val c = vueDuTotal.cartes.firstNotNullOf { it as? BankCard }
    fun carte(s: BankShow) = toutes.firstNotNullOfOrNull { x -> (x as? BankModeCard)?.takeIf { it.show == s } }
    fun vue(s: BankShow) = b.views.firstOrNull { v -> v.path != vueDuTotal.path && v.cartes.any { it is BankModeCard && it.show == s } }
    val total = c.total?.let(env.states::get)?.state?.toDoubleOrNull()?.takeIf(Double::isFinite)
    val mois = moisDeLaBanque(c, env)
    PageObjet(objet = {
        Text("Tous mes comptes", style = mots(25, Tons.pale))
        GrosChiffre(if (total == null) "—" else Money.euros(total))
        if (mois != null) Carte("Ce mois-ci", Modifier.padding(top = 28.u), onClick = vue(BankShow.Budgets)?.let { v -> { onPage(v.path) } }) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(mois.depense?.let { "Dépensé ${Money.euros(it)}" } ?: "Reçu ${Money.euros(mois.recu)}", style = mots(27, Tons.clair))
                val r = mois.reste
                if (r != null) Text(if (r >= 0) "reste ${Money.euros(r)}" else "dépassé de ${Money.euros(abs(r))}", style = mots(27, if (r >= 0) Tons.pale else Tons.ambre))
                else if (mois.depense != null && mois.recu != null) Text("reçu ${Money.euros(mois.recu)}", style = mots(27, Tons.pale))
            }
            mois.part?.let { Jauge205(it, Brush.horizontalGradient(listOf(Tons.ambre.copy(alpha = .4f), Tons.ambre)), Modifier.padding(top = 18.u), hauteur = 20) }
        }
    }) {
        carte(BankShow.Categories)?.let { k ->
            val r = bankCategories(k, env.states)
            Carte("Par catégorie") {
                r.empty?.let { Text(it, style = mots(26, Tons.pale)) }
                // La plus grosse aux deux tiers de la jauge, les autres à sa mesure.
                val haut = r.rows.maxOfOrNull { x -> env.states[x.entity]?.state?.toDoubleOrNull() ?: 0.0 } ?: 0.0
                val couleurs = listOf(Tons.vert, Tons.bleu, Tons.ambre, Tons.rose, Tons.sarcelle, Tons.violet)
                r.rows.take(CATEGORIES_MONTREES).forEachIndexed { i, x ->
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) {
                        // Comme avant : ses opérations, filtrées ; sinon sa fiche.
                        val appel = k.filter?.let(env.states::get)?.let { f -> x.option?.let { selectCall(f, it) } }
                        val ou = k.operations
                        if (appel != null && ou != null) { env.onCall(appel); env.onGo(ou) } else env.onLong(TileSpec(x.entity, x.name, x.icon))
                    }.heightIn(min = 66.u), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.u)) {
                        val v = env.states[x.entity]?.state?.toDoubleOrNull() ?: 0.0
                        Text(x.name, style = mots(26, Tons.clair), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(150.u))
                        Jauge205(if (haut > 0) (v / haut * .62).toFloat() else 0f, if (x.level == Level.Bad) Tons.orange else couleurs[i % couleurs.size], Modifier.weight(1f))
                        Text(Money.euros(v.roundToInt().toDouble()), style = chiffres(26, if (x.level == Level.Bad) Tons.orange else Tons.clair), maxLines = 1, softWrap = false, textAlign = TextAlign.End, modifier = Modifier.width(96.u))
                    }
                }
            }
        }
        carte(BankShow.Operations)?.let { k ->
            val r = bankOperations(k, env.states)
            Carte("Dernières opérations") {
                r.empty?.let { Text(it, style = mots(26, Tons.pale)) }
                var jour = ""; val l = buildList { r.lines.forEach { x -> when (x) { is OpLine.Day -> jour = x.text; is OpLine.Op -> add(jour to x) } } }
                l.take(OPERATIONS_MONTREES).forEachIndexed { i, (j, o) ->
                    Ligne(Traits205.depenses, o.name.ifBlank { "Opération" }, listOf(quandOperation(j, env.now().toLocalDate()), o.detail).filter { it.isNotBlank() }.joinToString(" · "), o.amount.replaceFirst("-", "− ").replaceFirst("+", "+ ").replace(",00", ""),
                        if (o.positive) Tons.vert else Tons.gris, i == 0, onClick = (vue(BankShow.Operations) ?: vue(BankShow.Selected))?.let { v -> { onPage(v.path) } })
                }
            }
        }
        val tuiles = listOf(Triple(BankShow.Categories, "Dépenses", Traits205.depenses), Triple(BankShow.Budgets, "Budgets", Traits205.courbe), Triple(BankShow.Accounts, "Comptes", Traits205.depenses))
        val prises = mutableSetOf<String>()
        val vues = tuiles.mapNotNull { (s, n, t) -> (vue(s) ?: if (s == BankShow.Categories) vue(BankShow.Operations) else null)?.takeIf { prises.add(it.path) }?.let { v -> Triple(n, t, v) } }
        if (vues.isNotEmpty()) Grille(3, vues.map { (n, t, v) -> { m -> Tuile(t, n, "", m, onClick = { onPage(v.path) }) } })
        // Les soldes de chaque compte, et les vues que les trois tuiles ne montrent pas.
        if (c.accounts.isNotEmpty()) Carte("Chaque compte") {
            c.accounts.forEachIndexed { i, a -> Ligne(null, a.name, null, Money.euros(env.states[a.balance]?.state?.toDoubleOrNull()), premiere = i == 0) }
        }
        val reste = b.tabs.filter { v -> v.path != vueDuTotal.path && vues.none { it.third.path == v.path } }
        if (reste.isNotEmpty()) Discrets { reste.forEach { v -> Discret(v.title) { onPage(v.path) } } }
    }
}

/** « 23/12/2026 » dit comme on parle : aujourd'hui, hier, le jour de la semaine, sinon la date courte. */
internal fun quandOperation(jour: String, aujourdhui: java.time.LocalDate): String {
    val d = runCatching { java.time.LocalDate.parse(jour, java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) }.getOrNull() ?: return jour
    return when (java.time.temporal.ChronoUnit.DAYS.between(d, aujourdhui)) {
        0L -> "aujourd'hui"; 1L -> "hier"
        in 2L..6L -> d.format(java.time.format.DateTimeFormatter.ofPattern("EEEE", java.util.Locale.FRENCH))
        else -> d.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", java.util.Locale.FRENCH))
    }
}
