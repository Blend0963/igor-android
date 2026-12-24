package work.igor.telephone.position

import android.annotation.SuppressLint
import android.content.Context
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import work.igor.commun.RelayPolicy
import work.igor.commun.RelayedFix
import work.igor.telephone.Store
import work.igor.voiture.PositionVoiture
import work.igor.voiture.SourceGps
import work.igor.voiture.android.gps.PositionFictive
import work.igor.voiture.gps.DetailGps
import work.igor.voiture.gps.PosteGps
import work.igor.voiture.gps.RefusFictif

/**
 * Le relais GPS de l'autoradio (plan 5) : les positions du téléphone, relayées par le site, sont données à Android comme
 * son GPS, pour que toutes les applications de la voiture (la navigation…) les voient. Android ne le permet qu'à
 * l'application choisie dans les options pour les développeurs comme « application de position fictive » : d'ici là,
 * [status] le dit.
 *
 * Depuis le plan 7, le relais n'écrit plus lui-même : il donne ses positions au poste GPS de l'application
 * ([PositionFictive.poste]), seul écrivain de la position fictive, où l'arbitre choisit : le GPS USB d'abord, puis ce
 * relais, puis le GPS de l'autoradio. Ce que le relais décide n'a pas changé ([RelayCore]) :
 *
 * - une position relayée est prise si elle a moins de 15 s, et seulement si le GPS de la voiture n'a rien donné depuis
 *   10 s ([RelayPolicy]) ;
 * - toutes les 10 s : le fournisseur GPS est-il encore le nôtre (sinon remis) ; il est rendu après 30 s sans position
 *   relayée, ou dès que le GPS de la voiture revient ;
 * - le fournisseur du réseau n'est pas touché.
 *
 * Le GPS de la voiture est surveillé (ses positions, et ses satellites utilisés) ; tant que la position fictive est en
 * place, Android peut arrêter le vrai récepteur : son retour se voit surtout une fois la main rendue.
 *
 * Branché par [PositionLink] : démarré avec la connexion permanente si « Relais GPS » et le rôle `autoradio`, arrêté
 * sinon (idempotents, fil principal) ; chaque événement `position` du flux, lu et borné par `commun`
 * (`PositionWire.read`), arrive par [onRelayedPosition]. [status] se montre dans les réglages.
 */
class GpsRelay(context: Context) {
    sealed interface Status {
        data object Off : Status
        /** Allumé, pas de position relayée récente. */
        data object Waiting : Status
        data class Relaying(val from: String, val at: Long) : Status
        /** Le GPS de la voiture (le sien, ou un récepteur USB) a une position récente : il garde la main. */
        data object CarGps : Status
        /** Igor n'est pas l'« application de position fictive ». */
        data object NeedsMockApp : Status
        data class Refused(val reason: String) : Status
    }

    private val app = context.applicationContext
    private val lm = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val main = Handler(Looper.getMainLooper())
    private val core = RelayCore(PositionFictive.poste(app))
    val status: StateFlow<Status> = core.status

    private var running = false

    private val own = object : LocationListener {
        override fun onLocationChanged(location: Location) = core.ownFix(location.mock(), siteNow())
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
        @Deprecated("Android 10 et avant") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    private val satellites = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            var used = 0
            for (i in 0 until status.satelliteCount) if (status.usedInFix(i)) used++
            core.satellites(used, siteNow())
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            core.guard(siteNow(), System.currentTimeMillis())
            if (running) main.postDelayed(this, GUARD_MS)
        }
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (running) return
        running = true
        core.start(LocationAccess.mockAppChosen(app))
        // Surveiller le GPS de la voiture demande la position précise ; sans elle, le relais marche quand même.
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
        core.stop(System.currentTimeMillis())
    }

    /** Une position relayée par le site (déjà lue et bornée par `PositionWire.read`). Tout fil. */
    fun onRelayedPosition(relayed: RelayedFix) {
        main.post { core.take(relayed, siteNow(), System.currentTimeMillis()) }
    }

    private fun siteNow() = System.currentTimeMillis() + Store(app).clockOffset

    private companion object {
        const val GUARD_MS = 10_000L
    }
}

/**
 * Ce que le relais décide, sans Android : quand prendre une position relayée, quand rendre la main, quoi dire. Les
 * positions vont au poste GPS ; deux horloges : `site` (celle des positions du site, pour juger leur âge) et `local`
 * (celle de l'appareil, celle du poste). Un seul fil (le fil principal).
 */
internal class RelayCore(private val poste: PosteGps, private val policy: RelayPolicy = RelayPolicy()) {
    private val _status = MutableStateFlow<GpsRelay.Status>(GpsRelay.Status.Off)
    val status: StateFlow<GpsRelay.Status> = _status

    private var running = false
    private var lastRelayedAt: Long? = null
    private var lastOwnFixAt: Long? = null

    fun start(mockAppChosen: Boolean) {
        if (running) return
        running = true
        _status.value = if (mockAppChosen) GpsRelay.Status.Waiting else GpsRelay.Status.NeedsMockApp
    }

    fun stop(local: Long) {
        if (!running) return
        running = false
        poste.oublieRelais(local)
        lastRelayedAt = null
        _status.value = GpsRelay.Status.Off
    }

    /** Une position du fournisseur GPS d'Android : tant que la position fictive est en place, ce qui en porte la marque est à nous. */
    fun ownFix(mock: Boolean, site: Long) {
        if (!poste.tient || !mock) lastOwnFixAt = site
    }

    /** Les satellites utilisés par le vrai récepteur : quatre suffisent pour une position. */
    fun satellites(used: Int, site: Long) {
        if (used >= 4) lastOwnFixAt = site
    }

    fun take(r: RelayedFix, site: Long, local: Long) {
        if (!running) return
        if (!policy.accept(r.fix, site, lastOwnFixAt)) {
            if (policy.ownGpsFresh(lastOwnFixAt, site)) { poste.oublieRelais(local); _status.value = GpsRelay.Status.CarGps }
            return
        }
        val age = (site - r.fix.at).coerceAtLeast(0)
        val refus = poste.relais(
            PositionVoiture(SourceGps.Telephone, r.fix.lat, r.fix.lon, local, null, r.fix.speed),
            DetailGps(precision = r.fix.accuracy, vitesse = r.fix.speed, cap = r.fix.bearing, altitude = r.fix.altitude, ageMs = age),
            local,
        )
        when (refus) {
            RefusFictif.PasChoisie -> { _status.value = GpsRelay.Status.NeedsMockApp; return }
            is RefusFictif.Refusee -> { _status.value = GpsRelay.Status.Refused(refus.raison); return }
            RefusFictif.Disparu, null -> {}
        }
        lastRelayedAt = site
        when (poste.source) {
            SourceGps.Telephone -> _status.value = GpsRelay.Status.Relaying(r.from, r.fix.at)
            // Le récepteur USB a la main : c'est le GPS de la voiture.
            SourceGps.Usb -> _status.value = GpsRelay.Status.CarGps
            else -> {}
        }
    }

    /** Toutes les 10 s tant que le relais est allumé. */
    fun guard(site: Long, local: Long) {
        if (!running) return
        poste.veille(local)
        val own = policy.ownGpsFresh(lastOwnFixAt, site)
        if (poste.source != SourceGps.Telephone) {
            val s = _status.value
            if (own || poste.source == SourceGps.Usb) _status.value = GpsRelay.Status.CarGps
            else if (s == GpsRelay.Status.CarGps || s is GpsRelay.Status.Relaying) _status.value = GpsRelay.Status.Waiting
            return
        }
        if (policy.release(site, lastRelayedAt, lastOwnFixAt)) {
            poste.oublieRelais(local)
            _status.value = if (own) GpsRelay.Status.CarGps else GpsRelay.Status.Waiting
        }
    }
}
