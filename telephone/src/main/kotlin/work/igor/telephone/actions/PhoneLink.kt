package work.igor.telephone.actions

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import work.igor.commun.Capability
import work.igor.commun.Delivery
import work.igor.commun.HomePresence
import work.igor.commun.PhoneState
import work.igor.commun.Throttle
import work.igor.commun.Trigger
import work.igor.commun.TriggerGate
import work.igor.telephone.ConnectionListener
import work.igor.telephone.Site
import work.igor.telephone.Store
import work.igor.telephone.actions.Abilities.carAddress
import work.igor.telephone.actions.Abilities.homeSsid
import java.lang.ref.WeakReference

/**
 * Le téléphone branché sur la connexion permanente (enregistré par
 * [work.igor.telephone.ConnectionService.registerExtensions]) : les
 * déclencheurs allumés ([Triggers]) et, capacité « télécommande » allumée,
 * l'état de l'appel et de la musique pour l'autoradio ([PhoneStateReporter]).
 * Rien sur la tablette ni l'autoradio. Fil principal.
 */
@SuppressLint("StaticFieldLeak")
object PhoneLink : ConnectionListener {
    private var service: WeakReference<Context>? = null
    private var triggers: Triggers? = null
    private var reporter: PhoneStateReporter? = null

    override fun onStarted(service: Context) {
        this.service = WeakReference(service.applicationContext)
        refresh()
    }

    /** Les réglages relus (l'écran des capacités l'appelle) ; rien si la connexion ne tourne pas. */
    fun refresh() {
        val c = service?.get() ?: return
        val phone = Abilities.phone(c)
        val anyTrigger = phone && Trigger.entries.any { Abilities.triggerWanted(c, it) }
        if (anyTrigger) (triggers ?: Triggers(c).also { triggers = it }).restart() else { triggers?.stop(); triggers = null }
        val caps = Abilities.announced(c)
        if (Capability.Calls in caps || Capability.Remote in caps) CallWatcher.start(c) else CallWatcher.stop()
        if (Capability.Remote in caps) (reporter ?: PhoneStateReporter(c).also { reporter = it }).start() else { reporter?.stop(); reporter = null }
    }

    override fun onStopped(service: Context) {
        triggers?.stop(); triggers = null
        reporter?.stop(); reporter = null
        CallWatcher.stop()
        this.service = null
    }
}

/**
 * Les déclencheurs (contrat § 4, `POST /declencheur`), chacun allumé à part :
 * voiture (Bluetooth connecté à l'appareil choisi), chargeur, Wi-Fi de la
 * maison (son nom, que Android ne donne qu'avec l'accès à la position),
 * maison (déduit du Wi-Fi de la maison, départ après 5 minutes sans lui).
 * Envoyés au changement, 1 par 2 s et par nom au plus ([TriggerGate]).
 */
class Triggers(context: Context) {
    private val app = context.applicationContext
    private val gate = TriggerGate()
    private val home = HomePresence()
    private var scope: CoroutineScope? = null
    private val later = HashMap<Trigger, Job>()
    private var wifiHome = false
    private var callback: ConnectivityManager.NetworkCallback? = null

    private val receiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_POWER_CONNECTED -> offer(Trigger.Charger, true)
                Intent.ACTION_POWER_DISCONNECTED -> offer(Trigger.Charger, false)
                BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    @Suppress("DEPRECATION") val d = i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                    val want = app.carAddress
                    if (d != null && want != null && d.address.equals(want, ignoreCase = true)) offer(Trigger.Car, i.action == BluetoothDevice.ACTION_ACL_CONNECTED)
                }
            }
        }
    }

    fun restart() { stop(); start() }

    fun start() {
        if (scope != null) return
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = s
        val filter = IntentFilter().apply {
            if (Abilities.triggerWanted(app, Trigger.Charger)) { addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED) }
            if (Abilities.triggerWanted(app, Trigger.Car) && bluetoothAllowed()) { addAction(BluetoothDevice.ACTION_ACL_CONNECTED); addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED) }
        }
        // Des annonces du système seulement.
        if (filter.countActions() > 0) ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        if (Abilities.triggerWanted(app, Trigger.Charger)) charging()?.let { offer(Trigger.Charger, it) }
        if (Abilities.triggerWanted(app, Trigger.HomeWifi) || Abilities.triggerWanted(app, Trigger.Home)) {
            watchWifi()
            s.launch { while (isActive) { delay(60_000); wifiChanged(wifiHome) } }
        }
    }

    fun stop() {
        runCatching { app.unregisterReceiver(receiver) }
        callback?.let { cb -> runCatching { app.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(cb) } }
        callback = null
        scope?.cancel()
        scope = null
        later.clear()
    }

    private fun bluetoothAllowed() = Abilities.bluetoothPermission()?.let { Abilities.has(app, it) } ?: true

    private fun charging(): Boolean? = runCatching { app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        ?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)?.takeIf { it >= 0 }?.let { it != 0 }

    private fun watchWifi() {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        val cb = if (Build.VERSION.SDK_INT >= 31) object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
            override fun onCapabilitiesChanged(n: Network, caps: NetworkCapabilities) = post { wifiChanged(isHome((caps.transportInfo as? WifiInfo)?.ssid)) }
            override fun onLost(n: Network) = post { wifiChanged(false) }
        } else object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(n: Network, caps: NetworkCapabilities) = post { wifiChanged(isHome(currentSsid(app))) }
            override fun onLost(n: Network) = post { wifiChanged(false) }
        }
        callback = cb
        runCatching { cm.registerNetworkCallback(request, cb) }
        // Sans Wi-Fi au départ : la maison n'est pas là (le rappel ne dit rien).
        wifiChanged(false)
    }

    private fun post(block: () -> Unit) { scope?.launch { block() } }

    private fun isHome(ssid: String?): Boolean {
        val want = app.homeSsid ?: return false
        return ssid != null && ssid.trim('"') == want
    }

    private fun wifiChanged(onHome: Boolean) {
        wifiHome = onHome
        if (Abilities.triggerWanted(app, Trigger.HomeWifi)) offer(Trigger.HomeWifi, onHome)
        if (Abilities.triggerWanted(app, Trigger.Home)) offer(Trigger.Home, home.feed(onHome, System.currentTimeMillis()))
    }

    private fun offer(t: Trigger, active: Boolean) {
        val s = scope ?: return
        val now = System.currentTimeMillis()
        when (val v = gate.offer(t, active, now)) {
            TriggerGate.Verdict.Same -> {}
            is TriggerGate.Verdict.Later -> { later[t]?.cancel(); later[t] = s.launch { delay(v.ms); offer(t, active) } }
            TriggerGate.Verdict.Send -> {
                later.remove(t)?.cancel()
                gate.sent(t, active, now)
                s.launch(Dispatchers.IO) {
                    val c = Site.client(app) ?: return@launch
                    val d = runCatching { c.sendTrigger(t, active, now + Store(app).clockOffset) }.getOrNull()
                    Site.keep(app, c)
                    // Pas passé (réseau, 429) : redit au prochain changement ; le site garde le dernier reçu.
                    if (d != Delivery.Done && d != Delivery.NotAllowed) gate.sent(t, !active, now)
                }
            }
        }
    }

    companion object {
        /** Le Wi-Fi actuel, pour le choisir comme celui de la maison ; null si Android ne le donne pas (position). */
        @Suppress("DEPRECATION")
        fun currentSsid(ctx: Context): String? = runCatching {
            ctx.applicationContext.getSystemService(WifiManager::class.java).connectionInfo?.ssid
        }.getOrNull()?.trim('"')?.takeIf { it.isNotBlank() && it != "<unknown ssid>" && it != WifiManager.UNKNOWN_SSID.trim('"') }
    }
}

/**
 * L'appel et la musique, pour l'autoradio (contrat § 4, `POST /telephone`) :
 * à chaque changement d'appel ([CallWatcher]) et de musique (relue toutes
 * les 2 s), 1 par seconde au plus ; seulement capacité « télécommande » allumée.
 */
class PhoneStateReporter(context: Context) {
    private val app = context.applicationContext
    private var scope: CoroutineScope? = null
    private val throttle = Throttle(1_000)
    private var last: PhoneState? = null
    private var pending: Job? = null

    fun start() {
        if (scope != null) return
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = s
        s.launch { CallWatcher.call.collect { offer() } }
        s.launch { while (isActive) { delay(2_000); offer() } }
    }

    fun stop() {
        scope?.cancel()
        scope = null
        last = null
    }

    private fun read(): PhoneState {
        val media = if (Abilities.listenerGranted(app)) runCatching { MediaAbility.state(app) }.getOrNull() else null
        return PhoneState(CallWatcher.call.value, media ?: work.igor.commun.MediaInfo(null, null, null, false))
    }

    private fun offer() {
        val s = scope ?: return
        val state = read()
        if (state == last || pending?.isActive == true) return
        val wait = throttle.wait(System.currentTimeMillis())
        pending = s.launch {
            if (wait > 0) delay(wait)
            val now = read()
            if (now == last) return@launch
            throttle.sent(System.currentTimeMillis())
            val ok = kotlinx.coroutines.withContext(Dispatchers.IO) {
                val c = Site.client(app) ?: return@withContext false
                val d = runCatching { c.sendPhoneState(now) }.getOrNull()
                Site.keep(app, c)
                d == Delivery.Done
            }
            if (ok) last = now
        }
    }
}
