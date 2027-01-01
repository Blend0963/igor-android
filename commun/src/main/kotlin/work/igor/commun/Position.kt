package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A position, as the site keeps it (plan 5, `POST /position` and the event
 * `position`): degrees, metres, metres per second, degrees from north, and
 * `at` in milliseconds, in the site's time.
 */
data class Fix(
    val lat: Double,
    val lon: Double,
    val accuracy: Double,
    val speed: Double?,
    val bearing: Double?,
    val altitude: Double?,
    val at: Long,
)

/** A position another device sent (the phone), as the site relays it to this one (the car radio). */
data class RelayedFix(val from: String, val fix: Fix)

/** What became of something sent to the site. */
sealed interface Delivery {
    data object Done : Delivery
    /** 403: this device's role does not send it (the site's « Appareils » page decides). */
    data object NotAllowed : Delivery
    /** 429: sent too soon after the last one. */
    data object TooSoon : Delivery
    data class Failed(val reason: String) : Delivery
}

/**
 * The bounds of a position, the same as the site's (`parsePosition` in
 * `site/device-messages.ts`): lat −90..90, lon −180..180, accuracy
 * 0..100 000 m, speed 0..200 m/s, bearing 0..360°, altitude −1 000..20 000 m;
 * speed, bearing and altitude may be missing or null.
 */
object PositionWire {
    /** The site gives back the last position known if less than 10 minutes old. */
    const val MAX_AGE_MS = 10 * 60_000L
    /** A clock a little ahead is forgiven; a minute ahead is not a position. */
    const val FUTURE_MS = 60_000L
    const val MAX_SPEED = 200.0
    const val MAX_ACCURACY = 100_000.0
    const val MIN_ALTITUDE = -1_000.0
    const val MAX_ALTITUDE = 20_000.0
    /** The sender's name as the site gives it (60 characters at most there). */
    const val MAX_FROM = 64
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * The data of an event `position`, or null when anything in it is out of
     * bounds, not a number, or older than [MAX_AGE_MS] (`now` in the site's time).
     */
    fun parse(data: String, now: Long): RelayedFix? {
        val o = runCatching { json.parseToJsonElement(data) as? JsonObject }.getOrNull() ?: return null
        val r = read(o) ?: return null
        return r.takeIf { it.fix.at <= now + FUTURE_MS && now - it.fix.at <= MAX_AGE_MS }
    }

    /**
     * The same, bounds only (the stream reads it so; the age is judged by
     * whoever uses it, [RelayPolicy] on the car radio). The sender's name is
     * cleaned of control characters and cut, not refused: the site wrote it.
     */
    fun read(o: JsonObject): RelayedFix? {
        val from = (o["from"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            ?.filter { !it.isISOControl() }?.trim()?.take(MAX_FROM)?.takeIf { it.isNotEmpty() } ?: return null
        val lat = o.number("lat")?.takeIf { it in -90.0..90.0 } ?: return null
        val lon = o.number("lon")?.takeIf { it in -180.0..180.0 } ?: return null
        val accuracy = o.number("accuracy")?.takeIf { it in 0.0..MAX_ACCURACY } ?: return null
        val at = (o["at"] as? JsonPrimitive)?.takeIf { !it.isString }
            ?.let { p -> p.longOrNull ?: p.doubleOrNull?.takeIf { it.isFinite() }?.toLong() } ?: return null
        val speed = o.optional("speed") { it in 0.0..MAX_SPEED } ?: return null
        val bearing = o.optional("bearing") { it in 0.0..360.0 } ?: return null
        val altitude = o.optional("altitude") { it in MIN_ALTITUDE..MAX_ALTITUDE } ?: return null
        return RelayedFix(from, Fix(lat, lon, accuracy, speed.value, bearing.value?.let(::north), altitude.value, at))
    }

    /**
     * The body of `POST /position`, or null when the fix has no usable place.
     * Optional values Android gave out of bounds are left out, not sent.
     */
    fun body(fix: Fix): ByteArray? {
        if (!fix.lat.isFinite() || fix.lat !in -90.0..90.0) return null
        if (!fix.lon.isFinite() || fix.lon !in -180.0..180.0) return null
        if (!fix.accuracy.isFinite() || fix.accuracy !in 0.0..MAX_ACCURACY) return null
        if (fix.at <= 0) return null
        val m = linkedMapOf<String, JsonPrimitive>(
            "lat" to JsonPrimitive(fix.lat),
            "lon" to JsonPrimitive(fix.lon),
            "accuracy" to JsonPrimitive(fix.accuracy),
        )
        fix.speed?.takeIf { it.isFinite() && it in 0.0..MAX_SPEED }?.let { m["speed"] = JsonPrimitive(it) }
        fix.bearing?.takeIf { it.isFinite() && it in 0.0..360.0 }?.let { m["bearing"] = JsonPrimitive(north(it)) }
        fix.altitude?.takeIf { it.isFinite() && it in MIN_ALTITUDE..MAX_ALTITUDE }?.let { m["altitude"] = JsonPrimitive(it) }
        m["at"] = JsonPrimitive(fix.at)
        return JsonObject(m).toString().toByteArray()
    }

    private fun north(b: Double) = if (b >= 360.0) 0.0 else b

    private fun JsonObject.number(k: String): Double? =
        (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }

    /** Missing or null: Some(null). Present: Some(value) if valid, else null (the whole event is dropped). */
    private class Some(val value: Double?)
    private fun JsonObject.optional(k: String, ok: (Double) -> Boolean): Some? {
        val e = this[k] ?: return Some(null)
        if (e is kotlinx.serialization.json.JsonNull) return Some(null)
        return number(k)?.takeIf(ok)?.let(::Some)
    }
}

object Geo {
    private const val EARTH_M = 6_371_008.8

    /** Haversine: the distance on the ground, in metres. */
    fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dp = Math.toRadians(lat2 - lat1)
        val dl = Math.toRadians(lon2 - lon1)
        val h = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
        return 2 * EARTH_M * asin(min(1.0, sqrt(h)))
    }

    fun distanceM(a: Fix, b: Fix) = distanceM(a.lat, a.lon, b.lat, b.lon)
}

/**
 * When the phone sends its position (plan 5): moved more than 25 m, every
 * 30 s at most; still, every 10 minutes; never twice in 5 s (the site answers
 * 429 below that), even after a failure. A jump smaller than the fix's own
 * error is not a move: a coarse network fix wandering about is not a trip.
 */
class PositionPolicy(
    private val movedM: Double = 25.0,
    private val movingMs: Long = 30_000,
    private val stillMs: Long = 10 * 60_000L,
    private val floorMs: Long = 5_000,
    private val carMovingMs: Long = 6_000,
    private val carStillMs: Long = 20_000,
) {
    private var lastSent: Fix? = null
    private var lastSentAt: Long? = null
    private var lastAttemptAt: Long? = null

    /** [enVoiture] : dans la voiture, son autoradio allumé ; il s'en sert comme GPS et ne garde une position que 30 s. */
    fun shouldSend(fix: Fix, now: Long, enVoiture: Boolean = false): Boolean {
        lastAttemptAt?.let { if (now - it < floorMs) return false }
        val last = lastSent ?: return true
        val since = now - (lastSentAt ?: return true)
        val d = Geo.distanceM(last, fix)
        val moved = d > movedM && d > fix.accuracy
        return if (moved) since >= (if (enVoiture) carMovingMs else movingMs) else since >= (if (enVoiture) carStillMs else stillMs)
    }

    /** A request left (whatever its answer). */
    fun attempted(now: Long) { lastAttemptAt = now }

    /** The site took it. */
    fun sent(fix: Fix, now: Long) {
        lastSent = fix
        lastSentAt = now
        lastAttemptAt = now
    }

    companion object {
        /**
         * Whether `new` is a better idea of where the phone is than `old`
         * (GPS and network both speak): a minute newer always; never older;
         * otherwise only if about as precise.
         */
        fun better(old: Fix?, new: Fix): Boolean {
            if (old == null) return true
            val newer = new.at - old.at
            if (newer > 60_000) return true
            if (newer < 0) return false
            return new.accuracy <= old.accuracy + 10.0
        }
    }
}

/**
 * The car radio's side (plan 5): a relayed position is taken while less than
 * 15 s old, and only if the car's own GPS gave nothing in the last 10 s; the
 * test provider is let go after 30 s without a relayed position, or as soon
 * as the car's GPS comes back. Times in the site's time.
 */
class RelayPolicy(
    private val maxAgeMs: Long = 15_000,
    private val ownFreshMs: Long = 10_000,
    private val idleMs: Long = 30_000,
    private val futureMs: Long = 5_000,
) {
    fun ownGpsFresh(lastOwnFixAt: Long?, now: Long): Boolean = lastOwnFixAt != null && now - lastOwnFixAt < ownFreshMs

    fun accept(fix: Fix, now: Long, lastOwnFixAt: Long?): Boolean {
        val age = now - fix.at
        if (age > maxAgeMs || age < -futureMs) return false
        return !ownGpsFresh(lastOwnFixAt, now)
    }

    /** While relaying: whether to give the GPS back to Android. */
    fun release(now: Long, lastRelayedAt: Long?, lastOwnFixAt: Long?): Boolean =
        lastRelayedAt == null || now - lastRelayedAt > idleMs || ownGpsFresh(lastOwnFixAt, now)
}
