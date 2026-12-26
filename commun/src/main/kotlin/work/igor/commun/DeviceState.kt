package work.igor.commun

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.abs

/** What the site shows of a device on its « Appareils » page (plan 5, `POST /etat`); null: not known. */
data class DeviceState(
    val battery: Int?, val charging: Boolean?, val screenOn: Boolean?,
    /** The phone's announced capabilities (contrat téléphone-IA § 3); null: not told. */
    val capacites: List<Capability>? = null,
    /** The names of the triggers turned on (contrat § 4, as the site reads them); null: not told. */
    val declencheurs: List<Trigger>? = null,
    /** Le mode de sonnerie du téléphone (« Retrouver mon téléphone », champ `ringer`) ; null : non dit. */
    val ringer: ModeSonnerie? = null,
)

object DeviceStateWire {
    /** `{"battery?":0-100,"charging?":bool,"screen?":"on"|"off","ringer?":"normal"|"vibreur"|"silencieux"}`, or null when nothing is known. */
    fun body(s: DeviceState): ByteArray? {
        val m = linkedMapOf<String, JsonPrimitive>()
        s.battery?.takeIf { it in 0..100 }?.let { m["battery"] = JsonPrimitive(it) }
        s.charging?.let { m["charging"] = JsonPrimitive(it) }
        s.screenOn?.let { m["screen"] = JsonPrimitive(if (it) "on" else "off") }
        s.ringer?.let { m["ringer"] = JsonPrimitive(it.wire) }
        val more = linkedMapOf<String, kotlinx.serialization.json.JsonElement>()
        s.capacites?.let { c -> more["capacites"] = kotlinx.serialization.json.JsonArray(c.distinct().map { JsonPrimitive(it.wire) }) }
        s.declencheurs?.let { d -> more["declencheurs"] = kotlinx.serialization.json.JsonArray(d.distinct().map { JsonPrimitive(it.wire) }) }
        if (more.isNotEmpty()) return JsonObject(m + more).toString().toByteArray()
        return if (m.isEmpty()) null else JsonObject(m).toString().toByteArray()
    }
}

/**
 * When the state goes to the site: a notable change at once (plugged or
 * unplugged, screen on or off, 5 % of battery, falling under 15 %), any other
 * change at most every 5 minutes; never twice in 5 s.
 */
class StatePolicy(
    private val quietMs: Long = 5 * 60_000L,
    private val floorMs: Long = 5_000,
    private val step: Int = 5,
    private val low: Int = 15,
) {
    private var last: DeviceState? = null
    private var lastSentAt: Long? = null
    private var lastAttemptAt: Long? = null

    fun shouldSend(s: DeviceState, now: Long): Boolean {
        lastAttemptAt?.let { if (now - it < floorMs) return false }
        val l = last ?: return true
        if (s == l) return false
        if (notable(l, s)) return true
        return now - (lastSentAt ?: return true) >= quietMs
    }

    fun attempted(now: Long) { lastAttemptAt = now }

    fun sent(s: DeviceState, now: Long) {
        last = s
        lastSentAt = now
        lastAttemptAt = now
    }

    private fun notable(a: DeviceState, b: DeviceState): Boolean {
        if (a.charging != b.charging || a.screenOn != b.screenOn || a.ringer != b.ringer) return true
        if (a.capacites != b.capacites || a.declencheurs != b.declencheurs) return true
        val x = a.battery
        val y = b.battery
        if (x == null || y == null) return x != y
        return abs(x - y) >= step || (x > low) != (y > low)
    }
}
