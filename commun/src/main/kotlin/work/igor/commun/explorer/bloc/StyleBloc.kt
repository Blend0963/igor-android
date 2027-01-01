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
    /** Mapbox assombrit les parcs d'un cinquième (2c312b y donnait 222621, mesuré sur le téléphone) : on demande un peu plus clair. */
    const val PARC_DEMANDE = "#363c35"
    const val RUE = "#474541"
    const val AUTOROUTE = "#76736c"
    /**
     * Les toits. Mapbox garde la clarté demandée mais force la teinte (726f69 donnait 7a6d5d, un gris neutre donnait 645453,
     * rosé ; mesuré sur le téléphone) : c'est la table de teintes, appliquée ensuite, qui ramène l'un et l'autre à la pierre.
     */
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
        "colorWater" to EAU, "colorGreenspace" to PARC_DEMANDE, "colorRoads" to RUE, "colorTrunks" to AUTOROUTE, "colorMotorways" to AUTOROUTE,
        "colorBuildings" to BATIMENT, "colorAdminBoundaries" to FRONTIERE,
    )

    /** La lumière qui porte les ombres. */
    const val SOLEIL = "bloc-soleil"

    /** Le sol en reçoit exactement 1 (0,25 + 0,9375 × cos 36,87°) : sa couleur à l'écran est celle qu'on a choisie. */
    private const val LUMIERES = """[{"id":"bloc-ambiance","type":"ambient","properties":{"color":"#ffffff","color-use-theme":"none","intensity":0.25}},
{"id":"$SOLEIL","type":"directional","properties":{"color":"#ffffff","color-use-theme":"none","intensity":0.9375,"direction":[232.6,36.87],"cast-shadows":true,"shadow-intensity":0.45}}]"""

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
 * une couleur vive, un toit rosé ou doré y prennent la teinte de la pierre à clarté égale, un vert un vert de gris (palette
 * « Pierre », croquis 209), et rien ne dépasse le gris des toits. Les pierres claires des monuments tombent même un peu
 * dessous : la lumière de Mapbox les éclaircit d'un tiers, ils finissent juste au-dessus des toits.
 */
private const val TEINTES = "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"
