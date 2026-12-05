package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import work.igor.commun.Porte
import work.igor.commun.SiteException
import java.util.Locale

/*
 * Le lieu touché et Wikipédia en français (plan 7, § 7, lot A7) : le client, construit sur la porte signée (Porte.kt)
 * et sur igor-geo (Geo.kt), hors de SiteClient. Il se fabrique là où Explorer a déjà le client du site (IgorDuSite) :
 * `ClientLieu(site.porte(), site.geo())`.
 */

/**
 * Les faits structurés d'un lieu touché, tels que le site les attend (`POST /site/app/igor/lieu`) : aucune consigne
 * écrite ici, le site calcule lui-même ce qui est notable. [mode] : la clé du mode de déplacement
 * ([ModeDeplacement.cle]) ; [tags] : les étiquettes d'OpenStreetMap gardées ; [web] : ce qu'on en dit sur le web, des
 * données pour le site, jamais des consignes.
 */
data class FaitsLieu(
    val id: String, val nom: String, val sousClasse: String, val lat: Double, val lon: Double, val distanceM: Int?,
    val mode: String, val tags: Map<String, String> = emptyMap(), val fsq: FaitsFsq? = null, val web: String? = null,
) {
    /**
     * Les mêmes faits, ramenés à ce que le site accepte (`parseLieu`, llm/phrase-lieu.ts) : ce qui ne tient pas dans le
     * contrat est coupé ou laissé de côté, jamais envoyé (une seule chose hors contrat et le site répond 400).
     */
    fun nets(): FaitsLieu {
        val la = if (lat.isFinite()) lat.coerceIn(-90.0, 90.0) else 0.0
        val lo = if (lon.isFinite()) lon.coerceIn(-180.0, 180.0) else 0.0
        val f = fsq?.let { q ->
            FaitsFsq(q.note?.takeIf { it.isFinite() && it in 0.0..10.0 }, q.prix?.takeIf { it in 1..4 }, q.ouvert)
        }?.takeIf { it.note != null || it.prix != null || it.ouvert != null }
        return FaitsLieu(
            id = id.takeIf { ID.matches(it) } ?: "%.5f,%.5f".format(Locale.ROOT, la, lo),
            nom = nom.trim().take(NOM_MAX).ifBlank { "Lieu" },
            sousClasse = sousClasse.takeIf { SOUS_CLASSE.matches(it) }.orEmpty(),
            lat = la, lon = lo,
            distanceM = distanceM?.takeIf { it in 0..DISTANCE_MAX },
            mode = mode.takeIf { it in MODES }.orEmpty(),
            tags = tags.entries.asSequence().filter { TAG.matches(it.key) && it.value.isNotBlank() }.take(TAGS_MAX)
                .associate { it.key to it.value.take(TAG_VALEUR_MAX) },
            fsq = f,
            web = web?.trim()?.take(WEB_MAX)?.takeIf { it.isNotEmpty() },
        )
    }

    companion object {
        /** Les bornes du site (llm/phrase-lieu.ts). */
        const val NOM_MAX = 120
        const val WEB_MAX = 1500
        const val TAGS_MAX = 40
        const val TAG_VALEUR_MAX = 300
        const val DISTANCE_MAX = 25_000_000
        val MODES = setOf("car", "pedestrian", "bicycle", "transit")
        val ID = Regex("^[A-Za-z0-9:_.,-]{1,80}$")
        val SOUS_CLASSE = Regex("^[a-z0-9_]{1,40}$")
        val TAG = Regex("^[a-z0-9_:-]{1,40}$")
    }
}

/** Ce que Foursquare dit du lieu (la fiche) : sa note sur 10, son niveau de prix de 1 à 4, s'il est ouvert. */
data class FaitsFsq(val note: Double?, val prix: Int?, val ouvert: Boolean?)

/**
 * La page de Wikipédia d'un lieu (`GET /geo/place/wiki`) : en français quand elle existe ; [repli] : seule une autre
 * langue a été trouvée ([lang]), et le libellé le dit (« Wikipédia (en anglais) »). [url] : https seulement.
 */
data class PageWiki(val lang: String, val titre: String, val url: String, val extrait: String, val repli: Boolean)

class ClientLieu(private val porte: Porte, private val geo: Geo?) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * La phrase d'Igor sur le lieu touché. Texte vide : rien de notable, la bulle n'apparaît pas. null : le site ne
     * connaît pas encore la route (404) : l'ancien chemin (`/igor/phrase`) est pris. Même droit et même quota que
     * `/igor/phrase` ; les autres refus sont des SiteException.
     */
    suspend fun lieu(faits: FaitsLieu): String? {
        val a = porte.appel("POST", LIEU, corps(faits).toString().toByteArray())
        when (a.status) {
            200 -> {}
            404 -> return null
            429 -> throw SiteException(429, "Trop de questions : attendez une minute.")
            403 -> throw SiteException(403, "Ce téléphone n'a pas le droit de demander son avis à Igor.")
            400, 413 -> throw SiteException(a.status, "Igor n'a pas pu lire ce lieu.")
            else -> throw SiteException(a.status, "Igor ne répond pas.")
        }
        val o = runCatching { json.parseToJsonElement(a.body) as? JsonObject }.getOrNull()
        val texte = (o?.get("text") as? JsonPrimitive)?.takeIf { it.isString }?.content
        if ((o?.get("ok") as? JsonPrimitive)?.booleanOrNull != true || texte == null) throw SiteException(200, "Igor n'a pas répondu.")
        return texte.trim().take(TEXTE_MAX)
    }

    /**
     * La page de Wikipédia du lieu, d'après son étiquette `wikipedia` (« fr:Titre »), son identifiant `wikidata`, ou
     * son nom et sa ville. null : rien trouvé, igor-geo plus ancien que la route, ou pas de carte : l'ancien lien est gardé.
     */
    suspend fun wiki(wikipedia: String?, wikidata: String?, nom: String?, ville: String?): PageWiki? {
        val g = geo ?: return null
        val p = buildMap {
            wikipedia?.trim()?.takeIf { it.isNotEmpty() && it.length <= WIKIPEDIA_MAX }?.let { put("wikipedia", it) }
            wikidata?.trim()?.takeIf { WIKIDATA.matches(it) }?.let { put("wikidata", it) }
            nom?.trim()?.take(NOM_MAX)?.takeIf { it.isNotEmpty() }?.let { put("name", it) }
        }
        if (p.isEmpty()) return null
        val ville1 = ville?.trim()?.take(VILLE_MAX)?.takeIf { it.isNotEmpty() }
        val o = try {
            g.get(WIKI, if (ville1 != null) p + ("city" to ville1) else p) as? JsonObject
        } catch (x: kotlinx.coroutines.CancellationException) { throw x } catch (_: Exception) { null } ?: return null
        fun mot(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull.orEmpty()
        if ((o["ok"] as? JsonPrimitive)?.booleanOrNull != true) return null
        val url = mot("url")
        if (!ARTICLE.containsMatchIn(url) || url.any { it.isWhitespace() }) return null
        return PageWiki(mot("lang").ifBlank { "fr" }, mot("title"), url, mot("extract"), (o["repli"] as? JsonPrimitive)?.booleanOrNull == true)
    }

    companion object {
        const val LIEU = "/site/app/igor/lieu"
        /** Sous la porte d'igor-geo (`/site/app/geo/…`) ; paramètres : `wikipedia`, `wikidata`, `name`, `city`. */
        const val WIKI = "place/wiki"
        /** La version du contrat de `/igor/lieu`. */
        const val VERSION = 1
        /** Ce que la bulle garde au plus (le site coupe déjà là). */
        const val TEXTE_MAX = 280
        const val WIKIPEDIA_MAX = 240
        const val NOM_MAX = 120
        const val VILLE_MAX = 80
        val WIKIDATA = Regex("^Q[1-9][0-9]{0,11}$")
        /** Un article de Wikipédia, en https : rien d'autre n'est ouvert (comme la carte du site, gpsWiki). */
        private val ARTICLE = Regex("^https://[a-z-]+\\.wikipedia\\.org/wiki/")

        /** Le corps de `/igor/lieu` : les clés du contrat, et aucune autre ; ce qu'on ne sait pas n'y est pas. */
        fun corps(faits: FaitsLieu): JsonObject {
            val f = faits.nets()
            return JsonObject(buildMap {
                put("v", JsonPrimitive(VERSION))
                put("id", JsonPrimitive(f.id))
                put("nom", JsonPrimitive(f.nom))
                put("lat", JsonPrimitive(f.lat))
                put("lon", JsonPrimitive(f.lon))
                if (f.sousClasse.isNotEmpty()) put("sous_classe", JsonPrimitive(f.sousClasse))
                f.distanceM?.let { put("distance_m", JsonPrimitive(it)) }
                if (f.mode.isNotEmpty()) put("mode", JsonPrimitive(f.mode))
                if (f.tags.isNotEmpty()) put("tags", JsonObject(f.tags.mapValues { JsonPrimitive(it.value) }))
                f.fsq?.let { q ->
                    put("fsq", JsonObject(buildMap {
                        q.note?.let { put("note", JsonPrimitive(it)) }
                        q.prix?.let { put("prix", JsonPrimitive(it)) }
                        q.ouvert?.let { put("ouvert", JsonPrimitive(it)) }
                    }))
                }
                f.web?.let { put("web", JsonPrimitive(it)) }
            })
        }
    }
}
