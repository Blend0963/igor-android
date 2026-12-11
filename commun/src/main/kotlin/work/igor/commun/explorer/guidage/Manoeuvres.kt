package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.Etape
import work.igor.commun.guidage.Pictos
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * Une consigne du guidage : [texte] la phrase entière (avec la route et les panneaux), [court] ce qu'il faut faire
 * seulement (montré de loin), [picto] le pictogramme (un nom de `Pictos`, croquis 78), [numeros] et [direction] les panneaux.
 * Rond-point : [rang] le rang de la sortie, [angle] son cap (0 en face, 90 à droite, ±180 demi-tour) ; étape : [rang] son numéro.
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
    val rang: Int? = null,
    val angle: Int? = null,
)

/** Les manœuvres en français, comme gps-guidance.js (gpsTomTomStep, gpsStep, gpsMetres). */
object Manoeuvres {
    private val PICTO_TOMTOM = mapOf(
        "TURN_LEFT" to Pictos.TOURNER_GAUCHE, "TURN_RIGHT" to Pictos.TOURNER_DROITE,
        "KEEP_LEFT" to Pictos.FOURCHE_GAUCHE, "KEEP_RIGHT" to Pictos.FOURCHE_DROITE,
        "BEAR_LEFT" to Pictos.LEGER_GAUCHE, "BEAR_RIGHT" to Pictos.LEGER_DROITE, "SHARP_LEFT" to Pictos.FORT_GAUCHE, "SHARP_RIGHT" to Pictos.FORT_DROITE,
        "MAKE_UTURN" to Pictos.DEMI_TOUR, "TRY_MAKE_UTURN" to Pictos.DEMI_TOUR, "STRAIGHT" to Pictos.TOUT_DROIT, "FOLLOW" to Pictos.TOUT_DROIT,
        "DEPART" to Pictos.DEPART, "TRANSIT" to Pictos.TOUT_DROIT,
        "ARRIVE" to Pictos.ARRIVEE, "ARRIVE_LEFT" to Pictos.ARRIVEE_GAUCHE, "ARRIVE_RIGHT" to Pictos.ARRIVEE_DROITE,
        "WAYPOINT_REACHED" to Pictos.ETAPE, "WAYPOINT_LEFT" to Pictos.ETAPE, "WAYPOINT_RIGHT" to Pictos.ETAPE,
        "MOTORWAY_EXIT_LEFT" to Pictos.SORTIE_GAUCHE, "MOTORWAY_EXIT_RIGHT" to Pictos.SORTIE_DROITE, "TAKE_EXIT" to Pictos.SORTIE_DROITE,
        "SWITCH_PARALLEL_ROAD" to Pictos.FOURCHE_DROITE, "SWITCH_MAIN_ROAD" to Pictos.FOURCHE_GAUCHE,
        "ENTRANCE_RAMP" to Pictos.INSERTION_DROITE, "ENTER_MOTORWAY" to Pictos.INSERTION_DROITE,
        "ENTER_FREEWAY" to Pictos.INSERTION_DROITE, "ENTER_HIGHWAY" to Pictos.INSERTION_DROITE, "TAKE_FERRY" to Pictos.FERRY,
    )

    /** Le cap d'une sortie de rond-point d'après la manœuvre de TomTom (à défaut de l'angle de l'étape). */
    private val CAP_ROND_POINT = mapOf("ROUNDABOUT_CROSS" to 0, "ROUNDABOUT_RIGHT" to 90, "ROUNDABOUT_LEFT" to -90, "ROUNDABOUT_BACK" to 180)

    /** Une étape d'igor-geo (TomTom, et HERE ou Mapbox mis à la même forme) → la consigne (gpsTomTomStep). */
    fun deTomTom(e: Etape): Consigne {
        val m = e.manoeuvre
        val rondPoint = m.startsWith("ROUNDABOUT")
        val picto = PICTO_TOMTOM[m] ?: when {
            rondPoint -> Pictos.ROND_POINT
            "TOLL" in m -> Pictos.PEAGE
            "LEFT" in m -> Pictos.TOURNER_GAUCHE
            "RIGHT" in m -> Pictos.TOURNER_DROITE
            else -> Pictos.TOUT_DROIT
        }
        val rangSortie = e.sortie.toIntOrNull()?.takeIf { it in 1..12 }
        val angle = if (rondPoint) (e.angle?.takeIf { it.isFinite() }?.let { Math.round(it).toInt().coerceIn(-360, 360) } ?: CAP_ROND_POINT[m]) else null
        val donne = accorde(e.texte.trim())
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
        return Consigne(donne.ifEmpty { court }, court, picto, e.route, e.numeros, e.direction, e.sortie, m,
            rang = if (rondPoint) rangSortie else null, angle = angle)
    }

    private val COTE_OSRM = mapOf(
        "left" to "à gauche", "right" to "à droite", "slight left" to "légèrement à gauche", "slight right" to "légèrement à droite",
        "sharp left" to "franchement à gauche", "sharp right" to "franchement à droite", "straight" to "tout droit", "uturn" to "demi-tour",
    )
    private val PICTO_OSRM = mapOf(
        "left" to Pictos.TOURNER_GAUCHE, "right" to Pictos.TOURNER_DROITE, "slight left" to Pictos.LEGER_GAUCHE, "slight right" to Pictos.LEGER_DROITE,
        "sharp left" to Pictos.FORT_GAUCHE, "sharp right" to Pictos.FORT_DROITE, "straight" to Pictos.TOUT_DROIT, "uturn" to Pictos.DEMI_TOUR,
    )
    private val CAP_OSRM = mapOf(
        "left" to -90, "right" to 90, "slight left" to -45, "slight right" to 45, "sharp left" to -135, "sharp right" to 135, "straight" to 0, "uturn" to 180,
    )

    /**
     * Une étape à la manière d'OSRM (type, modifier, nom de la route, sortie de rond-point) → la consigne (gpsStep) ;
     * igor-geo ne renvoie pas OSRM, mais le texte reste le même que sur le site pour une route qui viendrait de lui.
     */
    fun dOsrm(type: String, modifier: String?, route: String, sortieRondPoint: Int? = null, sortie: String = ""): Consigne {
        val rondPoint = type == "roundabout" || type == "rotary" || type == "roundabout turn"
        fun phrase(avecNom: Boolean): Pair<String, String> {
            val mod = modifier ?: "straight"
            val cote = COTE_OSRM[mod].orEmpty()
            val r = if (avecNom) route else ""
            val sur = if (r.isNotEmpty()) " sur $r" else ""
            var picto = PICTO_OSRM[mod] ?: Pictos.TOUT_DROIT
            val t = when {
                type == "depart" -> { picto = Pictos.DEPART; "Partez" + if (r.isNotEmpty()) " par $r" else "" }
                type == "arrive" -> {
                    picto = when (mod) { "left" -> Pictos.ARRIVEE_GAUCHE; "right" -> Pictos.ARRIVEE_DROITE; else -> Pictos.ARRIVEE }
                    "Arrivée à destination" + when (mod) { "left" -> ", sur la gauche"; "right" -> ", sur la droite"; else -> "" } }
                rondPoint -> { picto = Pictos.ROND_POINT; "Au rond-point, prenez la ${rang(sortieRondPoint ?: 1)} sortie$sur" }
                type == "exit roundabout" || type == "exit rotary" -> { picto = Pictos.ROND_POINT; "Sortez du rond-point$sur" }
                mod == "uturn" -> "Faites demi-tour$sur"
                type == "merge" -> { picto = if ("right" in mod) Pictos.INSERTION_GAUCHE else Pictos.INSERTION_DROITE; "Insérez-vous" + (if (cote.isNotEmpty() && mod != "straight") " $cote" else "") + sur }
                type == "on ramp" -> "Prenez la bretelle" + (if (mod != "straight") " $cote" else "") + sur
                type == "off ramp" -> {
                    picto = if ("left" in mod) Pictos.SORTIE_GAUCHE else Pictos.SORTIE_DROITE
                    "Prenez la sortie" + (if (sortie.isNotEmpty()) " $sortie" else if (mod != "straight") " $cote" else "") + sur
                }
                type == "fork" -> { picto = if ("left" in mod) Pictos.FOURCHE_GAUCHE else Pictos.FOURCHE_DROITE; "Restez " + (if ("left" in mod) "à gauche" else if ("right" in mod) "à droite" else "tout droit") + sur }
                type == "continue" || type == "new name" || mod == "straight" -> "Continuez" + (if (mod == "straight") " tout droit" else " $cote") + sur
                else -> "Tournez $cote$sur"
            }
            return t to picto
        }
        val (texte, picto) = phrase(true)
        return Consigne(texte, phrase(false).first, picto, route, sortie = sortie, manoeuvre = type,
            rang = if (rondPoint) sortieRondPoint?.takeIf { it in 1..12 } ?: 1 else null, angle = if (rondPoint) modifier?.let { CAP_OSRM[it] } else null)
    }

    private fun rang(n: Int) = if (n == 1) "1re" else "${n}e"

    /** Les ordinaux d'une sortie, d'une bretelle ou d'une voie, au féminin. */
    private val ORDINAUX_FEMININS = mapOf("premier" to "première", "dernier" to "dernière", "second" to "seconde", "1er" to "1re", "1ère" to "1re")
    private val ORDINAL_MASCULIN = Regex("""\b(la|une) (premier|dernier|second|1er|1ère) (sortie|bretelle|voie)\b""", RegexOption.IGNORE_CASE)

    /**
     * Le texte d'un fournisseur d'itinéraire, accordé : « la premier sortie » (capture du 10 décembre 2026) devient
     * « la première sortie », « la 1er sortie » « la 1re sortie ». Le reste ne bouge pas (« le premier carrefour »).
     */
    fun accorde(texte: String): String = ORDINAL_MASCULIN.replace(texte) { m ->
        val (art, ord, nom) = m.destructured
        val f = ORDINAUX_FEMININS.getValue(ord.lowercase())
        "$art ${if (ord[0].isUpperCase()) f.replaceFirstChar { it.uppercase() } else f} $nom"
    }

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
