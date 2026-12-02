package work.igor.commun

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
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
    data class Choices(override val label: String, val choices: List<Choice>) : Option
    data class Colors(override val label: String, val colors: List<ColorChoice>) : Option
    data class Actions(override val label: String, val actions: List<Choice>) : Option
}

data class Choice(val label: String, val selected: Boolean, val call: ServiceCall, val icon: String? = null)
data class ColorChoice(val argb: Long, val call: ServiceCall)

private val GONE = setOf("unavailable", "unknown")
private val TOGGLED = setOf("light", "switch", "input_boolean", "fan")
private const val MAX_CHOICES = 40

/** A number only if it is one: « NaN » and « Infinity » are no numbers (rounding them would crash). */
private fun EntityState.num(k: String): Double? = (attributes[k] as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() }
private fun EntityState.text(k: String): String? = (attributes[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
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
fun tileLook(spec: TileSpec, s: EntityState?): TileLook {
    if (s == null) return TileLook(false, null, "introuvable", gone = true)
    if (s.state in GONE) return TileLook(false, null, "indisponible", gone = true)
    val look = if (spec.service != null) serviceLook(spec, s) else ownLook(s)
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

private fun ownLook(s: EntityState): TileLook = when (s.domain) {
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
        val on = s.state !in setOf("off", "standby")
        val title = s.text("media_title")?.let { t -> listOfNotNull(t, s.text("media_artist")).joinToString(" · ") }
        TileLook(on, null, when (s.state) {
            "playing" -> title ?: s.text("app_name") ?: s.text("source") ?: "en lecture"
            "paused" -> listOfNotNull("en pause", title).joinToString(" · ")
            "standby" -> "en veille"
            "off" -> "éteint"
            else -> s.text("app_name") ?: s.text("source") ?: "allumé"
        })
    }
    "vacuum" -> TileLook(s.state in setOf("cleaning", "returning", "paused"), null, words(s), alarm = s.state == "error")
    "scene" -> TileLook(false, null, "")
    "script" -> TileLook(s.state == "on", null, if (s.state == "on") "en cours…" else "")
    "lock" -> TileLook(s.state != "locked", null, mapOf("locked" to "verrouillée", "unlocked" to "déverrouillée", "jammed" to "bloquée", "open" to "ouverte")[s.state] ?: s.state, alarm = s.state == "jammed")
    "alarm_control_panel" -> TileLook(s.state != "disarmed", null, if (s.state == "disarmed") "désarmée" else "armée", alarm = s.state == "triggered")
    "sensor" -> TileLook(false, null, listOfNotNull(s.state, s.unit).joinToString(" "))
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
        "media_player" -> Tap.Call(ServiceCall("media_player.media_play_pause", id))
        "vacuum" -> Tap.Call(ServiceCall(if (s.state == "cleaning") "vacuum.pause" else "vacuum.start", id))
        else -> Tap.Options
    }
}

/** What an entity offers on a long press, as Home Assistant's own dialog, each with the call it makes. */
fun optionsFor(s: EntityState): List<Option> {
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
            if ("color_temp" in modes) {
                val lo = s.num("min_color_temp_kelvin") ?: 2000.0
                val hi = s.num("max_color_temp_kelvin") ?: 6500.0
                val whites = listOf("Chaud" to 2700, "Neutre" to 4000, "Jour" to 6500)
                    .map { (n, k) -> n to k.toDouble().coerceIn(lo, hi).roundToInt() }
                val now = s.num("color_temp_kelvin")?.roundToInt()
                add(Option.Choices("Blancs", whites.map { (n, k) ->
                    Choice(n, now == k, ServiceCall("light.turn_on", id, data("color_temp_kelvin" to k), Aim("on", mapOf("color_temp_kelvin" to JsonPrimitive(k), "rgb_color" to kotlinx.serialization.json.JsonNull, "hs_color" to kotlinx.serialization.json.JsonNull))))
                }))
            }
            if (modes.any { it in setOf("hs", "rgb", "xy", "rgbw", "rgbww") }) {
                add(Option.Colors("Couleurs", listOf(0, 30, 55, 120, 180, 220, 270, 320).map { h ->
                    ColorChoice(hsColor(h.toDouble(), 100.0), ServiceCall("light.turn_on", id, data("hs_color" to listOf(h, 100)),
                        Aim("on", mapOf("hs_color" to JsonArray(listOf(JsonPrimitive(h), JsonPrimitive(100))), "rgb_color" to kotlinx.serialization.json.JsonNull))))
                }))
            }
            val effects = s.strings("effect_list").take(MAX_CHOICES)
            if (effects.isNotEmpty()) add(Option.Choices("Effets", effects.map { e ->
                Choice(e, s.text("effect") == e, ServiceCall("light.turn_on", id, data("effect" to e), Aim("on", mapOf("effect" to JsonPrimitive(e)))))
            }))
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
                }))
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
            add(Option.Toggle("Allumé", !off, ServiceCall(if (off) "media_player.turn_on" else "media_player.turn_off", id)))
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
            val sources = s.strings("source_list").take(MAX_CHOICES)
            if (sources.isNotEmpty()) add(Option.Choices("Source", sources.map { src ->
                Choice(src, s.text("source") == src, ServiceCall("media_player.select_source", id, data("source" to src), Aim(attributes = mapOf("source" to JsonPrimitive(src)))))
            }))
        }
        "vacuum" -> listOf(Option.Actions("Aspirateur", listOf(
            Choice("Démarrer", false, ServiceCall("vacuum.start", id, aim = Aim("cleaning")), "mdi:play"),
            Choice("Pause", false, ServiceCall("vacuum.pause", id, aim = Aim("paused")), "mdi:pause"),
            Choice("À la base", false, ServiceCall("vacuum.return_to_base", id, aim = Aim("returning")), "mdi:home-import-outline"),
            Choice("Où es-tu ?", false, ServiceCall("vacuum.locate", id), "mdi:map-marker"),
        )))
        "switch", "input_boolean" -> listOf(Option.Toggle("Activé", on, ServiceCall("${s.domain}.toggle", id, aim = Aim(if (on) "off" else "on"))))
        else -> emptyList()
    }
}
