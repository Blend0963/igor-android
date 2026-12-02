package work.igor.telephone.position

import android.annotation.SuppressLint
import android.content.Context
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import work.igor.commun.DeviceRules
import work.igor.commun.Fix
import work.igor.commun.RelayedFix
import work.igor.telephone.ConnectionListener
import work.igor.telephone.ConnectionService
import work.igor.telephone.Store
import java.lang.ref.WeakReference

/**
 * La position et l'autoradio branchés sur la connexion permanente (enregistré
 * par [ConnectionService.registerExtensions]) :
 *
 *  - au démarrage du service : [DeviceStateReporter] toujours ; [PositionSender]
 *    si « Position du téléphone » ; [GpsRelay] si « Relais GPS » ET rôle
 *    `autoradio` ;
 *  - suit les réglages et le rôle ([PositionPrefs.listen]) pour démarrer ou
 *    arrêter, et revoit le type du service au premier plan ;
 *  - chaque position relayée par le site va au relais ;
 *  - à l'arrêt du service : tout s'arrête, l'écoute est retirée.
 *
 * Fil principal (le service et les préférences y appellent).
 */
// Les trois briques ne gardent que le contexte de l'application (pas le service) : pas de fuite.
@SuppressLint("StaticFieldLeak")
object PositionLink : ConnectionListener {
    private val sender = MutableStateFlow<PositionSender?>(null)
    private val relay = MutableStateFlow<GpsRelay?>(null)
    private var reporter: DeviceStateReporter? = null
    /** Le service en marche (faible : un objet ne retient pas un service arrêté). */
    private var service: WeakReference<Context>? = null
    private var stopListening: (() -> Unit)? = null

    /** Pour les réglages : l'état de l'envoyeur, Off quand la connexion ne tourne pas. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val senderStatus: Flow<PositionSender.Status> = sender.flatMapLatest { it?.status ?: flowOf(PositionSender.Status.Off) }

    /** Pour les réglages : l'état du relais, Off quand la connexion ne tourne pas. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val relayStatus: Flow<GpsRelay.Status> = relay.flatMapLatest { it?.status ?: flowOf(GpsRelay.Status.Off) }

    override fun onStarted(service: Context) {
        this.service = WeakReference(service)
        if (sender.value == null) sender.value = PositionSender(service)
        if (relay.value == null) relay.value = GpsRelay(service)
        if (reporter == null) reporter = DeviceStateReporter(service)
        reporter?.start()
        stopListening?.invoke()
        stopListening = PositionPrefs(service).listen { refresh() }
        refresh()
    }

    /** Les réglages relus : chaque brique démarre ou s'arrête (idempotent). Rien si la connexion ne tourne pas. */
    fun refresh() {
        val s = service?.get() ?: return
        val prefs = PositionPrefs(s)
        // Seul un appareil qui envoie sa propre position (pas la tablette, pas l'autoradio, même si son rôle change en route).
        sender.value?.let { if (prefs.phonePosition && DeviceRules.sendsOwnPosition(Store(s).role)) it.start() else it.stop() }
        relay.value?.let { if (prefs.gpsRelay && DeviceRules.relaysGps(Store(s).role)) it.start() else it.stop() }
        (s as? ConnectionService)?.refreshForeground()
    }

    override fun onPosition(context: Context, from: String, fix: Fix) {
        relay.value?.onRelayedPosition(RelayedFix(from, fix))
    }

    override fun onStopped(service: Context) {
        stopListening?.invoke()
        stopListening = null
        sender.value?.stop()
        relay.value?.stop()
        reporter?.stop()
        sender.value = null
        relay.value = null
        reporter = null
        this.service = null
    }
}
