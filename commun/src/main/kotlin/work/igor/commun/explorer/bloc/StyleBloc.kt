package work.igor.commun.explorer.bloc

import work.igor.commun.explorer.Epingles

/**
 * Le sol du bloc et de la ville (croquis 200) : les gris de la maquette, sur les données de Mapbox (mapbox-streets-v8), la
 * nuit seulement. Mapbox ne donne pas de polygone de terre : le fond est la terre, l'eau se pose dessus. Aucun nom écrit
 * par la carte : ce sont des pastilles. La source porte le nom de celle des épingles d'Igor (la même) : une seule fois chargée.
 */
object StyleBloc {
    /** Le fond de l'écran autour du bloc : le même partout, sous les barres aussi. */
    const val FOND = "#202020"
    private const val S = Epingles.SOURCE_MAPBOX
    private const val ROND = """"layout":{"line-cap":"round","line-join":"round"}"""
    private fun zi(vararg v: Number) = """["interpolate",["exponential",1.6],["zoom"],${v.joinToString(",")}]"""
    private fun li(vararg v: Any) = """["interpolate",["linear"],["zoom"],${v.joinToString(",") { if (it is String) "\"$it\"" else "$it" }}]"""
    private fun classe(vararg c: String) = """["match",["get","class"],[${c.joinToString(",") { "\"$it\"" }}],true,false]"""
    /** Les vraies lignes, hors des tunnels (« road » porte aussi des ronds-points en points et des places). */
    private fun route(vararg c: String) = """["all",${classe(*c)},["==",["geometry-type"],"LineString"],["!=",["get","structure"],"tunnel"]]"""
    private fun couche(id: String, sl: String, type: String, paint: String, plus: String = "") =
        """{"id":"bloc-$id","type":"$type","source":"$S","source-layer":"$sl","paint":{$paint}${if (plus.isEmpty()) "" else ",$plus"}}"""

    val JSON: String = """{"version":8,"name":"Igor, bloc de ville","projection":{"name":"globe"},"glyphs":"mapbox://fonts/mapbox/{fontstack}/{range}.pbf",
"fog":{"range":[18,20],"color":"$FOND","high-color":"$FOND","space-color":"$FOND","horizon-blend":0,"star-intensity":0},
"sources":{"$S":{"type":"vector","url":"${Epingles.TUILES_MAPBOX}"}},"layers":[
{"id":"bloc-terre","type":"background","paint":{"background-color":${li(3, "#4b4843", 8, "#34322f", 12.5, "#3a3835", 14.5, "#2c2b2a")}}},
""" + listOf(
        couche("parc", "landuse", "fill", """"fill-color":"#30362f","fill-opacity":${li(9, 0, 11, 1)}""", """"filter":${classe("park", "grass", "wood", "cemetery", "scrub", "pitch")}"""),
        couche("eau", "water", "fill", """"fill-color":${li(3, "#14181d", 11, "#151b21")}"""),
        couche("frontiere", "admin", "line", """"line-color":"#1f1e1c","line-width":1.2,"line-opacity":${li(1.6, 0.35, 3, 0.9)}""", """"maxzoom":8,"filter":["all",["==",["get","admin_level"],0],["==",["get","maritime"],"false"]]"""),
        couche("rue", "road", "line", """"line-color":"#474541","line-width":${zi(12, 0.3, 15, 3.4, 17, 15)}""", """"minzoom":12,$ROND,"filter":${route("street", "street_limited", "pedestrian")}"""),
        couche("avenue", "road", "line", """"line-color":${li(11, "#66625a", 14, "#6a655c", 15.5, "#4b483f")},"line-width":${zi(8, 0.4, 13, 1.8, 15, 6, 17, 24)}""", """$ROND,"filter":${route("primary", "secondary", "tertiary", "primary_link", "secondary_link", "tertiary_link")}"""),
        couche("autoroute", "road", "line", """"line-color":"#7a6f58","line-width":${zi(6, 0.5, 13, 2.4, 15, 6, 17, 22)}""", """$ROND,"filter":${route("motorway", "motorway_link", "trunk", "trunk_link")}"""),
        couche("rail", "road", "line", """"line-color":"#4c4c50","line-width":${zi(11, 0.4, 16, 2)},"line-dasharray":[3,2]""", """"minzoom":11,"filter":${route("major_rail", "minor_rail")}"""),
    ).joinToString(",\n") + "]}"
}
