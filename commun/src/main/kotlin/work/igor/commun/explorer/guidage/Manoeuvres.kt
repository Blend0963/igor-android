package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.Etape
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * Une consigne du guidage : [texte] la phrase entière (avec la route et les panneaux), [court] ce qu'il faut faire
 * seulement (montré de loin), [picto] le pictogramme (nom MDI sans « mdi: »), [numeros] et [direction] les panneaux.
 */
data class Consigne(
    val texte: String,
    val court: String,
    val picto: String,
    val route: String = "",
    val numeros: List<String> = emptyList(),
    val direction: String = "",
    val sortie: String = "",
    val manoeuvre: String = "",
)

/** Les manœuvres en français, comme gps-guidance.js (gpsTomTomStep, gpsStep, gpsMetres). */
object Manoeuvres {
    private val PICTO_TOMTOM = mapOf(
        "TURN_LEFT" to "arrow-left-top", "TURN_RIGHT" to "arrow-right-top", "KEEP_LEFT" to "arrow-top-left", "KEEP_RIGHT" to "arrow-top-right",
        "BEAR_LEFT" to "arrow-top-left", "BEAR_RIGHT" to "arrow-top-right", "SHARP_LEFT" to "arrow-left-bottom", "SHARP_RIGHT" to "arrow-right-bottom",
        "MAKE_UTURN" to "arrow-u-left-top", "TRY_MAKE_UTURN" to "arrow-u-left-top", "STRAIGHT" to "arrow-up", "DEPART" to "navigation-variant", "TRANSIT" to "bus-clock",
        "ARRIVE" to "flag-checkered", "ARRIVE_LEFT" to "flag-checkered", "ARRIVE_RIGHT" to "flag-checkered", "WAYPOINT_REACHED" to "flag-checkered",
        "MOTORWAY_EXIT_LEFT" to "arrow-top-left", "MOTORWAY_EXIT_RIGHT" to "arrow-top-right", "TAKE_EXIT" to "arrow-top-right",
        "SWITCH_PARALLEL_ROAD" to "call-split", "SWITCH_MAIN_ROAD" to "call-split", "ENTRANCE_RAMP" to "call-merge", "ENTER_MOTORWAY" to "call-merge",
        "ENTER_FREEWAY" to "call-merge", "ENTER_HIGHWAY" to "call-merge", "TAKE_FERRY" to "ferry",
    )

    /** Une étape d'igor-geo (TomTom, et HERE ou Mapbox mis à la même forme) → la consigne (gpsTomTomStep). */
    fun deTomTom(e: Etape): Consigne {
        val m = e.manoeuvre
        val picto = PICTO_TOMTOM[m] ?: when {
            m.startsWith("ROUNDABOUT") -> "rotate-left"
            "LEFT" in m -> "arrow-left-top"
            "RIGHT" in m -> "arrow-right-top"
            else -> "arrow-up"
        }
        val donne = e.texte.trim()
        val texte = donne.ifEmpty { if (m.startsWith("ARRIVE")) "Arrivée à destination" else "Continuez" }
        val cote = if ("LEFT" in m) "à gauche" else if ("RIGHT" in m) "à droite" else ""
        val n = e.sortie.toIntOrNull() ?: 0
        val court = when {
            m.startsWith("ARRIVE") || "WAYPOINT" in m -> texte
            m == "DEPART" -> "Partez"
            m.startsWith("ROUNDABOUT") -> "Au rond-point" + if (n > 0) ", prenez la ${rang(n)} sortie" else ""
            "EXIT" in m -> "Prenez la sortie" + when { e.sortie.isNotEmpty() -> " ${e.sortie}"; cote.isNotEmpty() -> " $cote"; else -> "" }
            "UTURN" in m -> "Faites demi-tour"
            m.startsWith("SHARP") -> "Tournez franchement $cote"
            m.startsWith("TURN") -> "Tournez $cote"
            m.startsWith("KEEP") || m.startsWith("BEAR") -> "Restez $cote"
            "ENTER" in m || "ENTRANCE" in m -> "Insérez-vous"
            m == "STRAIGHT" -> "Continuez tout droit"
            else -> texte
        }
        // Sans phrase de TomTom, la manœuvre seule (« Tournez à droite ») plutôt qu'un « Continuez » trompeur.
        return Consigne(donne.ifEmpty { court }, court, picto, e.route, e.numeros, e.direction, e.sortie, m)
    }

    private val COTE_OSRM = mapOf(
        "left" to "à gauche", "right" to "à droite", "slight left" to "légèrement à gauche", "slight right" to "légèrement à droite",
        "sharp left" to "franchement à gauche", "sharp right" to "franchement à droite", "straight" to "tout droit", "uturn" to "demi-tour",
    )
    private val PICTO_OSRM = mapOf(
        "left" to "arrow-left-top", "right" to "arrow-right-top", "slight left" to "arrow-top-left", "slight right" to "arrow-top-right",
        "sharp left" to "arrow-left-bottom", "sharp right" to "arrow-right-bottom", "straight" to "arrow-up", "uturn" to "arrow-u-left-top",
    )

    /**
     * Une étape à la manière d'OSRM (type, modifier, nom de la route, sortie de rond-point) → la consigne (gpsStep) ;
     * igor-geo ne renvoie pas OSRM, mais le texte reste le même que sur le site pour une route qui viendrait de lui.
     */
    fun dOsrm(type: String, modifier: String?, route: String, sortieRondPoint: Int? = null, sortie: String = ""): Consigne {
        fun phrase(avecNom: Boolean): Pair<String, String> {
            val mod = modifier ?: "straight"
            val cote = COTE_OSRM[mod].orEmpty()
            val r = if (avecNom) route else ""
            val sur = if (r.isNotEmpty()) " sur $r" else ""
            var picto = PICTO_OSRM[mod] ?: "arrow-up"
            val t = when {
                type == "depart" -> { picto = "navigation-variant"; "Partez" + if (r.isNotEmpty()) " par $r" else "" }
                type == "arrive" -> { picto = "flag-checkered"; "Arrivée à destination" + when (mod) { "left" -> ", sur la gauche"; "right" -> ", sur la droite"; else -> "" } }
                type == "roundabout" || type == "rotary" || type == "roundabout turn" -> { picto = "rotate-left"; "Au rond-point, prenez la ${rang(sortieRondPoint ?: 1)} sortie$sur" }
                type == "exit roundabout" || type == "exit rotary" -> { picto = "rotate-left"; "Sortez du rond-point$sur" }
                mod == "uturn" -> "Faites demi-tour$sur"
                type == "merge" -> { picto = "call-merge"; "Insérez-vous" + (if (cote.isNotEmpty() && mod != "straight") " $cote" else "") + sur }
                type == "on ramp" -> "Prenez la bretelle" + (if (mod != "straight") " $cote" else "") + sur
                type == "off ramp" -> {
                    picto = if ("left" in mod) "arrow-top-left" else "arrow-top-right"
                    "Prenez la sortie" + (if (sortie.isNotEmpty()) " $sortie" else if (mod != "straight") " $cote" else "") + sur
                }
                type == "fork" -> { picto = "call-split"; "Restez " + (if ("left" in mod) "à gauche" else if ("right" in mod) "à droite" else "tout droit") + sur }
                type == "continue" || type == "new name" || mod == "straight" -> "Continuez" + (if (mod == "straight") " tout droit" else " $cote") + sur
                else -> "Tournez $cote$sur"
            }
            return t to picto
        }
        val (texte, picto) = phrase(true)
        return Consigne(texte, phrase(false).first, picto, route, sortie = sortie, manoeuvre = type)
    }

    private fun rang(n: Int) = if (n == 1) "1re" else "${n}e"

    /** Une distance de guidage (gpsMetres) : « 10 m » au moins, par 10 puis par 50 m, « 1,2 km », « 14 km ». */
    fun metres(m: Double): String {
        if (m >= 1000) return if (m >= 10_000) "${(m / 1000).roundToLong()} km" else "${((m / 100).roundToLong() / 10.0).toString().removeSuffix(".0").replace('.', ',')} km"
        return if (m >= 100) "${(m / 50).roundToLong() * 50} m" else "${max(10L, (m / 10).roundToLong() * 10)} m"
    }

    /** La même distance, à dire : « 300 mètres », « 1,2 kilomètres ». */
    fun dite(m: Double): String = metres(m).replace(" m", " mètres").replace(" km", " kilomètres")

    /** Ce que dit la voix (navTick) : à la manœuvre la phrase seule, avant « Dans 300 mètres, tournez à droite ». */
    fun annonce(c: Consigne, distance: Double, auVirage: Boolean): String {
        val dir = c.direction.split(", ").first()
        val dit = c.texte + if (c.direction.isNotEmpty() && !c.texte.contains(dir)) ", direction $dir" else ""
        return if (auVirage) dit else "Dans ${dite(distance)}, " + dit.replaceFirstChar { it.lowercase() }
    }

    /** « direction … » sous la consigne, sans redire ce que la phrase dit déjà (banner). */
    fun direction(c: Consigne, texteMontre: String): String {
        if (c.direction.isEmpty()) return ""
        val parts = c.direction.split(", ")
        val reste = if (texteMontre.contains(parts.first())) parts.drop(1).joinToString(", ") else c.direction
        return if (reste.isEmpty()) "" else "direction $reste"
    }

    /** La couleur d'un numéro de route (panneaux français : A et N rouges, D jaune, E vert, M bleu) (gpsShield). */
    fun ecusson(ref: String): String = when (ref.trim().firstOrNull()?.uppercaseChar()) {
        'A' -> "a"; 'N', 'R' -> "n"; 'D' -> "d"; 'E' -> "e"; 'M' -> "m"; else -> ""
    }
}
