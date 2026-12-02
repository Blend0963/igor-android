package work.igor.telephone.position

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import work.igor.commun.Delivery
import work.igor.commun.Fix
import work.igor.commun.PositionPolicy
import work.igor.commun.SiteClient
import work.igor.telephone.Site
import work.igor.telephone.Store

/**
 * Sends where the phone is to the site (plan 5, `POST /position`), from
 * Android's own GPS and network (no Google services): moved more than 25 m,
 * every 30 s at most; still, every 10 minutes ([PositionPolicy]).
 *
 * Branchement (chantier A) :
 * - le service de connexion garde une instance, appelle [start] quand il
 *   démarre si `PositionPrefs(context).phonePosition` est vrai, et [stop]
 *   quand il s'arrête ou quand le réglage s'éteint (`PositionPrefs.listen`) ;
 * - [start] et [stop] se rappellent sans risque (idempotents), depuis le fil
 *   principal ; rappeler [start] après l'accord des autorisations ;
 * - [status] se montre dans les réglages (`PositionSettings(status = …)`) ;
 * - pour lire la position en arrière-plan, le service au premier plan doit
 *   déclarer `android:foregroundServiceType="location"` (avec
 *   `FOREGROUND_SERVICE_LOCATION`, Android 14) ou l'utilisateur accorder
 *   « Toujours autoriser » ([LocationAccess.background]).
 */
class PositionSender(
    context: Context,
    private val clientOf: (Context) -> SiteClient? = { Site.client(it) },
) {
    sealed interface Status {
        data object Off : Status
        data object NoPermission : Status
        data object NoProvider : Status
        /** Started, no position sent yet. */
        data object Waiting : Status
        data class Sent(val at: Long) : Status
        /** The site's « Appareils » page does not let this device's role send its position. */
        data object NotAllowed : Status
        data class Failed(val reason: String) : Status
    }

    private val app = context.applicationContext
    private val lm = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val _status = MutableStateFlow<Status>(Status.Off)
    val status: StateFlow<Status> = _status

    private var scope: CoroutineScope? = null
    private val policy = PositionPolicy()
    private var best: Fix? = null
    private var sending = false

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) = take(location)
        // Before Android 11 these were abstract: a listener without them crashes there.
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
        @Deprecated("Android 10 and before") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (scope != null) return
        if (!LocationAccess.any(app)) { _status.value = Status.NoPermission; return }
        val providers = buildList {
            // The GPS needs the fine position; the network does with the coarse one.
            if (LocationAccess.fine(app) && runCatching { lm.allProviders.contains(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) add(LocationManager.GPS_PROVIDER)
            if (runCatching { lm.allProviders.contains(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) add(LocationManager.NETWORK_PROVIDER)
        }
        if (providers.isEmpty()) { _status.value = Status.NoProvider; return }
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = s
        if (_status.value !is Status.Sent) _status.value = Status.Waiting
        try {
            for (p in providers) {
                lm.requestLocationUpdates(p, MIN_TIME_MS, 0f, listener, Looper.getMainLooper())
                lm.getLastKnownLocation(p)?.let(::take)
            }
        } catch (e: SecurityException) {
            stop()
            _status.value = Status.NoPermission
            return
        }
        // Still and without new fixes: the 10-minute sending still happens.
        s.launch { while (isActive) { delay(TICK_MS); best?.let(::offer) } }
    }

    fun stop() {
        runCatching { lm.removeUpdates(listener) }
        scope?.cancel()
        scope = null
        sending = false
        _status.value = Status.Off
    }

    private fun take(l: Location) {
        val fix = l.toFix(Store(app).clockOffset)
        if (PositionPolicy.better(best, fix)) best = fix
        best?.let(::offer)
    }

    /** Main thread only: one request at a time. */
    private fun offer(fix: Fix) {
        val s = scope ?: return
        if (sending) return
        val now = siteNow()
        // A position older than what the site keeps is not news.
        if (now - fix.at > STALE_MS) return
        if (!policy.shouldSend(fix, now)) return
        policy.attempted(now)
        sending = true
        s.launch {
            try {
                val client = clientOf(app) ?: run { _status.value = Status.Failed("Ce téléphone n'est pas appairé."); return@launch }
                val d = client.sendPosition(fix)
                Site.keep(app, client)
                when (d) {
                    Delivery.Done -> { policy.sent(fix, now); _status.value = Status.Sent(now) }
                    // Counted as sent: the site is not asked again before the next turn.
                    Delivery.NotAllowed -> { policy.sent(fix, now); _status.value = Status.NotAllowed }
                    Delivery.TooSoon -> {}
                    is Delivery.Failed -> _status.value = Status.Failed(d.reason)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _status.value = Status.Failed("Le site ne répond pas.")
            } finally {
                sending = false
            }
        }
    }

    private fun siteNow() = System.currentTimeMillis() + Store(app).clockOffset

    private companion object {
        const val MIN_TIME_MS = 30_000L
        const val TICK_MS = 60_000L
        const val STALE_MS = 10 * 60_000L
    }
}

/** Android's location as the site wants it; `offset`: the site's clock minus the phone's. */
internal fun Location.toFix(offset: Long) = Fix(
    lat = latitude,
    lon = longitude,
    accuracy = if (hasAccuracy()) accuracy.toDouble() else 1_000.0,
    speed = if (hasSpeed()) speed.toDouble() else null,
    bearing = if (hasBearing()) bearing.toDouble() else null,
    altitude = if (hasAltitude()) altitude else null,
    at = time + offset,
)

/** Whether Android marks this location as given by a position app (test provider). */
internal fun Location.mock(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) isMock else @Suppress("DEPRECATION") isFromMockProvider
