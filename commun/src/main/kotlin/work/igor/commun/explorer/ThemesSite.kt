package work.igor.commun.explorer

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Les thèmes de carte de la personne (croquis 75), gardés par igor-geo et lus par le site d'Igor
 * (la porte signée des appareils, [Geo]) : `themes` (la liste), `themes/defauts` (ceux d'Igor, par usage d'abord),
 * `themes/{id}` (un thème), POST `themes` (une copie neuve sans id, une nouvelle version avec), DELETE `themes/{id}`.
 *
 * Tout ce qui revient du site repasse par [ThemeCartePerso.verifier] : un thème refusé est laissé de côté.
 * La lecture des réponses est pure (essayée sur la JVM) ; les appels sont de simples relais vers [Geo].
 */
object ThemesSite {
    private val ID = Regex("^[0-9a-f]{12}$")

    /** Un identifiant de thème gardé par igor-geo (12 chiffres hexadécimaux) ; un thème de départ (« depart:… ») n'en est pas un. */
    fun idValide(id: String?): Boolean = id != null && ID.matches(id)

    /** Un thème qui se supprime : seulement un des miens (identifiant d'igor-geo), jamais un thème d'Igor (« depart:… »). */
    fun supprimable(id: String?): Boolean = idValide(id)

    /** La réponse d'une suppression : vrai si le thème a bien été effacé. */
    fun lisSuppression(r: JsonElement): Boolean = ((r as? JsonObject)?.get("removed") as? JsonPrimitive)?.booleanOrNull == true

    /** Une ligne de la liste : le thème lui-même se lit à part ([lisUn]). */
    data class Resume(val id: String, val nom: String, val base: String, val versions: Int, val at: Long)

    private fun JsonElement?.texte(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    fun lisListe(r: JsonElement): List<Resume> {
        val l = ((r as? JsonObject)?.get("themes") as? JsonArray) ?: return emptyList()
        return l.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val id = o["id"].texte()?.takeIf(::idValide) ?: return@mapNotNull null
            val base = o["base"].texte()?.takeIf { it == "igor" || it == "standard" } ?: return@mapNotNull null
            Resume(id, o["nom"].texte() ?: "Thème", base, (o["versions"] as? JsonPrimitive)?.intOrNull ?: 1, (o["at"] as? JsonPrimitive)?.longOrNull ?: 0L)
        }
    }

    /** Les thèmes de départ : (id « depart:… », ligne, thème vérifié). */
    fun lisDefauts(r: JsonElement): List<Triple<String, String, ThemeCartePerso.Theme>> {
        val l = ((r as? JsonObject)?.get("defauts") as? JsonArray) ?: return emptyList()
        return l.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val id = o["id"].texte()?.takeIf { it.startsWith("depart:") && it.length <= 40 } ?: return@mapNotNull null
            val theme = runCatching { ThemeCartePerso.verifier(o["theme"] ?: return@mapNotNull null).first }.getOrNull() ?: return@mapNotNull null
            Triple(id, o["ligne"].texte().orEmpty().take(120), theme)
        }
    }

    /** Le thème d'une réponse `themes/{id}` ou d'un enregistrement ; [ThemeCartePerso.ThemeRefuse] s'il ne passe pas. */
    fun lisUn(r: JsonElement): ThemeCartePerso.Theme {
        val t = (r as? JsonObject)?.get("theme") ?: throw ThemeCartePerso.ThemeRefuse("thème absent de la réponse")
        return ThemeCartePerso.verifier(t).first
    }

    /** L'identifiant rendu par un enregistrement (null s'il n'est pas celui d'igor-geo). */
    fun lisId(r: JsonElement): String? = (r as? JsonObject)?.get("id").texte()?.takeIf(::idValide)

    /** Le corps d'un enregistrement : {theme} pour une copie neuve, {id, theme} pour une nouvelle version. */
    fun corps(id: String?, theme: ThemeCartePerso.Theme): JsonElement = buildJsonObject {
        if (id != null) put("id", id)
        put("theme", enJson(theme))
    }

    /** Le thème au format d'igor-geo (le même que celui qu'il vérifie). */
    fun enJson(theme: ThemeCartePerso.Theme): JsonObject = buildJsonObject {
        put("v", ThemeCartePerso.V)
        put("nom", theme.nom)
        put("base", theme.base)
        theme.usage?.let { put("usage", it) }
        put("variantes", buildJsonObject {
            for ((nom, v) in theme.variantes) put(nom, variante(v))
        })
    }

    private fun variante(v: ThemeCartePerso.Variante): JsonObject = when (v) {
        is ThemeCartePerso.VarianteIgor -> buildJsonObject {
            put("couleurs", couleurs(v.couleurs))
            put("tailles", tailles(v.tailles))
            put("polices", buildJsonObject {
                for ((k, p) in v.polices) put(k, buildJsonObject { put("famille", p.famille); put("graisse", p.graisse) })
            })
        }
        is ThemeCartePerso.VarianteStandard -> buildJsonObject {
            put("standard", buildJsonObject {
                for ((k, x) in v.standard) when (x) {
                    is Boolean -> put(k, x)
                    is Number -> put(k, x)
                    else -> put(k, x.toString())
                }
            })
            put("igor", buildJsonObject { put("couleurs", couleurs(v.overlayCouleurs)); put("tailles", tailles(v.overlayTailles)) })
        }
    }

    private fun couleurs(m: Map<String, String>) = buildJsonObject { for ((k, c) in m) put(k, c) }
    private fun tailles(m: Map<String, Double>) = buildJsonObject { for ((k, d) in m) put(k, d) }

    // --- les appels (par la porte signée du site) ---
    suspend fun liste(geo: Geo): List<Resume> = lisListe(geo.get("themes"))
    suspend fun defauts(geo: Geo): List<Triple<String, String, ThemeCartePerso.Theme>> = lisDefauts(geo.get("themes/defauts"))
    suspend fun charge(geo: Geo, id: String): ThemeCartePerso.Theme {
        require(idValide(id)) { "identifiant de thème refusé" }
        return lisUn(geo.get("themes/$id"))
    }
    /** Supprime un de mes thèmes (DELETE themes/{id}) ; vrai s'il a été effacé. Un thème d'Igor ne part jamais. */
    suspend fun supprime(geo: Geo, id: String): Boolean {
        require(supprimable(id)) { "un thème d'Igor ne se supprime pas" }
        return lisSuppression(geo.supprime("themes/$id"))
    }
    /** Enregistre (copie neuve sans [id], nouvelle version avec) ; l'identifiant gardé par igor-geo. */
    suspend fun enregistre(geo: Geo, id: String?, theme: ThemeCartePerso.Theme): String {
        require(id == null || idValide(id)) { "identifiant de thème refusé" }
        return lisId(geo.post("themes", corps(id, theme))) ?: throw GeoException(0, "Le site n'a pas rendu de thème.")
    }
}

/**
 * Ce que la carte doit faire du thème choisi (croquis 75, §5) : un thème d'Igor se montre par le style complet
 * qu'igor-geo en rend (`themes/{id}/style`, sur les tuiles de la carte d'Igor) ; un thème Standard par ses
 * propriétés posées sur Mapbox Standard. [overlay] : les couleurs et tailles des repères d'Igor (tracé, position…).
 * [cle] change dès que la carte doit recharger (autre thème, autre variante, autre version).
 */
sealed interface ThemeApplique {
    val cle: String
    val overlay: ThemeCartePerso.Overlay

    data class StyleSite(val chemin: String, val parametres: Map<String, String>, override val overlay: ThemeCartePerso.Overlay, override val cle: String) : ThemeApplique
    data class Standard(val config: List<Pair<String, Any>>, override val overlay: ThemeCartePerso.Overlay, override val cle: String) : ThemeApplique

    companion object {
        /** null : rien à appliquer (aucun thème à soi choisi, pas encore lu, ou identifiant refusé) ; la carte garde Igor / Mapbox. */
        fun de(id: String?, theme: ThemeCartePerso.Theme?, clair: Boolean): ThemeApplique? {
            if (theme == null || !ThemesSite.idValide(id)) return null
            val v = if (clair) "jour" else "nuit"
            val overlay = ThemeCartePerso.overlay(theme, v)
            val cle = "$id|$v|${theme.hashCode()}"
            return if (theme.base == "standard") Standard(ThemeCartePerso.configStandard(theme, v), overlay, cle)
            else StyleSite("themes/$id/style", mapOf("variante" to v, "b3" to "1"), overlay, cle)
        }
    }
}
