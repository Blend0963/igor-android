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

/**
 * Un échange du mode dégradé : la question, la réponse, l'heure, et son identifiant (un uuid : le site ne range pas
 * deux fois le même). Sans identifiant donné, un uuid tiré de l'heure et de la question (le même à chaque lecture).
 */
data class EchangeDegrade(val question: String, val reponse: String, val a: Long, val id: String = idDe(question, a)) {
    companion object {
        val UUID = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
        fun idDe(question: String, a: Long): String = java.util.UUID.nameUUIDFromBytes("$a\n$question".toByteArray(Charsets.UTF_8)).toString()
        /** Un échange neuf : un uuid au hasard. */
        fun neuf(question: String, reponse: String, a: Long) = EchangeDegrade(question, reponse, a, java.util.UUID.randomUUID().toString())
    }
}

/**
 * Les échanges du mode dégradé, gardés (fichier privé) pour être rendus au site à son retour ; [MAX] au plus, les plus
 * anciens partent. Relue avec méfiance : un échange mal formé est laissé de côté.
 */
data class FileDegradee(val echanges: List<EchangeDegrade>) {
    /** Ajoute [e] ; les échanges de plus de 7 jours (avant [e]) s'en vont. */
    fun ajoute(e: EchangeDegrade): FileDegradee =
        FileDegradee((echanges.filter { e.a - it.a <= AGE_MAX_MS } + e.copy(question = e.question.take(QUESTION_MAX), reponse = e.reponse.take(REPONSE_MAX))).takeLast(MAX))

    /** La file sans les échanges [ids] (versés au site). */
    fun sans(ids: Set<String>): FileDegradee = FileDegradee(echanges.filter { it.id !in ids })

    fun texte(): String = JsonArray(echanges.map {
        JsonObject(mapOf("id" to JsonPrimitive(it.id), "q" to JsonPrimitive(it.question), "r" to JsonPrimitive(it.reponse), "a" to JsonPrimitive(it.a)))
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
                val q = s("q")?.take(QUESTION_MAX) ?: return@mapNotNull null
                val a = (o["a"] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull ?: return@mapNotNull null
                EchangeDegrade(q, s("r")?.take(REPONSE_MAX) ?: return@mapNotNull null, a,
                    s("id")?.lowercase()?.takeIf(EchangeDegrade.UUID::matches) ?: EchangeDegrade.idDe(q, a))
            }.filter { maintenant - it.a <= AGE_MAX_MS }.takeLast(MAX))
        }
    }
}
