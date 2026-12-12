package work.igor.commun.explorer

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** Les styles des fonds autres que Mapbox, écrits ou corrigés ici (le moteur de carte les reçoit en texte). */
object StylesCarte {
    /** Un fond de tuiles images (TomTom, IGN, hors ligne) : un seul calque, sur un fond de la couleur du sol. */
    fun raster(tuiles: String, taille: Int = 256, zoomMax: Int = 19, sol: String = PaletteExplorer.NUIT.sol, attribution: String = ""): String = buildJsonObject {
        put("version", 8)
        put("sources", buildJsonObject {
            put("igor-fond", buildJsonObject {
                put("type", "raster"); put("tileSize", taille); put("maxzoom", zoomMax)
                put("tiles", buildJsonArray { add(JsonPrimitive(tuiles)) })
                if (attribution.isNotEmpty()) put("attribution", attribution)
            })
        })
        put("layers", buildJsonArray {
            add(buildJsonObject { put("id", "igor-sol"); put("type", "background"); put("paint", buildJsonObject { put("background-color", sol) }) })
            add(buildJsonObject { put("id", "igor-fond"); put("type", "raster"); put("source", "igor-fond") })
        })
    }.toString()

    /** Le plan de l'IGN (Géoplateforme, WMTS public, sans clé), comme le calque IGN du site. */
    const val IGN = "https://data.geopf.fr/wmts?SERVICE=WMTS&REQUEST=GetTile&VERSION=1.0.0&LAYER=GEOGRAPHICALGRIDSYSTEMS.PLANIGNV2&STYLE=normal&TILEMATRIXSET=PM&FORMAT=image/png&TILEMATRIX={z}&TILECOL={x}&TILEROW={y}"

    /**
     * Un style servi par igor-geo (carte de secours, hors ligne) : ses adresses relatives (« /site/app/geo/… » ou
     * « spare/… ») deviennent entières sous [base] (« https://<site>/site/app/geo/ »), pour que le moteur les demande au
     * site (où elles sont signées). Une source qui pointe ailleurs est retirée. Illisible : « {} ».
     *
     * [mapbox] (seulement pour les styles Lagune et Ardoise d'igor-geo, sur Mapbox Streets) : les adresses « mapbox://… »
     * sont aussi gardées telles quelles ; le moteur les résout lui-même chez Mapbox, sans signature du site (ce n'est pas
     * son hôte). Toute autre adresse d'ailleurs (« https://… ») reste retirée.
     */
    fun absolu(style: String, base: String, mapbox: Boolean = false): String {
        val o = runCatching { Json.parseToJsonElement(style) as? JsonObject }.getOrNull() ?: return "{}"
        val racine = base.substringBefore("/site/app/geo/") // « https://<site> »
        fun entiere(u: String): String? = when {
            u.startsWith(base) -> u
            mapbox && u.startsWith("mapbox://") -> u
            u.startsWith("/site/app/geo/") -> racine + u
            u.startsWith("/") || u.contains("://") -> null
            else -> base + u
        }
        val sources = (o["sources"] as? JsonObject).orEmpty().mapNotNull { (nom, s) ->
            val src = s as? JsonObject ?: return@mapNotNull null
            val tiles = (src["tiles"] as? JsonArray)?.map { (it as? JsonPrimitive)?.contentOrNull?.let(::entiere) }
            if (tiles != null && (tiles.isEmpty() || tiles.any { it == null })) return@mapNotNull null
            val url = (src["url"] as? JsonPrimitive)?.contentOrNull
            val urlEntiere = url?.let(::entiere)
            if (url != null && urlEntiere == null) return@mapNotNull null
            nom to JsonObject(src.toMutableMap<String, JsonElement>().apply {
                if (tiles != null) put("tiles", JsonArray(tiles.map { JsonPrimitive(it) }))
                if (urlEntiere != null) put("url", JsonPrimitive(urlEntiere))
            })
        }.toMap()
        val m = o.toMutableMap()
        m["sources"] = JsonObject(sources)
        for (k in listOf("glyphs", "sprite")) {
            val v = (o[k] as? JsonPrimitive)?.contentOrNull ?: continue
            val e = entiere(v)
            if (e != null) m[k] = JsonPrimitive(e) else m.remove(k)
        }
        return JsonObject(m).toString()
    }
}
