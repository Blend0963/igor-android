package work.igor.commun

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/** A lit lamp that tells no colour: Igor's warm white (as on the wall). */
const val IGOR_WHITE = 0xFFFFC578

/** How a tile looks: lit or not, in which colour (ARGB; null: the palette's own), and what it says under its name. */
data class TileLook(val on: Boolean, val color: Long?, val detail: String, val gone: Boolean = false, val alarm: Boolean = false)

/** What the state becomes, shown at once while the command travels. */
data class Aim(val state: String? = null, val attributes: Map<String, JsonElement> = emptyMap()) {
    fun applyTo(s: EntityState) = s.copy(state = state ?: s.state, attributes = JsonObject(s.attributes + attributes))
}

/** A call to make on the site, for one entity. */
data class ServiceCall(val service: String, val entityId: String, val data: JsonObject = JsonObject(emptyMap()), val aim: Aim? = null)

sealed interface Tap {
    data class Call(val call: ServiceCall) : Tap
    /** Opens the options (a sensor, a thermostat, a tile set to « more-info »). */
    data object Options : Tap
    /** Done on the site (the alarm clock). */
    data object Site : Tap
    data object Nothing : Tap
}

sealed interface Option {
    val label: String
    data class Toggle(override val label: String, val on: Boolean, val call: ServiceCall) : Option
    data class Slider(override val label: String, val value: Float, val min: Float, val max: Float, val step: Float, val unit: String, val call: (Float) -> ServiceCall) : Option
    /** A list to choose from; [none]: what its line says when nothing is chosen. */
    data class Choices(override val label: String, val choices: List<Choice>, val layout: Layout = Layout.Page, val none: String = "—") : Option
    /** A lamp's colour, on the wheel; [current] only when the lamp is in colour (not in white). */
    data class Hue(override val label: String, val current: Long?, val hue: Double?, val saturation: Double?, val call: (Double, Double) -> ServiceCall) : Option
    /** A lamp's white, from warm ([min] kelvins) to cold ([max]); [kelvin] only when the lamp is in white. */
    data class White(override val label: String, val kelvin: Int?, val min: Int, val max: Int, val call: (Int) -> ServiceCall) : Option
    data class Actions(override val label: String, val actions: List<Choice>) : Option
}

/** Where a list goes on the sheet (croquis 53). */
enum class Layout {
    /** A line with its value, opening its own page (« Ambiances · aucun › »). */
    Page,
    /** Short (five at most): left on the main page, side by side. */
    Inline,
    /** A player's own sources: big buttons, on the main page. */
    Big,
}

/** [detail]: a smaller second line (a source's real name, under the name shown). */
data class Choice(val label: String, val selected: Boolean, val call: ServiceCall, val icon: String? = null, val detail: String? = null)

/** What an option's line says it is now (null: a colour, shown as a dot). */
fun Option.summary(): String? = when (this) {
    is Option.Choices -> choices.firstOrNull { it.selected }?.label?.takeUnless { it.lowercase() in NONE_WORDS } ?: none
    is Option.White -> kelvin?.let(::whiteWords) ?: "—"
    is Option.Hue -> if (current != null) null else "aucune"
    is Option.Toggle -> if (on) "oui" else "non"
    is Option.Slider -> "${value.roundToInt()} $unit"
    is Option.Actions -> ""
}

/** A white in words. */
fun whiteWords(kelvin: Int): String = when {
    kelvin <= 3300 -> "chaud"
    kelvin <= 4800 -> "neutre"
    else -> "froid"
}

private val NONE_WORDS = setOf("none", "off", "aucun", "aucune")
private val COLOR_MODES = setOf("hs", "rgb", "xy", "rgbw", "rgbww")

private val GONE = setOf("unavailable", "unknown")
private val TOGGLED = setOf("light", "switch", "input_boolean", "fan")
private const val MAX_CHOICES = 40

/** A number only if it is one: « NaN » and « Infinity » are no numbers (rounding them would crash). */
internal fun EntityState.num(k: String): Double? = (attributes[k] as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() }
internal fun EntityState.text(k: String): String? = (attributes[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
private fun EntityState.bool(k: String): Boolean? = (attributes[k] as? JsonPrimitive)?.booleanOrNull
private fun EntityState.strings(k: String): List<String> = (attributes[k] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()
private fun EntityState.numbers(k: String): List<Double>? = (attributes[k] as? JsonArray)?.map { (it as? JsonPrimitive)?.doubleOrNull?.takeIf { d -> d.isFinite() } ?: return null }

private fun argb(r: Int, g: Int, b: Int): Long = 0xFF000000L or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
private fun decimal(v: Double): String = if (v == v.roundToInt().toDouble()) v.roundToInt().toString() else v.toString().replace('.', ',')
private fun data(vararg p: Pair<String, Any>): JsonObject = JsonObject(p.associate { (k, v) ->
    k to when (v) {
        is JsonElement -> v
        is Number -> JsonPrimitive(v)
        is Boolean -> JsonPrimitive(v)
        is List<*> -> JsonArray(v.map { JsonPrimitive(it as Number) })
        else -> JsonPrimitive(v.toString())
    }
})

/** A lamp's colour: its own, else its white's warmth, else Igor's white. */
fun lightColor(s: EntityState): Long {
    s.numbers("rgb_color")?.takeIf { it.size == 3 }?.let { (r, g, b) -> return argb(r.toInt().coerceIn(0, 255), g.toInt().coerceIn(0, 255), b.toInt().coerceIn(0, 255)) }
    s.numbers("hs_color")?.takeIf { it.size == 2 }?.let { (h, sat) -> return hsColor(h, sat) }
    s.num("color_temp_kelvin")?.let { return kelvinColor(it) }
    s.num("color_temp")?.takeIf { it > 0 }?.let { return kelvinColor(1_000_000 / it) }
    return IGOR_WHITE
}

fun hsColor(hue: Double, saturation: Double): Long {
    val h = ((hue % 360) + 360) % 360 / 60
    val c = (saturation / 100).coerceIn(0.0, 1.0)
    val x = c * (1 - abs(h % 2 - 1))
    val p = when { h < 1 -> listOf(c, x, 0.0); h < 2 -> listOf(x, c, 0.0); h < 3 -> listOf(0.0, c, x); h < 4 -> listOf(0.0, x, c); h < 5 -> listOf(x, 0.0, c); else -> listOf(c, 0.0, x) }
    val (r, g, b) = p.map { ((it + 1 - c) * 255).roundToInt() }
    return argb(r, g, b)
}

/** The colour of a white, from its temperature (Tanner Helland's approximation). */
fun kelvinColor(kelvin: Double): Long {
    val t = kelvin.coerceIn(1000.0, 40000.0) / 100
    val r = if (t <= 66) 255.0 else 329.698727446 * (t - 60).pow(-0.1332047592)
    val g = if (t <= 66) 99.4708025861 * ln(t) - 161.1195681661 else 288.1221695283 * (t - 60).pow(-0.0755148492)
    val b = if (t >= 66) 255.0 else if (t <= 19) 0.0 else 138.5177312231 * ln(t - 10) - 305.0447927307
    return argb(r.roundToInt().coerceIn(0, 255), g.roundToInt().coerceIn(0, 255), b.roundToInt().coerceIn(0, 255))
}

/** How a tile looks for this state (null: the entity is not in the house). */
/**
 * The colour a lit tile takes (croquis 54, choix B, as the site): a lamp its
 * own, the others their kind's (media violet, fans teal as croquis 175, switches amber,
 * covers and vacuums green, the rest blue). Null: not lit.
 */
fun tileColour(spec: TileSpec, s: EntityState?, look: TileLook): Long? {
    if (!look.on) return null
    look.color?.let { return it }
    val domain = spec.service?.substringBefore('.') ?: s?.domain ?: spec.entity?.substringBefore('.')
    return when (domain) {
        "light" -> IGOR_WHITE
        "media_player", "remote" -> 0xFFB48CE0
        "fan" -> 0xFF4FC8BD
        "humidifier", "climate" -> 0xFF59D0E0
        "switch", "input_boolean", "automation", "siren" -> 0xFFE0A33A
        "cover", "vacuum", "valve", "lock" -> 0xFF5CC28F
        else -> 0xFF6CC4F5
    }
}

fun tileLook(spec: TileSpec, s: EntityState?): TileLook {
    if (s == null) return TileLook(false, null, "introuvable", gone = true)
    if (s.state in GONE) return TileLook(false, null, "indisponible", gone = true)
    val look = if (spec.service != null) serviceLook(spec, s) else ownLook(s, spec.sources)
    return spec.text[s.state]?.let { look.copy(detail = it) } ?: look
}

private fun serviceLook(spec: TileSpec, s: EntityState): TileLook {
    val sv = spec.service!!.substringAfter('.')
    val busy = (sv == "open_cover" && s.state == "opening") || (sv == "close_cover" && s.state == "closing") ||
        (sv == "stop_cover" && (s.state == "opening" || s.state == "closing")) ||
        (sv == "return_to_base" && s.state == "returning") || (sv == "start_pause" && s.state == "cleaning")
    val on = busy || (spec.lit != null && s.state == spec.lit)
    val detail = when {
        s.state == "opening" -> if (sv == "stop_cover") "toucher pour arrêter" else "s'ouvre…"
        s.state == "closing" -> if (sv == "stop_cover") "toucher pour arrêter" else "se ferme…"
        on -> words(s)
        else -> ""
    }
    return TileLook(on, null, detail)
}

private fun ownLook(s: EntityState, sources: Map<String, String> = emptyMap()): TileLook = when (s.domain) {
    "light" -> if (s.state == "on")
        TileLook(true, lightColor(s), s.num("brightness")?.let { "${(it / 2.55).roundToInt()} %" } ?: "allumée")
    else TileLook(false, null, "éteinte")
    "fan" -> if (s.state == "on") {
        val parts = listOfNotNull(s.num("percentage")?.let { "vitesse ${it.roundToInt()} %" } ?: "en marche", "oscille".takeIf { s.bool("oscillating") == true }, s.text("preset_mode"))
        TileLook(true, null, parts.joinToString(" · "))
    } else TileLook(false, null, "arrêté")
    "cover" -> TileLook(s.state in setOf("open", "opening", "closing"), null, words(s))
    "climate" -> {
        val on = s.state != "off"
        val act = s.text("hvac_action") ?: ""
        val mode = act.ifBlank { s.state }
        val color = when {
            !on -> null
            "cool" in mode -> 0xFF6CC4F5
            "heat" in mode -> 0xFFE88040
            "dry" in mode || "fan" in mode -> 0xFF59D0E0
            else -> 0xFF5CC28F
        }
        val what = mapOf("heating" to "chauffe", "cooling" to "refroidit", "idle" to "en attente", "drying" to "déshumidifie", "fan" to "ventile")[act] ?: HVAC[s.state] ?: s.state
        TileLook(on, color, if (on) listOfNotNull(what, s.num("temperature")?.let { "${decimal(it)} °" }).joinToString(" · ") else "arrêt")
    }
    "media_player" -> {
        // Croquis 177 et 182 : la tuile n'est allumée que si quelque chose joue, comme la lueur du bas ; en pause ou au repos,
        // elle est grise. Un appareil qui ne dit que « on » (le projecteur) est allumé : sa tuile aussi.
        val on = s.state in setOf("playing", "buffering", "on")
        val source = s.text("source")?.let { sources[it] ?: it }
        val title = s.text("media_title")?.let { t -> listOfNotNull(t, s.text("media_artist")).joinToString(" · ") }
        TileLook(on, null, when (s.state) {
            "playing" -> title ?: s.text("app_name") ?: source ?: "en lecture"
            "paused" -> listOfNotNull("en pause", title).joinToString(" · ")
            "standby" -> "en veille"
            "off" -> "éteint"
            "idle" -> s.text("app_name") ?: source ?: "au repos"
            else -> s.text("app_name") ?: source ?: "allumé"
        })
    }
    "vacuum" -> TileLook(s.state in setOf("cleaning", "returning", "paused"), null, words(s), alarm = s.state == "error")
    "scene" -> TileLook(false, null, "")
    "script" -> TileLook(s.state == "on", null, if (s.state == "on") "en cours…" else "")
    "lock" -> TileLook(s.state != "locked", null, mapOf("locked" to "verrouillée", "unlocked" to "déverrouillée", "jammed" to "bloquée", "open" to "ouverte")[s.state] ?: s.state, alarm = s.state == "jammed")
    "alarm_control_panel" -> TileLook(s.state != "disarmed", null, if (s.state == "disarmed") "désarmée" else "armée", alarm = s.state == "triggered")
    "sensor" -> TileLook(false, null, listOfNotNull(s.state, s.unit).joinToString(" "))
    // The helpers of the house (the TV's volume, the Bluetooth's buttons and device).
    "input_number", "number" -> TileLook(false, null, Words.value(s.state, s.unit))
    "input_button", "button" -> TileLook(false, null, "")
    "input_text", "text" -> TileLook(false, null, s.state.take(80))
    else -> {
        val on = s.state in setOf("on", "open", "home", "active")
        TileLook(on, null, if (on) "activé" else "désactivé")
    }
}

private val HVAC = mapOf("off" to "Arrêt", "heat" to "Chauffe", "cool" to "Froid", "auto" to "Auto", "heat_cool" to "Chaud/froid", "dry" to "Sec", "fan_only" to "Ventilation")
private val VACUUM = mapOf("cleaning" to "nettoie", "docked" to "à la base", "returning" to "rentre…", "paused" to "en pause", "idle" to "à l'arrêt", "error" to "bloqué")

private fun words(s: EntityState): String = when (s.domain) {
    "cover" -> when (s.state) {
        "opening" -> "s'ouvre…"
        "closing" -> "se ferme…"
        "open" -> s.num("current_position")?.takeIf { it < 100 }?.let { "ouvert à ${it.roundToInt()} %" } ?: "ouvert"
        "closed" -> "fermé"
        else -> s.state
    }
    "vacuum" -> listOfNotNull(VACUUM[s.state] ?: s.state, s.num("battery_level")?.let { "${it.roundToInt()} %" }).joinToString(" · ")
    else -> s.state
}

/**
 * A player whose features Home Assistant gives, without « pause » (1) nor « play » (16384):
 * « lecture / pause » would be refused by Home Assistant (a projector). Unsaid: as before.
 */
private fun EntityState.onlySwitches(): Boolean {
    val f = num("supported_features")?.toLong() ?: return false
    return f and 1L == 0L && f and 16384L == 0L && f and (128L or 256L) != 0L
}

/** What a touch does on a tile. The lock and the alarm are never switched by a touch. */
fun tapOf(spec: TileSpec, s: EntityState?): Tap {
    if (spec.alarm) return Tap.Site
    if (s == null || s.state in GONE) return Tap.Nothing
    if (spec.tap == "more-info") return Tap.Options
    // A lock, the alarm: never by a touch, whatever service the tile names.
    if (s.domain == "lock" || s.domain == "alarm_control_panel") return Tap.Options
    val id = s.entityId
    spec.service?.let { service ->
        if (NEVER_TOUCHED.any(service::startsWith)) return Tap.Options
        if (service == "vacuum.start_pause") return Tap.Call(ServiceCall(if (s.state == "cleaning") "vacuum.pause" else "vacuum.start", id))
        return Tap.Call(ServiceCall(service, id))
    }
    return when (s.domain) {
        in TOGGLED -> Tap.Call(ServiceCall("${s.domain}.toggle", id, aim = Aim(if (s.state == "on") "off" else "on")))
        "cover" -> if (s.state == "open" || s.state == "opening") Tap.Call(ServiceCall("cover.close_cover", id, aim = Aim("closing")))
        else Tap.Call(ServiceCall("cover.open_cover", id, aim = Aim("opening")))
        "scene" -> Tap.Call(ServiceCall("scene.turn_on", id))
        "script" -> Tap.Call(ServiceCall("script.turn_on", id, aim = Aim("on")))
        // A player that neither plays nor pauses (the BenQ projector): a touch switches it, as a lamp.
        "media_player" -> if (s.onlySwitches()) {
            val off = s.state == "off" || s.state == "standby"
            Tap.Call(ServiceCall(if (off) "media_player.turn_on" else "media_player.turn_off", id, aim = Aim(if (off) "on" else "off")))
        } else Tap.Call(ServiceCall("media_player.media_play_pause", id,
            // Playing or paused: the other one shown at once. Any other state (idle, off): no guess.
            aim = when (s.state) { "playing" -> Aim("paused"); "paused" -> Aim("playing"); else -> null }))
        "vacuum" -> Tap.Call(ServiceCall(if (s.state == "cleaning") "vacuum.pause" else "vacuum.start", id))
        // A helper button is pressed by a touch; a device's own button (restart, open a door…) only from its options.
        "input_button" -> Tap.Call(ServiceCall("input_button.press", id))
        else -> Tap.Options
    }
}

/**
 * What an entity offers on a long press, as Home Assistant's own dialog, each with the call it makes.
 * With its tile ([spec]), a player offers only the sources kept there.
 * [others]: the other states the device reads (a vacuum's cleaning mode is its own `select`).
 */
fun optionsFor(s: EntityState, spec: TileSpec? = null, others: (String) -> EntityState? = { null }): List<Option> {
    if (s.state in GONE) return emptyList()
    val id = s.entityId
    val on = s.state == "on"
    return when (s.domain) {
        "light" -> buildList {
            add(Option.Toggle("Allumée", on, ServiceCall(if (on) "light.turn_off" else "light.turn_on", id, aim = Aim(if (on) "off" else "on"))))
            val modes = s.strings("supported_color_modes").toSet()
            if (modes.isEmpty() || modes != setOf("onoff")) {
                add(Option.Slider("Luminosité", ((s.num("brightness") ?: 0.0) / 2.55).roundToInt().toFloat().coerceIn(0f, 100f), 1f, 100f, 1f, "%") { v ->
                    val pct = v.roundToInt().coerceIn(1, 100)
                    ServiceCall("light.turn_on", id, data("brightness_pct" to pct), Aim("on", mapOf("brightness" to JsonPrimitive((pct * 2.55).roundToInt()))))
                })
            }
            // Home Assistant gives a lamp in white a hue as well: its mode says which one it is in.
            val mode = s.text("color_mode")
            val inWhite = mode == "color_temp" || (mode == null && s.num("color_temp_kelvin") != null)
            val inColour = mode in COLOR_MODES || (mode == null && !inWhite && (s.numbers("hs_color") != null || s.numbers("rgb_color") != null))
            if ("color_temp" in modes) {
                val lo = (s.num("min_color_temp_kelvin") ?: 2000.0).roundToInt().coerceIn(1000, 12000)
                val hi = (s.num("max_color_temp_kelvin") ?: 6500.0).roundToInt().coerceIn(lo + 1, 12001)
                val now = if (inWhite) s.num("color_temp_kelvin")?.roundToInt()?.coerceIn(lo, hi) else null
                add(Option.White("Blanc", now, lo, hi) { v ->
                    val k = v.coerceIn(lo, hi)
                    ServiceCall("light.turn_on", id, data("color_temp_kelvin" to k), Aim("on", mapOf("color_temp_kelvin" to JsonPrimitive(k), "color_mode" to JsonPrimitive("color_temp"), "rgb_color" to JsonNull, "hs_color" to JsonNull)))
                })
            }
            if (modes.any { it in COLOR_MODES }) {
                val hs = s.numbers("hs_color")?.takeIf { it.size == 2 }
                add(Option.Hue("Couleur", if (inColour) lightColor(s) else null, hs?.get(0), hs?.get(1)) { h, sat ->
                    val hh = ((h.roundToInt() % 360) + 360) % 360
                    val ss = sat.roundToInt().coerceIn(0, 100)
                    ServiceCall("light.turn_on", id, data("hs_color" to listOf(hh, ss)),
                        Aim("on", mapOf("hs_color" to JsonArray(listOf(JsonPrimitive(hh), JsonPrimitive(ss))), "color_mode" to JsonPrimitive("hs"), "rgb_color" to JsonNull, "color_temp_kelvin" to JsonNull)))
                })
            }
            val effects = s.strings("effect_list").take(MAX_CHOICES)
            if (effects.isNotEmpty()) add(Option.Choices("Ambiances", effects.map { e ->
                Choice(e, s.text("effect") == e, ServiceCall("light.turn_on", id, data("effect" to e), Aim("on", mapOf("effect" to JsonPrimitive(e)))))
            }, none = "aucun"))
        }
        "fan" -> buildList {
            add(Option.Toggle("En marche", on, ServiceCall(if (on) "fan.turn_off" else "fan.turn_on", id, aim = Aim(if (on) "off" else "on"))))
            val step = s.num("percentage_step")
            val pct = s.num("percentage")
            if (step != null && step >= 5) {
                val n = (100 / step).roundToInt().coerceIn(1, 10)
                add(Option.Choices("Vitesse", (1..n).map { i ->
                    val p = (i * step).roundToInt().coerceAtMost(100)
                    Choice("$i", pct?.roundToInt() == p, ServiceCall("fan.set_percentage", id, data("percentage" to p), Aim("on", mapOf("percentage" to JsonPrimitive(p)))))
                }, if (n <= 5) Layout.Inline else Layout.Page))
            } else if (pct != null || step != null) {
                add(Option.Slider("Vitesse", (pct ?: 0.0).toFloat(), 1f, 100f, 1f, "%") { v ->
                    val p = v.roundToInt().coerceIn(1, 100)
                    ServiceCall("fan.set_percentage", id, data("percentage" to p), Aim("on", mapOf("percentage" to JsonPrimitive(p))))
                })
            }
            val presets = s.strings("preset_modes").take(MAX_CHOICES)
            if (presets.isNotEmpty()) add(Option.Choices("Mode", presets.map { m ->
                Choice(m, s.text("preset_mode") == m, ServiceCall("fan.set_preset_mode", id, data("preset_mode" to m), Aim("on", mapOf("preset_mode" to JsonPrimitive(m)))))
            }))
            s.bool("oscillating")?.let { osc ->
                add(Option.Toggle("Oscillation", osc, ServiceCall("fan.oscillate", id, data("oscillating" to !osc), Aim(attributes = mapOf("oscillating" to JsonPrimitive(!osc))))))
            }
        }
        "cover" -> buildList {
            add(Option.Actions("Volet", listOf(
                Choice("Ouvrir", false, ServiceCall("cover.open_cover", id, aim = Aim("opening")), "mdi:arrow-up"),
                Choice("Stop", false, ServiceCall("cover.stop_cover", id), "mdi:stop"),
                Choice("Fermer", false, ServiceCall("cover.close_cover", id, aim = Aim("closing")), "mdi:arrow-down"),
            )))
            s.num("current_position")?.let { p ->
                add(Option.Slider("Position", p.toFloat().coerceIn(0f, 100f), 0f, 100f, 1f, "%") { v ->
                    val q = v.roundToInt().coerceIn(0, 100)
                    ServiceCall("cover.set_cover_position", id, data("position" to q), Aim(attributes = mapOf("current_position" to JsonPrimitive(q))))
                })
            }
        }
        "climate" -> buildList {
            val lo = (s.num("min_temp") ?: 7.0).toFloat()
            val hi = (s.num("max_temp") ?: 35.0).toFloat().coerceAtLeast(lo + 1)
            val step = (s.num("target_temp_step") ?: 0.5).toFloat().coerceIn(0.1f, 5f)
            s.num("temperature")?.let { t ->
                add(Option.Slider("Consigne", t.toFloat().coerceIn(lo, hi), lo, hi, step, "°") { v ->
                    val snapped = ((v.coerceIn(lo, hi) / step).roundToInt() * step * 100).roundToInt() / 100.0
                    ServiceCall("climate.set_temperature", id, data("temperature" to snapped), Aim(attributes = mapOf("temperature" to JsonPrimitive(snapped))))
                })
            }
            val modes = s.strings("hvac_modes").take(MAX_CHOICES)
            if (modes.isNotEmpty()) add(Option.Choices("Mode", modes.map { m ->
                Choice(HVAC[m] ?: m, s.state == m, ServiceCall("climate.set_hvac_mode", id, data("hvac_mode" to m), Aim(m)))
            }))
        }
        "media_player" -> buildList {
            val off = s.state == "off" || s.state == "standby"
            add(Option.Toggle("Allumé", !off, ServiceCall(if (off) "media_player.turn_on" else "media_player.turn_off", id, aim = Aim(if (off) "on" else "off"))))
            if (!off) add(Option.Actions("Lecture", listOf(
                Choice("Précédent", false, ServiceCall("media_player.media_previous_track", id), "mdi:skip-previous"),
                Choice("Lecture / pause", false, ServiceCall("media_player.media_play_pause", id), "mdi:play-pause"),
                Choice("Suivant", false, ServiceCall("media_player.media_next_track", id), "mdi:skip-next"),
            )))
            s.num("volume_level")?.let { v ->
                add(Option.Slider("Volume", (v * 100).toFloat().coerceIn(0f, 100f), 0f, 100f, 1f, "%") { x ->
                    val level = x.roundToInt().coerceIn(0, 100) / 100.0
                    ServiceCall("media_player.volume_set", id, data("volume_level" to level), Aim(attributes = mapOf("volume_level" to JsonPrimitive(level))))
                })
            }
            val kept = spec?.sources.orEmpty()
            val now = s.text("source")
            fun pick(src: String, shown: String, detail: String?) =
                Choice(shown, now == src, ServiceCall("media_player.select_source", id, data("source" to src), Aim(attributes = mapOf("source" to JsonPrimitive(src)))), detail = detail)
            if (kept.isNotEmpty()) {
                // The sources kept on the tile, under their names: the only ones offered.
                add(Option.Choices("Source", kept.map { (src, shown) -> pick(src, shown, src.takeIf { it != shown }) }, Layout.Big, "aucune"))
            } else {
                val sources = s.strings("source_list").take(MAX_CHOICES)
                if (sources.isNotEmpty()) add(Option.Choices("Source", sources.map { pick(it, it, null) }, none = "aucune"))
            }
        }
        "vacuum" -> buildList {
            add(Option.Actions("Aspirateur", listOf(
                Choice("Démarrer", false, ServiceCall("vacuum.start", id, aim = Aim("cleaning")), "mdi:play"),
                Choice("Pause", false, ServiceCall("vacuum.pause", id, aim = Aim("paused")), "mdi:pause"),
                Choice("À la base", false, ServiceCall("vacuum.return_to_base", id, aim = Aim("returning")), "mdi:home-import-outline"),
                Choice("Où es-tu ?", false, ServiceCall("vacuum.locate", id), "mdi:map-marker"),
            )))
            cleaningMode(s, others)?.let(::add)
        }
        "switch", "input_boolean" -> listOf(Option.Toggle("Activé", on, ServiceCall("${s.domain}.toggle", id, aim = Aim(if (on) "off" else "on"))))
        "button" -> listOf(Option.Actions("Bouton", listOf(Choice("Appuyer", false, ServiceCall("button.press", id), "mdi:gesture-tap-button"))))
        "input_number", "number" -> {
            val lo = (s.num("min") ?: 0.0).coerceIn(-1e9, 1e9).toFloat()
            val hi = (s.num("max") ?: 100.0).coerceIn(-1e9, 1e9).toFloat().coerceAtLeast(lo + 1)
            val step = (s.num("step") ?: 1.0).toFloat().coerceIn(0.01f, (hi - lo).coerceAtLeast(0.01f))
            val now = (s.state.toDoubleOrNull()?.takeIf { it.isFinite() } ?: lo.toDouble()).toFloat().coerceIn(lo, hi)
            listOf(Option.Slider("Réglage", now, lo, hi, step, s.unit ?: "") { raw ->
                val v = if (raw.isFinite()) raw else now
                val snapped = (((v.coerceIn(lo, hi) - lo) / step).roundToInt() * step + lo).toDouble().let { (it * 100).roundToInt() / 100.0 }
                ServiceCall("${s.domain}.set_value", id, data("value" to snapped), Aim(snapped.toString()))
            })
        }
        else -> emptyList()
    }
}

/**
 * A vacuum's cleaning mode (sweeping, mopping, both): Home Assistant keeps it in a `select`
 * of the same name, `select.<the vacuum's name>_cleaning_mode` (the Dreame integration).
 * Offered only when the device reads it; its words in French when they are known.
 */
private fun cleaningMode(s: EntityState, others: (String) -> EntityState?): Option? {
    val mode = others("select.${s.entityId.substringAfter('.')}_cleaning_mode") ?: return null
    if (mode.state in GONE) return null
    val options = mode.strings("options").take(MAX_CHOICES)
    if (options.isEmpty()) return null
    return Option.Choices("Nettoyage", options.map { o ->
        Choice(CLEANING[o] ?: o, mode.state == o, ServiceCall("select.select_option", mode.entityId, data("option" to o), Aim(o)))
    }, if (options.size <= 5) Layout.Inline else Layout.Page)
}

private val CLEANING = mapOf(
    "sweeping" to "Balayage",
    "mopping" to "Serpillère",
    "sweeping_and_mopping" to "Les deux",
    "mopping_after_sweeping" to "L'un puis l'autre",
)

/**
 * How many tiles per line when they share a whole screen ([width] × [height]):
 * the count whose boxes come closest to a tile's shape (a little wider than high).
 */
fun fillColumns(count: Int, width: Float, height: Float): Int {
    if (count <= 1) return 1
    val shape = 1.45f
    return (1..count).minBy { c ->
        val rows = (count + c - 1) / c
        val ratio = (width / c) / (height / rows)
        kotlin.math.abs(kotlin.math.ln(ratio / shape))
    }
}

private val POURCENT = Regex("""(\d{1,3}) ?%""")

/**
 * La jauge d'une tuile allumée (croquis 172, planche A) : la part que dit son détail (« 62 % », « vitesse 50 % ») ;
 * rien quand le détail ne donne pas de pourcentage.
 */
fun jaugeDe(detail: String): Float? = POURCENT.find(detail)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 0..100 }?.let { it / 100f }
