package work.igor.commun.coeur

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.SiteException

/*
 * « Les API d'Igor » (croquis 146, cœur 0.98.2, `site/api-catalogue.ts`) :
 *   GET  /site/app/api        → {v: 1, apis: [{id, nom, ou, present, fonctions: [{nom, active}], essai: {ok, ms, detail, a} | null}]}
 *   POST /site/app/api/essai  → la même forme, après un essai (6 par heure)
 * Réservé au téléphone administrateur du propriétaire. Jamais une clé ni une adresse : `detail` est une phrase fermée.
 */

/** Où l'utilisateur règle cette API : la page « Réglages d'Igor », les réglages de la carte, ou la maison. */
enum class OuApi(val cle: String, val titre: String) {
    Reglages("reglages", "Dans les Réglages d'Igor"), Carte("carte", "Dans les réglages de la carte"), Maison("maison", "Dans la maison");
    companion object { fun de(c: String?) = entries.firstOrNull { it.cle == c } }
}

data class FonctionApi(val nom: String, val active: Boolean)
/** [ok] null : non essayé. [a] : l'heure de l'essai (ms). */
data class EssaiApi(val ok: Boolean?, val ms: Int?, val detail: String, val a: Long?)
data class ApiIgor(val id: String, val nom: String, val ou: OuApi, val present: Boolean, val fonctions: List<FonctionApi>, val essai: EssaiApi?)

object LecturesApis {
    private val ID = Regex("^[a-z0-9-]{1,30}$")

    fun apis(s: String): List<ApiIgor>? {
        val o = runCatching { Json.parseToJsonElement(s) as? JsonObject }.getOrNull() ?: return null
        val l = o["apis"] as? JsonArray ?: return null
        return l.take(40).mapNotNull { e ->
            val x = e as? JsonObject ?: return@mapNotNull null
            val id = x.texte("id")?.takeIf(ID::matches) ?: return@mapNotNull null
            val ou = OuApi.de(x.texte("ou")) ?: return@mapNotNull null
            val fonctions = (x["fonctions"] as? JsonArray).orEmpty().take(12).mapNotNull { f ->
                val y = f as? JsonObject ?: return@mapNotNull null
                FonctionApi(y.texte("nom")?.take(60) ?: return@mapNotNull null, y.bool("active") ?: false)
            }
            val essai = (x["essai"] as? JsonObject)?.let { y ->
                EssaiApi(y.bool("ok"), y.nombre("ms")?.toInt()?.takeIf { it >= 0 }, y.texte("detail")?.take(80) ?: "", y.nombre("a")?.toLong())
            }
            ApiIgor(id, x.texte("nom")?.take(40) ?: id, ou, x.bool("present") ?: false, fonctions, essai)
        }
    }

    private fun JsonObject.texte(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.bool(k: String) = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
    private fun JsonObject.nombre(k: String) = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
}

class ClientApisIgor(private val porte: Porte) {
    /** L'état, sans appel extérieur. */
    suspend fun etat(): List<ApiIgor> = lis(porte.appel("GET", CHEMIN, null))

    /** Essaie les API (Mistral, la maison, les clés de la carte) ; 6 par heure. */
    suspend fun essayer(): List<ApiIgor> = lis(porte.appel("POST", "$CHEMIN/essai", "{}".encodeToByteArray()))

    private fun lis(r: Answer): List<ApiIgor> {
        if (r.status != 200) throw refus(r)
        return LecturesApis.apis(r.body) ?: throw SiteException(200, "La réponse du site est illisible.")
    }

    companion object {
        const val CHEMIN = "/site/app/api"

        fun refus(a: Answer): SiteException = SiteException(a.status, when (a.status) {
            401, 403 -> "Réservé au téléphone administrateur du propriétaire d'Igor."
            404 -> "Le site d'Igor est trop ancien (il faut la 0.98.2)."
            429 -> "Six essais par heure au plus : réessayez plus tard."
            else -> "Le site ne répond pas."
        })
    }
}
