package work.igor.telephone.position

import android.annotation.SuppressLint
import android.content.Context
import android.location.Criteria
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import work.igor.commun.Fix
import work.igor.commun.RelayPolicy
import work.igor.commun.RelayedFix
import work.igor.telephone.Store

/**
 * The car radio's GPS relay (plan 5): the phone's positions, relayed by the
 * site, are given to Android as its GPS — a test provider, as `obd2mqtt` does
 * for its USB receiver — so every application of the car (navigation…) sees
 * them. Android allows it only to the application chosen in the developer
 * options as « application de position fictive »: until then [status] says so.
 *
 * - a relayed position is taken while less than 15 s old, and only if the
 *   car's own GPS gave nothing in the last 10 s ([RelayPolicy]);
 * - every 10 s: the GPS provider still ours (else put back), and let go after
 *   30 s without a relayed position or as soon as the car's GPS comes back;
 * - the network provider is left alone.
 *
 * The car's own GPS is watched (its fixes, and its satellites used in a fix);
 * while the relay holds the GPS provider, Android may stop the real receiver,
 * so its return is mostly seen once the relay has let go.
 *
 * Branchement (chantier A) :
 * - le service de connexion garde une instance ; [start] quand il démarre si
 *   `PositionPrefs(context).gpsRelay` est vrai, [stop] quand il s'arrête ou
 *   quand le réglage s'éteint (idempotents, fil principal) ;
 * - chaque événement `position` du flux : `PositionWire.parse(data, now)`
 *   (`now` à l'heure du site : `System.currentTimeMillis() + Store.clockOffset`),
 *   puis [onRelayedPosition] avec le résultat non nul (n'importe quel fil) ;
 * - [status] se montre dans les réglages (`RelaySettings(status = …)`).
 */
class GpsRelay(context: Context) {
    sealed interface Status {
        data object Off : Status
        /** On, no recent relayed position. */
        data object Waiting : Status
        data class Relaying(val from: String, val at: Long) : Status
        /** The car's own GPS has a recent fix: it keeps the hand. */
        data object CarGps : Status
        /** Igor is not the « application de position fictive ». */
        data object NeedsMockApp : Status
        data class Refused(val reason: String) : Status
    }

    private val app = context.applicationContext
    private val lm = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val main = Handler(Looper.getMainLooper())
    private val policy = RelayPolicy()
    private val _status = MutableStateFlow<Status>(Status.Off)
    val status: StateFlow<Status> = _status

    private var running = false
    /** The test provider is in place. */
    private var active = false
    private var lastRelayedAt: Long? = null
    private var lastOwnFixAt: Long? = null

    private val own = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            // While the relay holds the provider, what comes is ours (marked as such); a real fix is not.
            if (!active || !location.mock()) lastOwnFixAt = siteNow()
        }
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
        @Deprecated("Android 10 and before") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    private val satellites = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            var used = 0
            for (i in 0 until status.satelliteCount) if (status.usedInFix(i)) used++
            if (used >= 4) lastOwnFixAt = siteNow()
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            guard()
            if (running) main.postDelayed(this, GUARD_MS)
        }
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (running) return
        running = true
        _status.value = if (LocationAccess.mockAppChosen(app)) Status.Waiting else Status.NeedsMockApp
        // Watching the car's own GPS needs the fine position; without it, the relay still works.
        if (LocationAccess.fine(app)) {
            runCatching { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 0f, own, Looper.getMainLooper()) }
            runCatching { lm.registerGnssStatusCallback(satellites, main) }
        }
        main.postDelayed(tick, GUARD_MS)
    }

    fun stop() {
        if (!running) return
        running = false
        main.removeCallbacks(tick)
        runCatching { lm.removeUpdates(own) }
        runCatching { lm.unregisterGnssStatusCallback(satellites) }
        release()
        lastRelayedAt = null
        _status.value = Status.Off
    }

    /** A position relayed by the site (already read by `PositionWire.parse`). Any thread. */
    fun onRelayedPosition(relayed: RelayedFix) {
        main.post { take(relayed) }
    }

    private fun take(r: RelayedFix) {
        if (!running) return
        val now = siteNow()
        if (!policy.accept(r.fix, now, lastOwnFixAt)) {
            if (policy.ownGpsFresh(lastOwnFixAt, now)) { release(); _status.value = Status.CarGps }
            return
        }
        if (!active && !install()) return
        lastRelayedAt = now
        publish(r.fix, now)
        if (active) _status.value = Status.Relaying(r.from, r.fix.at)
    }

    /** Every 10 s while on. */
    private fun guard() {
        if (!running) return
        val now = siteNow()
        if (!active) {
            if (policy.ownGpsFresh(lastOwnFixAt, now)) _status.value = Status.CarGps
            else if (_status.value == Status.CarGps) _status.value = Status.Waiting
            return
        }
        if (policy.release(now, lastRelayedAt, lastOwnFixAt)) {
            release()
            _status.value = if (policy.ownGpsFresh(lastOwnFixAt, now)) Status.CarGps else Status.Waiting
            return
        }
        if (!stillOurs()) {
            // Another application, a reset of the provider: put back.
            active = false
            install()
        }
    }

    @SuppressLint("MissingPermission")
    private fun stillOurs(): Boolean = runCatching {
        lm.isProviderEnabled(LocationManager.GPS_PROVIDER) &&
            lm.getLastKnownLocation(LocationManager.GPS_PROVIDER).let { it == null || it.mock() }
    }.getOrDefault(true)

    /** The GPS provider replaced by ours; false (and the status says why) when Android refuses. */
    // Before Android 12 the values are Criteria's (the same numbers): lint reads them as the new ones.
    @SuppressLint("WrongConstant")
    private fun install(): Boolean {
        val p = LocationManager.GPS_PROVIDER
        return try {
            runCatching { lm.removeTestProvider(p) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                lm.addTestProvider(p, false, false, false, false, true, true, true,
                    ProviderProperties.POWER_USAGE_LOW, ProviderProperties.ACCURACY_FINE)
            } else {
                @Suppress("DEPRECATION")
                lm.addTestProvider(p, false, false, false, false, true, true, true, Criteria.POWER_LOW, Criteria.ACCURACY_FINE)
            }
            lm.setTestProviderEnabled(p, true)
            active = true
            true
        } catch (e: SecurityException) {
            active = false
            _status.value = Status.NeedsMockApp
            false
        } catch (e: IllegalArgumentException) {
            active = false
            _status.value = Status.Refused("Position fictive refusée par Android : ${e.message ?: "sans raison"}")
            false
        }
    }

    private fun publish(fix: Fix, now: Long) {
        val age = (now - fix.at).coerceAtLeast(0)
        val l = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = fix.lat
            longitude = fix.lon
            accuracy = fix.accuracy.toFloat()
            // The time it was taken on the phone, on this device's clocks.
            time = System.currentTimeMillis() - age
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - age * 1_000_000
            fix.altitude?.let { altitude = it }
            fix.speed?.let { speed = it.toFloat() }
            fix.bearing?.let { bearing = it.toFloat() }
        }
        try {
            lm.setTestProviderLocation(LocationManager.GPS_PROVIDER, l)
        } catch (e: SecurityException) {
            active = false
            _status.value = Status.NeedsMockApp
        } catch (e: IllegalArgumentException) {
            // The provider vanished meanwhile: put back at the next turn.
            active = false
        }
    }

    /** The GPS given back to Android (its real receiver). */
    private fun release() {
        if (!active) return
        runCatching { lm.removeTestProvider(LocationManager.GPS_PROVIDER) }
        active = false
    }

    private fun siteNow() = System.currentTimeMillis() + Store(app).clockOffset

    private companion object {
        const val GUARD_MS = 10_000L
    }
}
