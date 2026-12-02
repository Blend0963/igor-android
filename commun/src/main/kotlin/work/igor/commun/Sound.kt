package work.igor.commun

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.roundToInt

/*
 * custom:igor-sound-card, « Son du salon »: the television's volume, the
 * Bluetooth switch, its two buttons and the device connected. Every entity is
 * optional; one of the wrong kind falls back to its default.
 */

data class SoundCard(
    val title: String,
    val volume: String,
    val bluetooth: String,
    val pair: String,
    val disconnect: String,
    val device: String,
) : Card

internal fun readSound(o: JsonObject): SoundCard {
    fun pick(k: String, domain: String, default: String): String =
        (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?.takeIf { ENTITY.matches(it) && it.substringBefore('.') == domain } ?: default
    return SoundCard(
        title = (o["title"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }?.take(200) ?: "Son du salon",
        volume = pick("volume", "input_number", "input_number.volume_tele"),
        bluetooth = pick("bluetooth", "input_boolean", "input_boolean.bluetooth"),
        pair = pick("pair", "input_button", "input_button.bluetooth_appairer"),
        disconnect = pick("disconnect", "input_button", "input_button.bluetooth_deconnecter"),
        device = pick("device", "input_text", "input_text.bluetooth_appareil"),
    )
}

/** A control's entity: not in the house (hidden), not answering (greyed), or ready. */
enum class Presence { Absent, Gone, Ready }

data class SoundLook(
    /** The volume's slider (bounds, step and call from the input_number); null when absent or not answering. */
    val volume: Option.Slider?,
    val volumePresence: Presence,
    val bluetoothPresence: Presence,
    val bluetoothOn: Boolean,
    /** Null: no call (absent or not answering). */
    val bluetoothCall: ServiceCall?,
    val pairPresence: Presence,
    val pairCall: ServiceCall?,
    val disconnectPresence: Presence,
    val disconnectCall: ServiceCall?,
    /** « Connecté : … » or « Aucun appareil ». */
    val device: String,
)

private val SOUND_GONE = setOf("unavailable", "unknown")

private fun presence(s: EntityState?, unknownAnswers: Boolean = false): Presence = when {
    s == null -> Presence.Absent
    s.state == "unavailable" || (!unknownAnswers && s.state == "unknown") -> Presence.Gone
    else -> Presence.Ready
}

fun soundLook(c: SoundCard, states: Map<String, EntityState>): SoundLook {
    val v = states[c.volume]
    val bt = states[c.bluetooth]
    val btPresence = presence(bt)
    // A button's state is when it was last pressed: « unknown » until the first press, still pressable.
    val pair = presence(states[c.pair], unknownAnswers = true)
    val disconnect = presence(states[c.disconnect], unknownAnswers = true)
    val btOn = bt?.state == "on"
    return SoundLook(
        // The same slider as an input_number's options: bounds held to ±1e9, NaN and infinities refused.
        volume = v?.let { optionsFor(it).filterIsInstance<Option.Slider>().firstOrNull() },
        volumePresence = presence(v),
        bluetoothPresence = btPresence,
        bluetoothOn = btOn,
        bluetoothCall = if (btPresence == Presence.Ready) ServiceCall("input_boolean.toggle", c.bluetooth, aim = Aim(if (btOn) "off" else "on")) else null,
        pairPresence = pair,
        pairCall = if (pair == Presence.Ready) ServiceCall("input_button.press", c.pair) else null,
        disconnectPresence = disconnect,
        disconnectCall = if (disconnect == Presence.Ready) ServiceCall("input_button.press", c.disconnect) else null,
        device = soundDevice(states[c.device]),
    )
}

fun soundDevice(s: EntityState?): String {
    val name = s?.state?.trim()?.takeIf { it.isNotEmpty() && it !in SOUND_GONE } ?: return "Aucun appareil"
    return "Connecté : ${name.take(80)}"
}

/** « 30 % », « 2,5 dB », « 12 »: what the slider shows while it moves. */
fun soundVolumeText(o: Option.Slider, value: Float): String {
    val v = if (value.isFinite()) value.coerceIn(o.min, o.max) else o.value
    val n = if (o.step < 1f) ((v * 10).roundToInt() / 10.0).toString().replace('.', ',').removeSuffix(",0") else v.roundToInt().toString()
    return "$n ${o.unit}".trim()
}
