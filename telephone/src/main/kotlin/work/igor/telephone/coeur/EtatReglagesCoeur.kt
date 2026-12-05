package work.igor.telephone.coeur

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.coeur.ChampReglage
import work.igor.commun.coeur.CodeHa
import work.igor.commun.coeur.EtatLienHa
import work.igor.commun.coeur.ReglagesCoeur
import work.igor.commun.coeur.ReglagesCoeurWire
import work.igor.commun.coeur.TypeReglage

/*
 * Les réglages du cœur dans l'application (contrat K2, section « Réglages d'Igor ») : l'état pur. Chaque valeur se
 * modifie comme du texte, puis part avec son type (nombre, oui/non, liste) ; une valeur fausse est dite avant l'envoi.
 * Les secrets sont écrits seulement ; ce qui est tapé n'apparaît dans aucun toString.
 */

/** Un secret qui part : la clé, et la valeur, jamais montrée. */
class SecretEnvoi(val cle: String, val valeur: String) {
    override fun toString() = "SecretEnvoi($cle, valeur masquée)"
}

data class ReglagesCoeurEtat(
    val reglages: ReglagesCoeur? = null,
    val probleme: String? = null,
    /** Les valeurs modifiées, en texte, clé → texte. */
    val brouillon: Map<String, String> = emptyMap(),
    val erreurs: Map<String, String> = emptyMap(),
    /** La famille dépliée. */
    val famille: String? = null,
    /** Le secret dont le champ est ouvert. */
    val secret: String? = null,
    val secretTape: String = "",
    val secretEfface: String? = null,
    val redemarrer: Boolean = false,
    val historique: Boolean = false,
    val dit: String? = null,
    val occupe: Boolean = false,
    /** Le lien avec Home Assistant (K1) ; null : pas encore lu, ou site trop ancien. */
    val lienHa: EtatLienHa? = null,
    /** Le code d'appairage montré en grand, tant qu'il vit. */
    val codeHa: CodeHa? = null,
    /** La feuille « Délier Home Assistant ? » est ouverte. */
    val delierHa: Boolean = false,
) {
    override fun toString() = "ReglagesCoeurEtat(brouillon=${brouillon.keys}, erreurs=$erreurs, secret=$secret, " +
        "secretTape=${if (secretTape.isEmpty()) "vide" else "masqué"}, occupe=$occupe)"

    fun champ(cle: String): ChampReglage? = reglages?.schema?.firstOrNull { it.cle == cle }

    /** Le texte montré pour une clé : le brouillon, sinon la valeur (ou le défaut). */
    fun texte(cle: String): String = brouillon[cle] ?: texteDe(reglages?.valeurs?.get(cle) ?: champ(cle)?.defaut)

    fun change(cle: String, t: String) = copy(brouillon = brouillon + (cle to t), erreurs = erreurs - cle, dit = null)

    fun annule() = copy(brouillon = emptyMap(), erreurs = emptyMap())

    /** Ce qui part (valeurs typées, seulement celles qui changent), et les erreurs trouvées avant l'envoi. */
    fun envoi(): Pair<Map<String, JsonElement>, Map<String, String>> {
        val r = reglages ?: return emptyMap<String, JsonElement>() to emptyMap()
        val pret = mutableMapOf<String, JsonElement>()
        val err = mutableMapOf<String, String>()
        for ((cle, t) in brouillon) {
            val c = champ(cle) ?: continue
            val v = valeurDe(c, t, r.valeurs[cle])
            val pb = v?.let { ReglagesCoeurWire.probleme(c, it) } ?: "Valeur illisible."
            if (v == null || ReglagesCoeurWire.probleme(c, v) != null) { err[cle] = pb; continue }
            if (v != r.valeurs[cle]) pret[cle] = v
        }
        return pret to err
    }

    fun saisitSecret(cle: String) = copy(secret = cle, secretTape = "", secretEfface = null, dit = null)
    fun tapeSecret(t: String) = if (secret == null) this else copy(secretTape = t)
    /** Délié : plus de code montré, l'état devient « pas lié ». */
    fun delieHa() = copy(lienHa = EtatLienHa(false, null, null), codeHa = null, delierHa = false)

    fun fermeSecret() = copy(secret = null, secretTape = "", secretEfface = null)

    /** « Envoyer » : la valeur quitte l'état tout de suite. */
    fun envoieSecret(): Pair<ReglagesCoeurEtat, SecretEnvoi?> {
        val cle = secret ?: return this to null
        if (secretTape.isBlank()) return copy(dit = "Saisissez la nouvelle valeur.") to null
        return copy(secret = null, secretTape = "") to SecretEnvoi(cle, secretTape)
    }

    companion object {
        /** Les noms des secrets du contrat K2. */
        val SECRETS = mapOf("mistral" to "Clé de Mistral", "cle_modele" to "Clé du modèle (compatible OpenAI)", "local_cle" to "Clé du modèle local")

        fun texteDe(v: JsonElement?): String = when (v) {
            null -> ""
            is JsonNull -> ""
            is JsonPrimitive -> v.content
            is JsonArray -> v.joinToString("\n") { (it as? JsonPrimitive)?.content ?: it.toString() }
            is JsonObject -> v.entries.joinToString("\n") { (k, x) -> "$k = ${(x as? JsonPrimitive)?.content ?: x}" }
        }

        /** Le texte rendu à son type ; [avant] dit si une liste était un objet (« clé = valeur » par ligne). */
        fun valeurDe(c: ChampReglage, t: String, avant: JsonElement?): JsonElement? = when (c.type) {
            TypeReglage.NOMBRE -> t.trim().replace(',', '.').let { s -> s.toLongOrNull()?.let(::JsonPrimitive) ?: s.toDoubleOrNull()?.takeIf { it.isFinite() }?.let(::JsonPrimitive) }
            TypeReglage.INTERRUPTEUR -> when (t.trim().lowercase()) { "true", "oui" -> JsonPrimitive(true); "false", "non" -> JsonPrimitive(false); else -> null }
            TypeReglage.LISTE -> {
                val lignes = t.lines().map { it.trim() }.filter { it.isNotEmpty() }
                if (avant is JsonObject || (lignes.isNotEmpty() && lignes.all { it.contains('=') } && avant !is JsonArray)) {
                    JsonObject(lignes.mapNotNull { l -> l.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].trim() to JsonPrimitive(it[1].trim()) } }.toMap())
                } else JsonArray(lignes.map(::JsonPrimitive))
            }
            TypeReglage.HEURE -> JsonPrimitive(t.trim())
            TypeReglage.TEXTE -> JsonPrimitive(t.trim())
            TypeReglage.LONG, TypeReglage.CHOIX -> JsonPrimitive(t)
        }
    }
}
