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
    const val PARC = "#2c312b"
    const val RUE = "#474541"
    const val AUTOROUTE = "#7a6f58"
    /**
     * La couleur des toits voulue à l'écran, et celle demandée pour s'en approcher : Mapbox dore les siens (726f69 y donnait
     * 7a6d5d sur le téléphone, sans qu'on sache s'il ajoute du jaune ou force la teinte). Un gris neutre convient aux deux.
     */
    const val TOIT = "#726f69"
    const val BATIMENT = "#6f6f6f"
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
 * une couleur vive y devient le gris chaud de même clarté, un vert un vert de gris (palette « Pierre », croquis 209), et rien
 * ne dépasse le gris des toits : la lumière de Mapbox éclaircit d'un tiers les monuments, qui finissent juste au-dessus d'eux.
 */
private const val TEINTES = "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"
