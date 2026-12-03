package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/**
 * Explorer, la carte d'Igor dans l'application : le moteur de Mapbox, en ligne seulement (décision du 3 décembre).
 * Le jeton est le jeton PUBLIC restreint (« pk. »), donné par igor-geo derrière la porte des appareils signés
 * (/site/app/geo/mapbox). Il reste en mémoire, jamais enregistré ; un jeton secret n'est jamais accepté.
 */
data class CarteMapbox(val jeton: String, val style: String?) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun lis(corps: String): CarteMapbox {
            val o = runCatching { json.parseToJsonElement(corps).jsonObject }.getOrElse { JsonObject(emptyMap()) }
            val jeton = (o["token"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            if (!jeton.startsWith("pk.")) throw SiteException(200, "Le jeton public de Mapbox (pk.) n'est pas réglé dans igor-geo.")
            // Seuls les styles de Mapbox : le moteur n'en charge pas d'autre adresse ici.
            val style = (o["style"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.startsWith("mapbox://styles/") }
            return CarteMapbox(jeton, style)
        }
    }
}

/** L'éclairage de la carte selon l'heure : la nuit par défaut, comme le reste d'Igor. */
object Lumiere {
    fun preset(heure: Int): String = when (heure) {
        in 6..7 -> "dawn"
        in 8..17 -> "day"
        in 18..19 -> "dusk"
        else -> "night"
    }

    /** Avec le soleil : l'éclairage d'Explorer (explorer/Soleil.kt), ou l'heure seule sans position. */
    fun preset(instantMs: Long, ou: work.igor.commun.explorer.PointGeo?, heureLocale: Int): String =
        work.igor.commun.explorer.Eclairage.AUTO.resolu(instantMs, ou, heureLocale).preset!!
}

/**
 * Comment Explorer obtient la carte : l'application (le module téléphone) branche ici son client du site au démarrage,
 * pour qu'Explorer, ouvert par sa propre icône, n'ait pas à connaître l'appairage.
 */
object SourceCarte {
    @Volatile var demande: (suspend () -> CarteMapbox)? = null
}
