package work.igor.commun

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/*
 * Les deux cartes du réseau que l'application montrait « à venir » : le schéma du
 * réseau complet (custom:igor-netmap-card, nives.net_map) et la carte du monde
 * des connexions (custom:igor-map-card, nives.dns_map). Leur logique est dans
 * work.igor.commun.reseau ; ici, seulement leurs réglages, bornés comme le mur.
 */

/** custom:igor-netmap-card : relue toutes les [interval] secondes (5 à 300, 10 par défaut). */
data class NetMapCard(val title: String?, val interval: Int, val names: Map<String, String>, val animate: Boolean) : SiteCard { override val weight get() = 4.0 }

/** custom:igor-map-card : les [minutes] passées (1 à 120, 15 par défaut), relue toutes les [interval] secondes (10 à 600, 30 par défaut). */
data class WorldMapCard(val title: String?, val minutes: Int, val interval: Int, val names: Map<String, String>, val animate: Boolean) : SiteCard { override val weight get() = 3.2 }

/** Le nombre du mur : `Number(x) || défaut` (0, absent ou illisible : le défaut), borné. */
private fun JsonObject.reglage(k: String, defaut: Int, de: Int, a: Int): Int {
    val v = number(k)?.takeIf { it != 0.0 } ?: return defaut
    return v.toInt().coerceIn(de, a)
}

/** Un dictionnaire de noms (MAC ou adresse → nom), 100 au plus, les MAC en capitales comme les services les écrivent. */
private fun JsonObject.noms(k: String): Map<String, String> = (this[k] as? JsonObject)?.entries?.take(100)?.mapNotNull { (key, v) ->
    val name = (v as? JsonPrimitive)?.content?.take(60) ?: return@mapNotNull null
    (if (Regex("^[0-9a-fA-F:]{17}$").matches(key)) key.uppercase() else key.take(60)) to name
}?.toMap() ?: emptyMap()

private fun JsonObject.anime(): Boolean = (this["animate"] as? JsonPrimitive)?.content != "false"

/** Null : pas une de ces deux cartes. */
internal fun readNetworkMaps(type: String, o: JsonObject): Card? = when (type) {
    "custom:igor-netmap-card" -> NetMapCard(o.text("title", 200), o.reglage("interval", 10, 5, 300), o.noms("names"), o.anime())
    "custom:igor-map-card" -> WorldMapCard(o.text("title", 200), o.reglage("minutes", 15, 1, 120), o.reglage("interval", 30, 10, 600), o.noms("names"), o.anime())
    else -> null
}
