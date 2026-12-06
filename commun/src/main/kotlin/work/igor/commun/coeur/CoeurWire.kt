package work.igor.commun.coeur

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import work.igor.commun.Porte
import work.igor.commun.SiteException
import work.igor.commun.StreamAnswer
import java.net.URLEncoder

/*
 * Le cœur d'Igor dans l'application (plan du 6 décembre 2026, contrats K2 à K6) : ce qui est commun aux clients des
 * fils, de la mémoire, des rappels, des coûts et des réglages du cœur. Tout passe par la porte signée (`/site/app/…`,
 * Porte.kt) ; rien d'Android ici.
 *
 * Décodage tolérant : une ligne illisible est laissée de côté, un mot inconnu prend la valeur la plus prudente ;
 * seule une réponse qui n'a pas la forme attendue du tout est refusée entière (« Réponse du site illisible. »).
 * Un identifiant ne part dans une adresse que s'il a la forme permise ([ID]) : rien d'autre n'est envoyé.
 */

/** Le flux signé d'un envoi (POST) : les lignes de la réponse au fil de l'eau (`text/event-stream`). */
fun interface PorteFlux {
    suspend fun flux(method: String, path: String, body: ByteArray?): StreamAnswer
}

object CoeurWire {
    const val ILLISIBLE = "Réponse du site illisible."
    const val PROPRIETAIRE = "Réservé au propriétaire d'Igor."

    /** La forme d'un identifiant mis dans une adresse : lettres, chiffres, `_`, `-`, `.`, `:` ; ni `/`, ni `..`. */
    val ID = Regex("^[A-Za-z0-9_:-][A-Za-z0-9_.:-]{0,99}$")

    val json = Json { ignoreUnknownKeys = true }

    /** Un identifiant sûr pour l'adresse, ou une [SiteException] (statut 0 : rien n'est parti). */
    fun id(id: String): String {
        if (!ID.matches(id) || id.contains("..")) throw SiteException(0, "Identifiant illisible.")
        return id
    }

    /** Une valeur de requête (`?q=`), encodée : espaces en `%20`. */
    fun q(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    fun illisible(): Nothing = throw SiteException(200, ILLISIBLE)

    fun objet(body: String): JsonObject = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: illisible()

    /** Le mot d'erreur du site, s'il en a donné un (jamais montré tel quel : seulement comparé). */
    fun mot(body: String): String? = runCatching { (json.parseToJsonElement(body) as? JsonObject)?.texte("error") }.getOrNull()

    /** Ce que veut dire un refus, en mots pour la personne. [introuvable] : la phrase d'un 404 sur une chose précise. */
    fun refus(status: Int, introuvable: String? = null): String = when (status) {
        400 -> "Le site a refusé la demande."
        401 -> "Ce téléphone n'est pas (ou plus) reconnu par le site."
        403 -> PROPRIETAIRE
        404 -> introuvable ?: "Le site n'a pas encore cette page : mettez Igor à jour."
        413 -> "Les images sont trop lourdes (8 Mo en tout au plus)."
        415 -> "Seules les photos JPEG, PNG ou WebP passent."
        429 -> "Trop de demandes : réessayez dans une minute."
        502 -> "Igor ne répond pas."
        503 -> "Igor n'est pas prêt : réessayez dans un instant."
        else -> "Le site a répondu $status."
    }

    /**
     * Un texte du site, nettoyé (sans caractère de contrôle hors retour à la ligne, ni invisible, ni marque qui
     * retourne le texte : la classe de [work.igor.commun.MessagesWire.CACHES]) et borné.
     */
    fun propre(s: String, max: Int): String =
        s.filter { it == '\n' || !it.isISOControl() }.replace(work.igor.commun.MessagesWire.CACHES, "").take(max)

    fun corps(vararg paires: Pair<String, JsonElement?>): ByteArray =
        JsonObject(paires.filter { it.second != null }.associate { it.first to it.second!! }).toString().toByteArray()

    fun s(v: String?): JsonElement? = v?.let(::JsonPrimitive)
    fun n(v: Number?): JsonElement = v?.let(::JsonPrimitive) ?: JsonNull
}

/** Un appel par la porte : un statut 2xx rend le corps ; tout autre devient une [SiteException] en mots. */
internal suspend fun Porte.demande(methode: String, chemin: String, corps: ByteArray? = null, introuvable: String? = null): String {
    val a = appel(methode, chemin, corps)
    if (a.status in 200..299) return a.body
    throw SiteException(a.status, CoeurWire.refus(a.status, introuvable), CoeurWire.mot(a.body))
}

// ----- Petits lecteurs tolérants. -----

internal fun JsonObject.texte(k: String, max: Int = 10_000): String? =
    (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { CoeurWire.propre(it, max) }

internal fun JsonObject.long(k: String): Long? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull
    ?: (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }?.toLong()

internal fun JsonObject.nombre(k: String): Double? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }

/** Un vrai booléen JSON, sinon faux. */
internal fun JsonObject.oui(k: String): Boolean = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: false

internal fun JsonObject.objets(k: String): List<JsonObject> = (this[k] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()

internal fun JsonObject.textes(k: String, max: Int = 200): List<String> =
    (this[k] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.let { s -> CoeurWire.propre(s, max) } } ?: emptyList()
