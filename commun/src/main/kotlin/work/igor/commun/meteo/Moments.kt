package work.igor.commun.meteo

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.meteo.LectureMeteo.entier
import work.igor.commun.meteo.LectureMeteo.instant
import work.igor.commun.meteo.LectureMeteo.texte

/*
 * Les « moments » du widget vivant (conception « météo et widgets », § 4.3) : l'événement `moment` du flux et
 * `GET /site/app/moment` portent le même objet `{v: 1, a, liste: [...] ≤ 5}`. Lu strictement : version 1, instant, liste
 * présents ; un moment illisible (niveau inconnu, sans phrase…) est écarté ; textes nettoyés et coupés aux bornes du
 * contrat ; une action dont `ouvre` n'est pas permis est écartée. Pur.
 */

enum class NiveauMoment(val cle: String) {
    SECURITE("securite"), ALERTE("alerte"), SAVOIR("savoir"), LOISIRS("loisirs"), JOURNEE("journee");
    companion object { fun de(s: String?) = entries.firstOrNull { it.cle == s } }
}

/** Ce qu'ouvre un bouton du widget vivant : rien d'autre que des pages (aucun appel de service depuis le widget). */
sealed interface OuvreMoment {
    val texte: String
    data object Meteo : OuvreMoment { override val texte = "meteo" }
    data object Agenda : OuvreMoment { override val texte = "agenda" }
    data object Conversation : OuvreMoment { override val texte = "conversation" }
    data object Demander : OuvreMoment { override val texte = "demander" }
    data class Tableau(val nom: String) : OuvreMoment { override val texte get() = "tableau/$nom" }

    companion object {
        private val TABLEAU = Regex("^tableau/([a-z0-9-]{1,60})$")
        fun lis(s: String?): OuvreMoment? = when (s) {
            null -> null
            "meteo" -> Meteo
            "agenda" -> Agenda
            "conversation" -> Conversation
            "demander" -> Demander
            else -> TABLEAU.matchEntire(s)?.let { Tableau(it.groupValues[1]) }
        }
    }
}

data class ActionMoment(val label: String, val ouvre: OuvreMoment)

data class Moment(
    val id: String, val niveau: NiveauMoment, val sujet: String, val phrase: String,
    /** Une sous-chaîne de [phrase] à colorer, ou null. */
    val mot: String?, val source: String, val depuis: Long, val actions: List<ActionMoment>,
)

data class MomentListe(val a: Long, val liste: List<Moment>)

object Moments {
    const val MAX = 5
    const val PHRASE_MAX = 90
    const val SOURCE_MAX = 40
    const val LABEL_MAX = 24
    private val SUJET = Regex("^[\\p{L}\\p{N}_-]{1,20}$")
    private val SUJETS_LOISIRS = setOf("loisirs", "homelab")

    fun lis(s: String): MomentListe? = LectureMeteo.objet(s)?.let(::lis)

    fun lis(o: JsonObject): MomentListe? {
        if (o.entier("v") != 1L) return null
        val a = o.instant("a") ?: return null
        val l = o["liste"] as? JsonArray ?: return null
        return MomentListe(a, l.asSequence().mapNotNull { (it as? JsonObject)?.let(::moment) }.take(MAX).toList())
    }

    private fun moment(o: JsonObject): Moment? {
        val id = o.texte("id", 80)?.takeIf { it.isNotEmpty() } ?: return null
        val niveau = NiveauMoment.de(o.texte("niveau", 10)) ?: return null
        val sujet = o.texte("sujet", 20)?.lowercase()?.takeIf { SUJET.matches(it) } ?: return null
        val phrase = o.texte("phrase", PHRASE_MAX)?.takeIf { it.isNotEmpty() } ?: return null
        val mot = o.texte("mot", PHRASE_MAX)?.takeIf { it.isNotEmpty() && phrase.contains(it) }
        val actions = (o["actions"] as? JsonArray).orEmpty().mapNotNull { e ->
            val a = e as? JsonObject ?: return@mapNotNull null
            val label = a.texte("label", LABEL_MAX)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            ActionMoment(label, OuvreMoment.lis(a.texte("ouvre", 80)) ?: return@mapNotNull null)
        }.take(2)
        return Moment(id, niveau, sujet, phrase, mot, o.texte("source", SOURCE_MAX) ?: "", o.instant("depuis") ?: 0, actions)
    }

    /** Le widget « Igor · loisirs et homelab » : les sujets `loisirs` et `homelab` seulement, dans l'ordre du site. */
    fun loisirsEtHomelab(l: MomentListe) = l.copy(liste = l.liste.filter { it.sujet in SUJETS_LOISIRS })

    /** L'objet réécrit (pour le cache des widgets), relu par [lis] à l'identique. */
    fun ecris(l: MomentListe): String = JsonObject(mapOf(
        "v" to JsonPrimitive(1), "a" to JsonPrimitive(l.a),
        "liste" to JsonArray(l.liste.map { m ->
            JsonObject(mapOf(
                "id" to JsonPrimitive(m.id), "niveau" to JsonPrimitive(m.niveau.cle), "sujet" to JsonPrimitive(m.sujet),
                "phrase" to JsonPrimitive(m.phrase), "mot" to (m.mot?.let(::JsonPrimitive) ?: JsonNull),
                "source" to JsonPrimitive(m.source), "depuis" to JsonPrimitive(m.depuis),
                "actions" to JsonArray(m.actions.map { a -> JsonObject(mapOf("label" to JsonPrimitive(a.label), "ouvre" to JsonPrimitive(a.ouvre.texte))) }),
            ))
        }),
    )).toString()
}
