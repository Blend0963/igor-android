package work.igor.commun.actualites

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.Porte
import work.igor.commun.SiteException

/*
 * L'onglet « Actualités » de l'application (16 décembre 2026) : `GET /site/app/actualites`, les flux réglés dans
 * Igor (par défaut l'AFP, France Info, L'Équipe), un thème par onglet. Les liens https seulement ; ce qui est illisible
 * est oublié élément par élément.
 */

data class TitreActualite(val titre: String, val quand: String?, val source: String, val lien: String?)
data class ThemeActualites(val id: String, val nom: String, val titres: List<TitreActualite>)

object LectureActualites {
    private const val THEMES_MAX = 10
    private const val TITRES_MAX = 20

    private fun texte(e: JsonElement?, max: Int): String? = (e as? JsonPrimitive)?.takeIf { it.isString }?.content
        ?.replace(Regex("[\\u0000-\\u001f\\u007f]"), "")?.trim()?.take(max)
    private fun liste(e: JsonElement?): List<JsonElement> = (e as? JsonArray)?.toList() ?: emptyList()

    fun themes(corps: String): List<ThemeActualites>? {
        val o = try { Json.parseToJsonElement(corps) as? JsonObject } catch (_: Exception) { null } ?: return null
        return liste(o["themes"]).mapNotNull { e ->
            val t = e as? JsonObject ?: return@mapNotNull null
            val id = texte(t["id"], 20)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val titres = liste(t["titres"]).mapNotNull { x ->
                val a = x as? JsonObject ?: return@mapNotNull null
                TitreActualite(texte(a["titre"], 300)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null, texte(a["quand"], 40),
                    texte(a["source"], 40) ?: "", texte(a["lien"], 600)?.takeIf { it.startsWith("https://") })
            }.take(TITRES_MAX)
            if (titres.isEmpty()) null else ThemeActualites(id, texte(t["nom"], 30)?.takeIf { it.isNotEmpty() } ?: id, titres)
        }.take(THEMES_MAX)
    }
}

class ClientActualites(private val porte: Porte) {
    suspend fun themes(): List<ThemeActualites> {
        val a = porte.appel("GET", CHEMIN, null)
        if (a.status != 200) throw SiteException(a.status, when (a.status) {
            401, 403 -> "Ce téléphone n'a pas le droit de lire les actualités."
            404 -> "Le site d'Igor est trop ancien pour les actualités."
            429 -> "Trop de demandes, réessayez dans un instant."
            else -> "Les actualités ne répondent pas pour l'instant."
        })
        return LectureActualites.themes(a.body) ?: throw SiteException(200, "La réponse du site est illisible.")
    }

    companion object { const val CHEMIN = "/site/app/actualites" }
}
