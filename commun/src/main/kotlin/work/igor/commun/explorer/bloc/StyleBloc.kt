package work.igor.commun.explorer.bloc

import kotlin.math.roundToInt
import work.igor.commun.explorer.Epingles
import work.igor.commun.explorer.StylesCarte

/**
 * La ville du bloc (croquis 200) : **Mapbox Standard en entier** (monuments, bâtiments, façades, arbres), dans les gris de
 * la maquette, la nuit seulement. Rien n'est redessiné par nous : le style de Mapbox est importé, et on lui impose
 *
 * - ses couleurs (sol, eau, rues, bâtiments), une à une ;
 * - une table de teintes ([TEINTES]) pour ce qui n'a pas de couleur réglable : les pierres d'un monument, les arbres ;
 * - une lumière blanche qui rend au sol exactement la couleur demandée ([LUMIERES]) et ombre un peu les murs ;
 * - un ciel de la couleur du fond, et un sol plat : le carré du bloc est posé à zéro.
 *
 * Aucun nom écrit par la carte : ce sont des pastilles. Seule exception, les noms des rues, en plein écran ([NOMS_RUES]).
 */
object StyleBloc {
    /** Le fond de l'écran autour du bloc : le même partout, sous les barres aussi. */
    const val FOND = "#202020"
    const val EAU = "#151b21"
    const val PARC = "#30362f"
    const val RUE = "#474541"
    const val AUTOROUTE = "#7a6f58"
    const val BATIMENT = "#726f69"
    const val FRONTIERE = "#1f1e1c"
    /** Le nom de l'import dans ce style : celui que Mapbox donne lui-même à son style Standard. */
    const val IMPORT = "basemap"

    /** La terre s'éclaircit en reculant, par paliers d'un niveau de zoom : assez fins pour ne pas se voir. */
    fun sol(zoom: Double): String {
        val z = (zoom.coerceIn(0.0, 22.0) * 2).roundToInt() / 2.0
        val i = PALIERS.indexOfLast { it.first <= z }
        val (a, b) = when { i < 0 -> PALIERS.first() to PALIERS.first(); i == PALIERS.lastIndex -> PALIERS.last() to PALIERS.last(); else -> PALIERS[i] to PALIERS[i + 1] }
        val t = if (a.first == b.first) 0.0 else (z - a.first) / (b.first - a.first)
        fun k(d: Int) = ((a.second shr d and 255) + ((b.second shr d and 255) - (a.second shr d and 255)) * t).roundToInt()
        return "#%02x%02x%02x".format(k(16), k(8), k(0))
    }
    private val PALIERS = listOf(3.0 to 0x4b4843, 8.0 to 0x34322f, 12.5 to 0x3a3835, 14.5 to 0x2c2b2a)

    /**
     * Les réglages de Mapbox Standard. Toute la 3D est demandée, une option à la fois. L'heure est « day » : la nuit de
     * Mapbox bleuit tout et pose des lueurs jaunes au pied des murs ; ici la nuit vient des couleurs et de la lumière.
     */
    val REGLAGES: List<Pair<String, Any>> = listOf(
        "lightPreset" to "day", "theme" to "custom", "theme-data" to TEINTES,
        "show3dObjects" to true, "show3dBuildings" to true, "show3dLandmarks" to true, "show3dFacades" to true, "show3dTrees" to true,
        "showPlaceLabels" to false, "showRoadLabels" to false, "showPointOfInterestLabels" to false, "showTransitLabels" to false,
        "showLandmarkIcons" to false, "showLandmarkIconLabels" to false, "showIndoorLabels" to false,
        "colorLand" to sol(14.85), "colorCommercial" to "#2f2d2b", "colorEducation" to "#2f2d2b", "colorMedical" to "#2f2d2b", "colorIndustrial" to "#2f2d2b",
        "colorWater" to EAU, "colorGreenspace" to PARC, "colorRoads" to RUE, "colorTrunks" to AUTOROUTE, "colorMotorways" to AUTOROUTE,
        "colorBuildings" to BATIMENT, "colorAdminBoundaries" to FRONTIERE,
    )

    /** Le sol en reçoit exactement 1 (0,25 + 0,9375 × cos 36,87°) : sa couleur à l'écran est celle qu'on a choisie. */
    private const val LUMIERES = """[{"id":"bloc-ambiance","type":"ambient","properties":{"color":"#ffffff","color-use-theme":"none","intensity":0.25}},
{"id":"bloc-soleil","type":"directional","properties":{"color":"#ffffff","color-use-theme":"none","intensity":0.9375,"direction":[232.6,36.87],"cast-shadows":true,"shadow-intensity":0.45}}]"""

    const val CALQUE_RUES = "bloc-rues"

    /** Les noms des rues : la ville plein écran ou le guidage, jamais le bloc ni la carte derrière un volet (24 décembre 2026). */
    fun nomsRues(forme: FormeBloc, guidage: Boolean): Boolean = guidage || forme.plein > 0.995

    /**
     * Le calque des noms de rues, éteint au départ. À nous plutôt qu'à Mapbox Standard : la table de teintes en ferait des
     * gris de toit, illisibles sur les rues. Les rues d'un quartier ne viennent que de près.
     */
    const val NOMS_RUES = """{"id":"$CALQUE_RUES","type":"symbol","source":"${Epingles.SOURCE_MAPBOX}","source-layer":"road","minzoom":12,
"filter":["all",["has","name"],["any",["match",["get","class"],["motorway","trunk","primary","secondary"],true,false],["all",[">=",["zoom"],14],["match",["get","class"],["tertiary","street","street_limited","pedestrian"],true,false]]]],
"layout":{"visibility":"none","symbol-placement":"line","symbol-spacing":320,"text-field":["get","name"],"text-font":["DIN Pro Medium","Arial Unicode MS Regular"],"text-size":["interpolate",["linear"],["zoom"],12,10,15,12,18,15],"text-max-angle":30,"text-padding":6},
"paint":{"text-color":"#d8d2c6","text-color-use-theme":"none","text-halo-color":"#1c1b1a","text-halo-color-use-theme":"none","text-halo-width":1.5,"text-emissive-strength":1}}"""

    val JSON: String = """{"version":8,"name":"Igor, bloc de ville","glyphs":"mapbox://fonts/mapbox/{fontstack}/{range}.pbf","projection":{"name":"globe"},
"imports":[{"id":"$IMPORT","url":"${StylesCarte.MAPBOX_STANDARD}","config":{${REGLAGES.joinToString(",") { (n, v) -> "\"$n\":" + if (v is Boolean) "$v" else "\"$v\"" }}}}],
"lights":$LUMIERES,
"fog":{"range":[18,20],"color":"$FOND","high-color":"$FOND","space-color":"$FOND","horizon-blend":0,"star-intensity":0,"color-use-theme":"none","high-color-use-theme":"none","space-color-use-theme":"none"},
"terrain":{"source":"bloc-sol","exaggeration":0},
"sources":{"bloc-sol":{"type":"raster-dem","url":"mapbox://mapbox.mapbox-terrain-dem-v1","tileSize":514,"maxzoom":14}},"layers":[]}"""
}

/**
 * La table de teintes de la maquette (seize pas par couleur, une image de 256 × 16) : ses propres gris y passent sans changer ;
 * une couleur vive y devient le gris chaud de même clarté, un vert un vert de gris, et rien ne dépasse le gris des toits.
 */
private const val TEINTES = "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"
