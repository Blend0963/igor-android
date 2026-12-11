package work.igor.commun.degrade

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.LocalDate

/** Où le compteur du jour est gardé (des préférences privées sur Android). */
interface SupportPlafond {
    fun lis(): String?
    fun ecris(valeur: String)
}

/**
 * Le plafond du mode dégradé : [max] appels à Mistral par jour et par appareil (compteur local), pour que la dépense
 * reste bornée même si quelque chose boucle. Chaque appel compte (un tour d'outil aussi).
 */
class PlafondDegrade(private val support: SupportPlafond, val max: Int = MAX) {
    private fun lu(jour: LocalDate): Int {
        val t = support.lis() ?: return 0
        val (j, n) = t.split(' ').takeIf { it.size == 2 } ?: return 0
        return if (j == jour.toString()) n.toIntOrNull()?.coerceAtLeast(0) ?: max else 0
    }

    /** Un appel de plus aujourd'hui ; faux : le plafond est atteint. Un verrou commun : chaque appel crée son plafond. */
    fun prends(jour: LocalDate): Boolean = synchronized(VERROU) {
        val n = lu(jour)
        if (n >= max) return false
        support.ecris("$jour ${n + 1}")
        true
    }

    fun restants(jour: LocalDate): Int = synchronized(VERROU) { (max - lu(jour)).coerceAtLeast(0) }

    companion object {
        private val VERROU = Any()
        const val MAX = 60
        const val MESSAGE = "Le mode dégradé a atteint sa limite du jour (60 appels à Mistral). Il reprendra demain, ou dès que le site d'Igor répondra."
    }
}

/** Un échange du mode dégradé : la question, la réponse, l'heure. */
data class EchangeDegrade(val question: String, val reponse: String, val a: Long)

/**
 * Les échanges du mode dégradé, gardés (fichier privé) pour être rendus au site à son retour ; [MAX] au plus, les plus
 * anciens partent. Relue avec méfiance : un échange mal formé est laissé de côté.
 */
data class FileDegradee(val echanges: List<EchangeDegrade>) {
    /** Ajoute [e] ; les échanges de plus de 7 jours (avant [e]) s'en vont. */
    fun ajoute(e: EchangeDegrade): FileDegradee =
        FileDegradee((echanges.filter { e.a - it.a <= AGE_MAX_MS } + e.copy(question = e.question.take(QUESTION_MAX), reponse = e.reponse.take(REPONSE_MAX))).takeLast(MAX))

    fun texte(): String = JsonArray(echanges.map {
        JsonObject(mapOf("q" to JsonPrimitive(it.question), "r" to JsonPrimitive(it.reponse), "a" to JsonPrimitive(it.a)))
    }).toString()

    companion object {
        const val MAX = 200
        const val QUESTION_MAX = 2_000
        const val REPONSE_MAX = 4_000
        /** Un échange plus vieux que 7 jours est oublié. */
        const val AGE_MAX_MS = 7 * 86_400_000L
        private val json = Json { ignoreUnknownKeys = true }

        fun vide() = FileDegradee(emptyList())

        /** La file relue ; les échanges de plus de 7 jours avant [maintenant] sont oubliés. */
        fun lis(texte: String?, maintenant: Long = System.currentTimeMillis()): FileDegradee {
            if (texte == null) return vide()
            val l = runCatching { json.parseToJsonElement(texte) as? JsonArray }.getOrNull() ?: return vide()
            return FileDegradee(l.mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                fun s(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
                EchangeDegrade(
                    s("q")?.take(QUESTION_MAX) ?: return@mapNotNull null, s("r")?.take(REPONSE_MAX) ?: return@mapNotNull null,
                    (o["a"] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull ?: return@mapNotNull null,
                )
            }.filter { maintenant - it.a <= AGE_MAX_MS }.takeLast(MAX))
        }
    }
}
