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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import work.igor.commun.Delivery
import work.igor.commun.Fix
import work.igor.commun.PositionPolicy
import work.igor.commun.SiteClient
import work.igor.telephone.Site
import work.igor.telephone.Store
import work.igor.telephone.actions.CarLink
import work.igor.telephone.socle.MonteeLink

/**
 * Sends where the phone is to the site (plan 5, `POST /position`), from
 * Android's own GPS and network (no Google services): moved more than 25 m,
 * every 30 s at most; still, every 10 minutes ([PositionPolicy]). In the car
 * with its radio on, every 6 s: the radio uses it as its GPS.
 *
 * Branché par [PositionLink] (connexion permanente) : [start] et [stop]
 * idempotents, fil principal ; [status] se montre dans les réglages. En
 * arrière-plan, le service de connexion prend le type `location` quand
 * l'autorisation est accordée (Android 14 et plus).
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
    /** Dans la voiture, l'autoradio en ligne : il roule avec cette position. */
    private var enVoiture = false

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
            ecoute(providers)
            for (p in providers) lm.getLastKnownLocation(p)?.let(::take)
        } catch (e: SecurityException) {
            stop()
            _status.value = Status.NoPermission
            return
        }
        // Still and without new fixes: the 10-minute sending still happens.
        s.launch { while (isActive) { delay(TICK_MS); best?.let(::offer) } }
        // Le GPS n'est lu plus souvent que dans la voiture, son autoradio allumé.
        s.launch {
            combine(CarLink.connected, MonteeLink.enVoiture, MonteeLink.autoradioEnDirect) { lien, socle, radio -> radio && (lien || socle) }
                .distinctUntilChanged().collect { v ->
                    if (v == enVoiture) return@collect
                    enVoiture = v
                    try { lm.removeUpdates(listener); ecoute(providers) } catch (e: SecurityException) { stop(); _status.value = Status.NoPermission }
                }
        }
    }

    @SuppressLint("MissingPermission")
    private fun ecoute(providers: List<String>) {
        for (p in providers) lm.requestLocationUpdates(p, if (enVoiture) CAR_TIME_MS else MIN_TIME_MS, 0f, listener, Looper.getMainLooper())
    }

    fun stop() {
        runCatching { lm.removeUpdates(listener) }
        scope?.cancel()
        scope = null
        sending = false
        enVoiture = false
        _status.value = Status.Off
    }

    private fun take(l: Location) {
        // Une position donnée par une application de position (le relais GPS lui-même) n'est pas la nôtre.
        if (l.mock()) return
        // La météo d'« ici » (widgets, écran Météo) : arrondie au centième, gardée 6 h.
        work.igor.telephone.meteo.DernierePosition.garde(app, l)
        // Les transports favoris du widget (croquis 161) : la position exacte, en mémoire seulement.
        runCatching { work.igor.telephone.widgets.ProchesFavoris.position(app, l) }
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
        if (!policy.shouldSend(fix, now, enVoiture)) return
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
        const val CAR_TIME_MS = 2_000L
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
