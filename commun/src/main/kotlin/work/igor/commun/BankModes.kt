package work.igor.commun

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * The bank card's other modes (categories, operations, selected, budgets,
 * accounts), as the wall writes them: pure, tried on the JVM.
 */

private fun numOf(states: Map<String, EntityState>, id: String?, attr: String? = null): Double? {
    val s = id?.let(states::get) ?: return null
    val raw = if (attr != null) (s.attributes[attr] as? JsonPrimitive)?.content else s.state
    return raw?.toDoubleOrNull()?.takeIf { it.isFinite() }
}

/** « 1 234,50 € » (two decimals unless told). */
fun money(v: Double?, digits: Int = 2): String = if (v == null || !v.isFinite()) "—" else "${fr(v, digits)} €"
fun signedMoney(v: Double, digits: Int = 2): String = (if (v > 0) "+" else "") + money(v, digits)

/** « 2026-12-02 » → « 02/12/2026 ». */
fun dayText(iso: String?): String {
    val s = iso ?: return ""
    return if (Regex("^\\d{4}-\\d\\d-\\d\\d").containsMatchIn(s)) "${s.substring(8, 10)}/${s.substring(5, 7)}/${s.substring(0, 4)}" else s
}

data class BankRow(val name: String, val icon: String?, val amount: String, val negative: Boolean, val share: Float, val level: Level, val detail: String,
    /** A touch: the category's operations (its filter), or its budget to set. */
    val entity: String, val option: String? = null, val budget: String? = null)
data class BankRowsLook(val side: String, val rows: List<BankRow>, val empty: String?)

fun bankCategories(card: BankModeCard, states: Map<String, EntityState>): BankRowsLook {
    data class R(val k: BankCategory, val v: Double, val budget: Double?, val prev: Double?)
    var rows = card.categories.filter { states[it.entity] != null }
        .map { R(it, numOf(states, it.entity) ?: 0.0, numOf(states, it.entity, "budget"), numOf(states, it.entity, "previous_month")) }
    if (card.hideZero) rows = rows.filter { it.v > 0 || (it.budget ?: 0.0) != 0.0 }
    rows = rows.sortedByDescending { it.v }
    val total = rows.sumOf { it.v }
    val top = rows.firstOrNull()?.v?.takeIf { it != 0.0 } ?: 1.0
    return BankRowsLook(money(total, 0), rows.map { r ->
        val b = r.budget?.takeIf { it != 0.0 }
        val pct = if (b != null) r.v / b * 100 else r.v / top * 100
        BankRow(r.k.name, r.k.icon, money(r.v, 0) + (b?.let { " / ${fr(it, 0)} €" } ?: ""), b != null && r.v > b, (pct / 100).toFloat().coerceIn(0f, 1f),
            if (b == null) Level.None else if (r.v > b) Level.Bad else if (pct >= 80) Level.Warn else Level.Ok,
            listOfNotNull(if (total != 0.0) "${(r.v / total * 100).roundToInt()} % des dépenses" else null, r.prev?.takeIf { it != 0.0 }?.let { "${fr(it, 0)} € le mois dernier" }).joinToString(" · "),
            r.k.entity, r.k.option ?: r.k.name)
    }, if (rows.isEmpty()) "Aucune dépense ce mois-ci." else null)
}

sealed interface OpLine {
    data class Day(val text: String) : OpLine
    data class Op(val name: String, val amount: String, val positive: Boolean, val detail: String, val icon: String?) : OpLine
}
data class OperationsLook(val side: String, val summary: String?, val lines: List<OpLine>, val empty: String?)

fun bankOperations(card: BankModeCard, states: Map<String, EntityState>): OperationsLook {
    val st = card.entity?.let(states::get) ?: return OperationsLook("", null, emptyList(), "Capteur introuvable.")
    val a = st.attributes
    val key = card.attribute ?: if (a["operations"] != null) "operations" else "recent_transactions"
    val ops = (a[key] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()
    val total = (a["total"] as? JsonPrimitive)?.doubleOrNull
    var side = ""; var summary: String? = null
    if (total != null && (a["filter"] != null || a["period"] != null)) {
        val t = total.roundToInt()
        side = "$t opération${if (t > 1) "s" else ""}"
        val out = (a["sum_out"] as? JsonPrimitive)?.doubleOrNull
        summary = listOfNotNull(a.str("filter"), a.str("period")).joinToString(" · ") +
            (if (out != null) " · sorties ${money(out)} · entrées ${money((a["sum_in"] as? JsonPrimitive)?.doubleOrNull ?: 0.0)}" else "")
    }
    if (ops.isEmpty()) return OperationsLook(side, summary, emptyList(), "Aucune opération.")
    val lines = mutableListOf<OpLine>()
    var day: String? = null
    for (t in ops.take(card.limit)) {
        val date = t.text("date", 40)
        if (card.byDay && date != day) { day = date; lines += OpLine.Day(dayText(date)) }
        val amt = t.number("amount") ?: (t["amount"] as? JsonPrimitive)?.content?.toDoubleOrNull() ?: 0.0
        lines += OpLine.Op((t.text("merchant", 120) ?: t.text("label", 120) ?: "").trim(), signedMoney(amt), amt > 0,
            listOfNotNull(if (!card.byDay && date != null) dayText(date).take(5) else null, t.text("category_name", 80), t.text("account", 80),
                if (t.flag("pending")) "en attente" else null).filter { it.isNotBlank() }.joinToString(" · "),
            t.text("icon", 70)?.takeIf { Regex("^mdi:[a-z0-9-]{1,64}$").matches(it) })
    }
    return OperationsLook(side, summary, lines, null)
}

data class SelectedLook(val amount: String, val positive: Boolean, val name: String, val sub: String, val facts: List<Pair<String, String>>, val label: String?)

fun bankSelected(card: BankModeCard, states: Map<String, EntityState>): SelectedLook? {
    val st = card.entity?.let(states::get) ?: return null
    val a = st.attributes
    val amt = (a["amount"] as? JsonPrimitive)?.content?.toDoubleOrNull() ?: return null
    val d = a["detail"] as? JsonObject ?: JsonObject(emptyMap())
    val pos = (a["position"] as? JsonPrimitive)?.content?.takeIf { it != "null" }
    return SelectedLook(signedMoney(amt), amt > 0, st.state.take(120), listOfNotNull(a.str("category_name"), a.str("account")).joinToString(" · "),
        listOf("date d'achat" to dayText(a.str("date")), "comptabilisée le" to dayText(d.text("booking_date")),
            "statut" to if ((a["pending"] as? JsonPrimitive)?.content == "true") "en attente" else "comptabilisée",
            "position" to (pos?.let { "$it / ${a.str("total") ?: (a["total"] as? JsonPrimitive)?.content ?: ""}" } ?: "")).filter { it.second.isNotBlank() },
        a.str("label"))
}

data class BudgetsLook(val headLabel: String?, val head: String?, val headSub: String?, val headShare: Float, val headLevel: Level, val side: String, val rows: List<BankRow>, val empty: String?)

fun bankBudgets(card: BankModeCard, states: Map<String, EntityState>, today: LocalDate): BudgetsLook {
    data class R(val name: String, val icon: String?, val spent: Double, val budget: Double, val budgetEntity: String?, val entity: String) {
        val used get() = if (budget > 0) spent / budget * 100 else 0.0
        val over get() = budget > 0 && spent > budget
    }
    val st = card.entity?.let(states::get)
    var rows = card.categories.filter { states[it.entity] != null || states[it.budget ?: ""] != null }.map { k ->
        val b = numOf(states, k.budget) ?: numOf(states, k.entity, "budget") ?: 0.0
        R(k.name, k.icon, numOf(states, k.entity) ?: 0.0, b, k.budget, k.entity)
    }
    if (rows.isEmpty()) rows = ((st?.attributes?.get("budgets") as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()).map { r ->
        R(r.textOr("category", 80), null, r.number("spent") ?: 0.0, r.number("budget") ?: 0.0, null, card.entity ?: "")
    }
    val set = rows.filter { it.budget > 0 }
    var tb = set.sumOf { it.budget }; var ts = set.sumOf { it.spent }
    if (st != null && card.categories.isEmpty()) { tb = numOf(states, card.entity, "total_budget") ?: tb; ts = numOf(states, card.entity, "total_spent_budgeted") ?: ts }
    val left = tb - ts
    val days = today.lengthOfMonth() - today.dayOfMonth + 1
    val sorted = rows.sortedWith(compareByDescending<R> { it.budget > 0 }.thenByDescending { it.used }.thenByDescending { it.spent })
    return BudgetsLook(
        if (tb > 0) (if (left >= 0) "il te reste" else "budget dépassé de") else null,
        if (tb > 0) money(abs(left), 0) else null,
        if (tb > 0) "${fr(ts, 0)} € dépensés sur ${fr(tb, 0)} €" + (if (left > 0) " · ${fr(left / days, 0)} €/jour jusqu'à la fin du mois" else "") else null,
        if (tb > 0) (ts / tb).toFloat().coerceIn(0f, 1f) else 0f,
        if (ts > tb) Level.Bad else if (tb > 0 && ts / tb >= 0.8) Level.Warn else Level.Ok,
        if (set.isNotEmpty()) "${set.size} budget${if (set.size > 1) "s" else ""}" else "",
        sorted.map { r ->
            val setIt = r.budgetEntity != null
            if (r.budget > 0) {
                val l = r.budget - r.spent
                BankRow(r.name, if (r.over) "mdi:alert-circle" else r.icon ?: "mdi:target", if (l >= 0) "reste ${money(l, 0)}" else "dépassé de ${money(-l, 0)}", l < 0,
                    (r.used / 100).toFloat().coerceIn(0f, 1f), if (r.over) Level.Bad else if (r.used >= 80) Level.Warn else Level.Ok,
                    "${fr(r.spent, 0)} € sur ${fr(r.budget, 0)} €" + if (setIt) " · toucher pour changer" else "", r.entity, budget = r.budgetEntity)
            } else BankRow(r.name, r.icon ?: "mdi:target", money(r.spent, 0), false, 0f, Level.None,
                "pas de budget" + if (setIt) " · toucher pour en fixer un" else "", r.entity, budget = r.budgetEntity)
        },
        if (tb > 0) null else "Aucun budget pour l'instant : touchez une catégorie pour lui en donner un.",
    )
}

data class AccountSpending(val name: String, val sub: String, val rows: List<Triple<String, String, Float>>)

fun bankAccounts(card: BankModeCard, states: Map<String, EntityState>): List<AccountSpending> = card.accounts.mapNotNull { acc ->
    val st = acc.transactions?.let(states::get) ?: return@mapNotNull null
    val spent = numOf(states, acc.transactions, "month_spent") ?: 0.0
    val got = numOf(states, acc.transactions, "month_received") ?: 0.0
    val cats = (st.attributes["by_category"] as? JsonObject)?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.doubleOrNull?.let { k.take(80) to it } } ?: emptyList()
    AccountSpending(acc.name, "${fr(spent, 0)} € dépensés · ${fr(got, 0)} € reçus",
        cats.sortedByDescending { it.second }.take(40).map { (k, v) -> Triple(k, money(v, 0), if (spent != 0.0) (v / spent).toFloat().coerceIn(0f, 1f) else 0f) })
}

private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.take(500)?.takeIf { it.isNotBlank() }
