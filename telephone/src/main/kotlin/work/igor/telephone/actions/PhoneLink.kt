package work.igor.telephone.actions

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import work.igor.commun.CarReport
import work.igor.commun.Capability
import work.igor.commun.Delivery
import work.igor.commun.HomePresence
import work.igor.commun.PhoneState
import work.igor.commun.Throttle
import work.igor.commun.Trigger
import work.igor.commun.TriggerGate
import work.igor.commun.voiture.LienVoiture
import work.igor.telephone.ConnectionListener
import work.igor.telephone.Site
import work.igor.telephone.Store
import work.igor.telephone.actions.Abilities.carAddress
import work.igor.telephone.actions.Abilities.homeSsid
import java.lang.ref.WeakReference

/**
 * Le téléphone branché sur la connexion permanente (enregistré par
 * [work.igor.telephone.ConnectionService.registerExtensions]) : les
 * déclencheurs allumés ([Triggers]) et l'état du téléphone pour l'autoradio
 * ([PhoneStateReporter]), dans la voiture seulement. L'appareil de la voiture
 * choisi suffit à dire « le téléphone est là » ; l'appel, la musique et les
 * messages demandent en plus la capacité « télécommande ».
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
        val voiture = phone && c.carAddress != null
        val anyTrigger = voiture || phone && Trigger.entries.any { Abilities.triggerWanted(c, it) }
        if (anyTrigger) (triggers ?: Triggers(c).also { triggers = it }).restart() else { triggers?.let { it.retireVoiture(); it.stop() }; triggers = null }
        val caps = Abilities.announced(c)
        if (Capability.Calls in caps || Capability.Remote in caps) CallWatcher.start(c) else CallWatcher.stop()
        if (voiture || Capability.Remote in caps) (reporter ?: PhoneStateReporter(c).also { reporter = it }).start() else { reporter?.stop(); reporter = null }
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
    private val lien = LienVoiture()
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
                    if (d != null && want != null && d.address.equals(want, ignoreCase = true)) {
                        val on = i.action == BluetoothDevice.ACTION_ACL_CONNECTED
                        auto(lien.annonce(on, CarLink.lecture(app)))
                    }
                }
            }
        }
    }

    fun restart() { stop(); start() }

    private fun auto(dans: Boolean) { CarLink.set(dans); if (annonce()) { if (dans) ditVoiture = true; offer(Trigger.Car, dans) } }

    /** Le site a pu apprendre « dans la voiture » : à défaire si l'appareil ou le déclencheur est retiré en route. */
    @Volatile private var ditVoiture = false
    fun retireVoiture() {
        if (!ditVoiture) return
        ditVoiture = false
        gate.sent(Trigger.Car, false, System.currentTimeMillis())
        CoroutineScope(Dispatchers.IO).launch {
            for (n in 1..3) {
                delay(DEUX_SECONDES)
                // Rallumé entre-temps : c'est lui qui a raison.
                if (ditVoiture) return@launch
                val c = Site.client(app) ?: return@launch
                val d = runCatching { c.sendTrigger(Trigger.Car, false, System.currentTimeMillis() + Store(app).clockOffset) }.getOrNull()
                Site.keep(app, c)
                if (d == Delivery.Done || d == Delivery.NotAllowed) return@launch
            }
        }
    }

    /** La voiture se suit dès que son appareil est choisi ; elle ne se dit au site que si le déclencheur est allumé. */
    private fun suivie() = app.carAddress != null && bluetoothAllowed()
    private fun annonce() = Abilities.triggerWanted(app, Trigger.Car)

    fun start() {
        if (scope != null) return
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = s
        val filter = IntentFilter().apply {
            if (Abilities.triggerWanted(app, Trigger.Charger)) { addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED) }
            if (suivie()) { addAction(BluetoothDevice.ACTION_ACL_CONNECTED); addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED) }
        }
        // Des annonces du système seulement.
        if (filter.countActions() > 0) ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        if (Abilities.triggerWanted(app, Trigger.Charger)) charging()?.let { offer(Trigger.Charger, it) }
        if (!suivie() || !annonce()) retireVoiture()
        if (suivie()) {
            // Déjà relié au démarrage (application relancée en route) : le site l'apprend tout de suite, puis toutes les
            // 4 min tant que le Bluetooth tient (il oublie la voiture après 10 min sans nouvelles). Le socle ne compte pas.
            auto(lien.commence(CarLink.lecture(app)))
            s.launch {
                while (isActive) {
                    delay(10_000)
                    // Une annonce manquée ou en retard (téléphone ou autoradio redémarré) se rattrape ici.
                    val dans = lien.relit(CarLink.lecture(app))
                    if (dans != CarLink.connected.value) { auto(dans); continue }
                    if (!dans || !annonce()) continue
                    // Un envoi raté laisse « éteint » dans la porte : offer le redit ; sinon le rappel.
                    if (gate.rappel(Trigger.Car, System.currentTimeMillis())) envoie(Trigger.Car, true) else offer(Trigger.Car, true)
                }
            }
        }
        if (Abilities.triggerWanted(app, Trigger.HomeWifi) || Abilities.triggerWanted(app, Trigger.Home)) {
            watchWifi()
            s.launch { while (isActive) { delay(60_000); wifiChanged(wifiHome) } }
        }
    }

    fun stop() {
        CarLink.set(false)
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
            // Revenu à ce que le site sait déjà : l'envoi contraire qui attendait n'a plus lieu d'être.
            TriggerGate.Verdict.Same -> later.remove(t)?.cancel()
            is TriggerGate.Verdict.Later -> { later[t]?.cancel(); later[t] = s.launch { delay(v.ms); offer(t, active) } }
            TriggerGate.Verdict.Send -> { later.remove(t)?.cancel(); envoie(t, active) }
        }
    }

    private fun envoie(t: Trigger, active: Boolean) {
        val s = scope ?: return
        val now = System.currentTimeMillis()
        gate.sent(t, active, now)
        s.launch(Dispatchers.IO) {
            val c = Site.client(app) ?: return@launch
            val d = runCatching { c.sendTrigger(t, active, now + Store(app).clockOffset) }.getOrNull()
            Site.keep(app, c)
            // Pas passé (réseau, 429) : redit au prochain changement ; le site garde le dernier reçu.
            if (d != Delivery.Done && d != Delivery.NotAllowed) gate.sent(t, !active, now)
        }
    }

    companion object {
        /** Un envoi par 2 s et par nom, au site. */
        private const val DEUX_SECONDES = 2_100L

        /** Le Wi-Fi actuel, pour le choisir comme celui de la maison ; null si Android ne le donne pas (position). */
        @Suppress("DEPRECATION")
        fun currentSsid(ctx: Context): String? = runCatching {
            ctx.applicationContext.getSystemService(WifiManager::class.java).connectionInfo?.ssid
        }.getOrNull()?.trim('"')?.takeIf { it.isNotBlank() && it != "<unknown ssid>" && it != WifiManager.UNKNOWN_SSID.trim('"') }
    }
}

/**
 * Le téléphone est-il dans la voiture ? Le Bluetooth connecté à l'appareil
 * de la voiture choisi, que le déclencheur « voiture » soit allumé ou non ;
 * sans appareil choisi, jamais.
 */
@SuppressLint("MissingPermission")
object CarLink {
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    /**
     * Hors de la voiture, les identifiants donnés à l'autoradio ne valent plus rien : la table des messages se vide
     * (une réponse ou un « lu » arrivé ensuite trouve `introuvable`, et le garde le refuse déjà).
     */
    fun set(on: Boolean) {
        if (!on) { MessagesVoiture.table.oublie(); MessagesVoiture.change() }
        _connected.value = on
    }

    /**
     * Déjà connecté au démarrage (l'annonce de connexion est passée avant) :
     * `BluetoothDevice.isConnected`, caché mais présent depuis Android 4.4 ; null si Android le refuse ([LienVoiture]).
     */
    fun lecture(ctx: Context): Boolean? = runCatching {
        val want = ctx.carAddress ?: return false
        val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter ?: return false
        if (!adapter.isEnabled) return false
        val d = adapter.bondedDevices?.firstOrNull { it.address.equals(want, ignoreCase = true) } ?: return false
        d.javaClass.getMethod("isConnected").invoke(d) as? Boolean
    }.getOrNull()
}

/**
 * Le téléphone, pour l'autoradio (contrat § 4, `POST /telephone`) : sa
 * présence, et l'appel, la musique et les messages si la capacité
 * « télécommande » est allumée. Seulement pendant que le téléphone est
 * dans la voiture ([CarLink]) ; à la sortie, une fois un état vide
 * ([CarReport]). À chaque changement d'appel ([CallWatcher]), de musique
 * (relue toutes les 2 s) et de messages ([MessagesVoiture]), 1 par seconde au plus.
 */
class PhoneStateReporter(context: Context) {
    private val app = context.applicationContext
    private var scope: CoroutineScope? = null
    private val throttle = Throttle(1_000)
    private var last: PhoneState? = null
    /** Un état autre que vide est parti, ou est en train de partir : il restera à le défaire. */
    private var parti = false
    /** Un envoi à la fois : l'état vide ne passe jamais devant celui qu'il défait. */
    private val envois = Mutex()
    /** Quand le dernier état est vraiment parti (horloge monotone) ; null : jamais. */
    private var lastAt: Long? = null
    private var pending: Job? = null

    fun start() {
        if (scope != null) return
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = s
        actif = this
        s.launch { CallWatcher.call.collect { offer() } }
        s.launch { CarLink.connected.collect { offer() } }
        // Une notification gardée, lue ou retirée : les messages pour l'autoradio ont peut-être changé.
        s.launch { MessagesVoiture.version.collect { offer() } }
        s.launch { while (isActive) { delay(2_000); offer() } }
    }

    fun stop() {
        scope?.cancel()
        scope = null
        // Les identifiants donnés à l'autoradio s'oublient avec le rapport.
        MessagesVoiture.table.oublie()
        // L'autoradio ne garde rien du téléphone : une fois l'état vide, si quelque chose était parti.
        val aDefaire = parti
        parti = false
        last = null
        lastAt = null
        if (actif === this) actif = null
        if (aDefaire) CoroutineScope(Dispatchers.IO).launch {
            delay(throttle.wait(System.currentTimeMillis()))
            for (n in 1..3) {
                // Un autre rapport a repris dans la voiture : son état est le bon.
                if (actif != null && CarLink.connected.value) return@launch
                if (send(CarReport.EMPTY)) return@launch
                delay(1_100)
            }
        }
    }

    /** Hors de la voiture, seul l'appel est lu (ni la musique ni les messages). Sans la télécommande : la présence seule, et rien dehors. */
    private fun read(inCar: Boolean): PhoneState {
        val tout = Capability.Remote in Abilities.announced(app)
        // Sur le socle (charge sans fil) ou connecté en Bluetooth seulement : l'autoradio le dit (croquis 144).
        val socle = if (inCar) runCatching { work.igor.telephone.socle.MonteeLink.sansFil(app) }.getOrNull() else null
        return CarReport.etat(tout, inCar, socle, { CallWatcher.call.value }, last) {
            val media = if (Abilities.listenerGranted(app)) runCatching { MediaAbility.state(app) }.getOrNull() else null
            PhoneState(CallWatcher.call.value, media ?: work.igor.commun.MediaInfo(null, null, null, false), messages(), socle = socle)
        }
    }

    /**
     * Les derniers messages, seulement « Lire mes messages dans la voiture », « Notifications » et « Je monte en voiture » allumés : ils partent
     * avec l'état (1 par seconde au plus, et seulement quand ils changent). Le site ne les donne qu'à l'autoradio du
     * même propriétaire, téléphone dans la voiture.
     */
    private fun messages(): work.igor.commun.MessagesTelephone? {
        if (!Abilities.triggerWanted(app, Trigger.Car) || !Abilities.carMessages(app) || !Abilities.wanted(app, Capability.Notifications) || !Abilities.listenerGranted(app)) return null
        return runCatching { MessagesVoiture.table.etat(IgorNotificationListener.visible(app, null).map { it.entry }) }.getOrNull()
    }

    private fun next(): PhoneState? {
        val inCar = CarLink.connected.value
        val depuis = lastAt?.let { android.os.SystemClock.elapsedRealtime() - it }
        return CarReport.next(inCar, read(inCar), last, depuis)
    }

    private fun offer() {
        val s = scope ?: return
        if (pending?.isActive == true || next() == null) return
        val wait = throttle.wait(System.currentTimeMillis())
        pending = s.launch {
            if (wait > 0) delay(wait)
            val now = next() ?: return@launch
            throttle.sent(System.currentTimeMillis())
            if (now != CarReport.EMPTY) parti = true
            if (kotlinx.coroutines.withContext(Dispatchers.IO) { send(now) }) { last = now; if (now == CarReport.EMPTY) parti = false; lastAt = android.os.SystemClock.elapsedRealtime() }
        }
    }

    private suspend fun send(state: PhoneState): Boolean = envois.withLock {
        val c = Site.client(app) ?: return@withLock false
        val d = runCatching { c.sendPhoneState(state) }.getOrNull()
        Site.keep(app, c)
        d == Delivery.Done
    }

    private companion object { @Volatile var actif: PhoneStateReporter? = null }
}
