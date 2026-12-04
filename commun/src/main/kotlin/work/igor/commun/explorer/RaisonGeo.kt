package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import work.igor.commun.SiteException

/**
 * Pourquoi igor-geo n'a pas répondu, dit en français : le seul endroit qui traduit un échec de la carte (stations,
 * itinéraires, lieux, trajets, diagnostic). Trois sortes d'échec :
 *  - la porte a répondu autre chose que 200 ([refus]) : le proxy (404 sans mot du site), l'appairage (401), le rôle (403),
 *    igor-geo absent (502, 503, 504) ;
 *  - la requête n'est pas arrivée ([de], [echec]) : « pas de connexion » seulement pour une vraie erreur de connexion ;
 *  - igor-geo a répondu 200 mais ne sait pas faire ([reponse]) : son mot (`error`), ou une clé absente (`enabled:false`).
 * Jamais une adresse, jamais une clé : seulement des phrases.
 */
object RaisonGeo {
    /** L'état d'un [GeoException] quand la requête n'a pas atteint le site (ni refus avant de partir, ni réponse). */
    const val CONNEXION = -1

    const val PROXY = "Le proxy refuse cette adresse : lancez l'étape 3 de maj-tout.sh (maj-nginx-geo.sh sur le proxy)."
    const val SITE_ANCIEN = "Le site d'Igor n'a pas encore la porte de la carte : mettez Igor à jour."
    const val ADRESSE_INCONNUE = "igor-geo ne connaît pas cette adresse : mettez igor-geo à jour."
    const val APPAIRAGE = "Ce téléphone n'est pas (ou plus) reconnu par le site : refaites l'appairage dans Igor."
    const val ROLE = "Le rôle de ce téléphone n'a pas droit à cette partie de la carte (rôle à changer dans Appareils)."
    const val TROP = "Trop de demandes pour la carte : réessayez plus tard."
    const val GEO_MUET = "igor-geo ne répond pas au site (service arrêté ou injoignable)."
    const val GEO_ABSENT = "igor-geo ne répond pas : il n'est pas réglé sur le site d'Igor."
    const val SITE_MUET = "Le site d'Igor ne répond pas derrière le proxy."
    const val SANS_RESEAU = "Pas de connexion au site d'Igor : vérifiez le réseau de ce téléphone."
    const val HORS_DELAI = "Le site d'Igor met trop de temps à répondre."
    const val CERTIFICAT = "La connexion sécurisée au site d'Igor a échoué (certificat ou heure du téléphone)."
    const val SANS_REPONSE = "La carte n'a pas répondu."
    const val REGLAGES = "à saisir dans Réglages d'Igor"

    private val json = Json { ignoreUnknownKeys = true }

    /** Ce que la porte a répondu (autre que 200) : [corps] sert à savoir qui parle (le site et igor-geo répondent en JSON). */
    fun refus(status: Int, corps: String): String {
        val mot = motDe(corps)
        return when (status) {
            401 -> APPAIRAGE
            403 -> ROLE
            // Le site dit {"error": …} et igor-geo « 404: Not Found » ; une page (celle du proxy) ou rien : l'adresse
            // n'est pas passée le proxy.
            404 -> when {
                mot != null || corps.trimStart().startsWith("404") -> ADRESSE_INCONNUE
                corps.contains("Cannot GET") || corps.contains("Cannot POST") || corps.contains("Cannot DELETE") -> SITE_ANCIEN
                else -> PROXY
            }
            429 -> TROP
            502, 504 -> if (mot != null || !pageWeb(corps)) GEO_MUET else SITE_MUET
            503 -> if (pageWeb(corps)) SITE_MUET else GEO_ABSENT
            else -> if (mot != null) "La carte a refusé : ${mot.take(200)}" else "La carte a répondu $status."
        }
    }

    /** Un échec, quel qu'il soit, en une phrase. */
    fun de(x: Throwable): String = when (x) {
        is GeoException -> x.message?.takeIf { it.isNotBlank() } ?: SANS_REPONSE
        is SiteException -> x.message?.takeIf { it.isNotBlank() } ?: SANS_REPONSE
        is java.net.SocketTimeoutException -> HORS_DELAI
        is java.net.UnknownHostException, is java.net.ConnectException, is java.net.NoRouteToHostException,
        is java.net.PortUnreachableException -> SANS_RESEAU
        is javax.net.ssl.SSLException -> CERTIFICAT
        // Une réponse coupée, trop grosse… : le réseau marche, on ne dit pas « pas d'internet ».
        is java.io.IOException -> "La réponse de la carte a été coupée (${x.javaClass.simpleName})."
        else -> "$SANS_REPONSE (${x.javaClass.simpleName})"
    }

    /** Le même échec, rangé en [GeoException] pour que chaque écran le montre tel quel. */
    fun echec(x: Throwable): GeoException = when (x) {
        is GeoException -> x
        is SiteException -> GeoException(x.status, de(x))
        else -> GeoException(CONNEXION, de(x))
    }

    /** Est-ce une vraie erreur de connexion (et pas un refus) ? */
    fun connexion(x: Throwable): Boolean = x is GeoException && x.status == CONNEXION

    /**
     * Ce qu'un service d'igor-geo a répondu en 200 sans rien donner : son mot (`error`), sinon, s'il se dit éteint
     * (`enabled:false`), la clé qui manque ; null si la réponse n'a rien à reprocher.
     */
    fun reponse(service: String, r: JsonObject): String? {
        texte(r, "error")?.let { mot ->
            // « pas de clé TomTom » : le mot d'igor-geo, avec où la saisir.
            return Regex("^pas de clé (\\S+)$").find(mot.trim())?.let { "Clé ${it.groupValues[1]} absente dans igor-geo : $REGLAGES." } ?: mot
        }
        if ((r["enabled"] as? JsonPrimitive)?.booleanOrNull != false) return null
        return sansCle(service, texte(r, "note"))
    }

    /** « Clé TomTom absente dans igor-geo : à saisir dans Réglages d'Igor. » ; la clé est nommée quand on la connaît. */
    fun sansCle(service: String, note: String? = null): String {
        val cle = CLES[service] ?: Regex("(TomTom|HERE|Mapbox|Foursquare|PRIM|SNCF|Nextcloud)").find(note.orEmpty())?.value
        return if (cle == null) "Une clé manque dans igor-geo pour ce service : $REGLAGES." else "Clé $cle absente dans igor-geo : $REGLAGES."
    }

    /** La clé que chaque service demande (geo/igor_geo/areas : routes.py, voiture.py). */
    private val CLES = mapOf(
        "route" to "TomTom, HERE ou Mapbox", "traffic" to "TomTom ou HERE",
        "car_limit" to "TomTom", "car_pois" to "TomTom",
        "here_parking" to "HERE", "here_weather" to "HERE", "here_check" to "HERE", "route_weather" to "HERE",
    )

    private fun pageWeb(corps: String) = corps.contains("<html", ignoreCase = true) || corps.contains("<!doctype", ignoreCase = true)

    private fun motDe(corps: String): String? =
        runCatching { (json.parseToJsonElement(corps) as? JsonObject)?.let { texte(it, "error") } }.getOrNull()

    private fun texte(o: JsonObject, k: String): String? =
        (o[k] as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
}
