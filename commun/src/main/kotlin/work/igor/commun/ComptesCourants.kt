package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import kotlin.math.abs

/**
 * Les comptes courants du widget (croquis 189, planche A) : ceux de la carte Banque d'un tableau, avec leur solde. Aucune
 * connexion à la banque ici : les soldes sont ceux que le site montre déjà. [comptes] : le nom et le solde, seulement les connus.
 */
data class ComptesCourants(val comptes: List<Pair<String, Double>>) {
    val total: Double get() = comptes.sumOf { it.second }
    /** L'écart entre les deux comptes ; null quand il n'y en a pas exactement deux. */
    val ecart: Double? get() = if (comptes.size == 2) abs(comptes[0].second - comptes[1].second) else null

    companion object {
        const val MAX = 4

        private val EPARGNE = Regex("livret|épargne|epargne|\\b(ldd|ldds|lep|pel|cel|pea|per)\\b|assurance|titres", RegexOption.IGNORE_CASE)

        /**
         * Les comptes courants de [b] : la carte Banque qui en montre le plus (celle de l'accueil n'en a souvent qu'un).
         * L'épargne est écartée, et deux noms branchés sur le même solde ne comptent qu'une fois. Vide sans carte.
         */
        fun trouve(b: Board): List<BankAccount> {
            fun plates(l: List<Card>): List<Card> = l.flatMap { if (it is Card.Grid) plates(it.cards) else listOf(it) }
            return b.views.flatMap { plates(it.columns.flatten()) }.map { c ->
                val l = when (c) {
                    is BankCard -> c.accounts
                    is BankModeCard -> c.accounts.mapNotNull { a -> a.balance?.let { BankAccount(a.name, it) } }
                    else -> emptyList()
                }
                l.filterNot { EPARGNE.containsMatchIn(it.name) }.distinctBy { it.balance }.take(MAX)
            }.maxByOrNull { it.size }.orEmpty()
        }

        /** Les soldes lus dans [etats] ; un compte sans solde lisible est laissé de côté, null s'il n'en reste aucun. */
        fun de(l: List<BankAccount>, etats: List<EntityState>): ComptesCourants? {
            val m = etats.associateBy { it.entityId }
            return l.mapNotNull { c -> m[c.balance]?.state?.toDoubleOrNull()?.takeIf { it.isFinite() }?.let { c.name to it } }.takeIf { it.isNotEmpty() }?.let(::ComptesCourants)
        }

        fun ecris(c: ComptesCourants): String = buildJsonArray { for ((n, v) in c.comptes) add(buildJsonObject { put("nom", n); put("solde", v) }) }.toString()

        fun lis(s: String?): ComptesCourants? = runCatching { Json.parseToJsonElement(s ?: "") as? JsonArray }.getOrNull()?.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val n = (o["nom"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            n to ((o["solde"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null)
        }?.takeIf { it.isNotEmpty() }?.let(::ComptesCourants)
    }
}
