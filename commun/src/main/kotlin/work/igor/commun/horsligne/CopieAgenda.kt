package work.igor.commun.horsligne

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import java.time.LocalDate

/**
 * Les dernières lectures de l'agenda gardées par le téléphone, telles que le site les a données (calendriers et
 * événements), par période ; [MAX] au plus, les plus anciennes lues partent. Sans site, l'agenda les montre.
 */
data class CopieAgenda(val lectures: List<Lecture>) {
    data class Lecture(val de: LocalDate, val a: LocalDate, val calendriers: String, val evenements: String, val lu: Long)

    fun lecture(de: LocalDate, a: LocalDate): Lecture? = lectures.lastOrNull { it.de == de && it.a == a }

    fun garde(de: LocalDate, a: LocalDate, calendriers: String, evenements: String, lu: Long): CopieAgenda =
        CopieAgenda((lectures.filter { it.de != de || it.a != a } + Lecture(de, a, calendriers, evenements, lu)).takeLast(MAX))

    fun texte(): String = JsonArray(lectures.map {
        JsonObject(mapOf("de" to JsonPrimitive(it.de.toString()), "a" to JsonPrimitive(it.a.toString()),
            "c" to JsonPrimitive(it.calendriers), "e" to JsonPrimitive(it.evenements), "lu" to JsonPrimitive(it.lu)))
    }).toString()

    companion object {
        const val MAX = 6
        private val json = Json { ignoreUnknownKeys = true }

        fun vide() = CopieAgenda(emptyList())

        fun lis(texte: String?): CopieAgenda {
            if (texte == null) return vide()
            val l = runCatching { json.parseToJsonElement(texte) as? JsonArray }.getOrNull() ?: return vide()
            return CopieAgenda(l.mapNotNull { e ->
                runCatching {
                    val o = e as JsonObject
                    fun s(k: String) = (o[k] as JsonPrimitive).contentOrNull!!
                    Lecture(LocalDate.parse(s("de")), LocalDate.parse(s("a")), s("c"), s("e"), (o["lu"] as JsonPrimitive).longOrNull!!)
                }.getOrNull()
            }.takeLast(MAX))
        }
    }
}
