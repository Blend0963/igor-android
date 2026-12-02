package work.igor.telephone

/*
 * La connexion permanente (plan 5, chantier A).
 *
 * Un service au premier plan tient ouvert le flux du site (/site/app/evenements),
 * le rouvre après une attente croissante (60 s au plus), affiche les
 * notifications d'Igor, exécute ses ordres et acquitte le tout (/site/app/recu).
 * La logique (lecture, validation, dédoublonnage, acquittement, attente) est
 * dans `commun` (Link.kt) et y est essayée ; ici, seulement Android.
 *
 * POINT D'EXTENSION (chantier B : position du téléphone, relais GPS de l'autoradio)
 *
 *  - Écouter : implémenter [ConnectionListener] (toutes ses fonctions ont un corps
 *    vide par défaut) et l'enregistrer par `Connection.register(...)` dans
 *    [ConnectionService.registerExtensions], à l'endroit marqué « chantier B » :
 *    le service y passe à chaque démarrage, y compris au démarrage du téléphone,
 *    quand aucun écran d'Igor n'est ouvert.
 *      - `onStarted(service)` / `onStopped(service)` : le service démarre ou s'arrête
 *        (y démarrer et arrêter le suivi de la position) ;
 *      - `onStatus(status)` : l'état du flux ;
 *      - `onPosition(context, from, fix)` : une position relayée par le site
 *        (`event: position`, déjà lue et bornée par `commun`), sur le fil principal.
 *  - Envoyer : `Connection.postPosition(context, fix)` poste `/site/app/position`,
 *    signé, et rend `Outcome.Done` ou `Outcome.Failed(raison)` (rôle sans droit, trop tôt…).
 *  - Type du service : [ConnectionService.foregroundType] (specialUse sur Android 14 et
 *    plus) ; pour suivre la position, y ajouter `FOREGROUND_SERVICE_TYPE_LOCATION`
 *    et le type `location` dans le manifeste.
 */

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import work.igor.commun.DeviceLink
import work.igor.commun.DeviceMessage
import work.igor.commun.DeviceOrder
import work.igor.commun.Event
import work.igor.commun.LinkHandler
import work.igor.commun.LinkStatus
import work.igor.commun.Outcome
import work.igor.commun.PositionFix
import work.igor.commun.SeenIds
import work.igor.commun.SiteClient
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

/** Ce qu'une autre brique (chantier B) écoute de la connexion permanente. */
interface ConnectionListener {
    fun onStarted(service: Context) {}
    fun onStopped(service: Context) {}
    fun onStatus(status: LinkStatus) {}
    fun onPosition(context: Context, from: String, fix: PositionFix) {}
}

/** La connexion permanente vue du reste de l'application : son état, ses écouteurs, l'interrupteur. */
object Connection {
    private val _status = MutableStateFlow(LinkStatus.Off)
    val status: StateFlow<LinkStatus> = _status.asStateFlow()

    internal val listeners = CopyOnWriteArrayList<ConnectionListener>()

    /** Une fois par écouteur (enregistrer deux fois le même ne le double pas). */
    fun register(l: ConnectionListener) { listeners.addIfAbsent(l) }
    fun unregister(l: ConnectionListener) { listeners.remove(l) }

    internal fun setStatus(s: LinkStatus) {
        if (_status.value == s) return
        _status.value = s
        listeners.forEach { runCatching { it.onStatus(s) } }
    }

    fun enabled(ctx: Context): Boolean = Store(ctx.applicationContext).connection

    /** L'interrupteur des réglages. */
    fun setEnabled(ctx: Context, on: Boolean) {
        Store(ctx.applicationContext).connection = on
        if (on) start(ctx) else stop(ctx)
    }

    /** Démarre le service s'il est voulu et l'appareil appairé ; sinon rien. */
    fun start(ctx: Context) {
        val c = ctx.applicationContext
        val store = Store(c)
        if (!store.connection || store.saved == null) return
        try {
            ContextCompat.startForegroundService(c, Intent(c, ConnectionService::class.java))
        } catch (_: Exception) {
            // Android 12 et plus refuse un service au premier plan lancé de l'arrière-plan : il partira à la prochaine ouverture.
        }
    }

    fun stop(ctx: Context) {
        ctx.applicationContext.stopService(Intent(ctx.applicationContext, ConnectionService::class.java))
        setStatus(LinkStatus.Off)
    }

    /** Poste la position de cet appareil (`/site/app/position`), signée. Pour le chantier B. */
    suspend fun postPosition(ctx: Context, fix: PositionFix): Outcome {
        val c = Site.client(ctx.applicationContext) ?: return Outcome.Failed("Cet appareil n'est pas appairé.")
        return try {
            c.sendPosition(fix)
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            Outcome.Failed("Le site ne répond pas.")
        } catch (e: Exception) {
            Outcome.Failed(e.message ?: "Le site ne répond pas.")
        } finally {
            Site.keep(ctx.applicationContext, c)
        }
    }
}

/** Le service au premier plan qui tient la connexion. */
class ConnectionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Notices.channels(this)
        startInForeground(Connection.status.value)
        registerExtensions()
        Connection.listeners.forEach { runCatching { it.onStarted(this) } }
        scope.launch {
            Connection.status.collect { s -> runCatching { Notices.updateConnection(this@ConnectionService, s) } }
        }
    }

    /**
     * Chantier B : enregistrer ici ses écouteurs, par exemple
     * `Connection.register(PhonePosition)` et `Connection.register(CarGpsRelay)`.
     */
    private fun registerExtensions() {
        // Position et autoradio (chantier B)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_RING) { Ringer.stop(this); return START_STICKY }
        val store = Store(applicationContext)
        if (!store.connection || store.saved == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (job?.isActive != true) job = scope.launch { follow() }
        return START_STICKY
    }

    private suspend fun follow() {
        val store = Store(applicationContext)
        val client = Site.client(applicationContext) ?: run { stopSelf(); return }
        val link = DeviceLink(client, Handler(client), SeenIds.decode(store.seen), onSeen = { store.seen = it.encode() })
        val watch = scope.launch {
            link.status.collect { s ->
                Connection.setStatus(s)
                if (s == LinkStatus.Connected) Site.keep(applicationContext, client)
            }
        }
        try {
            link.run()
        } finally {
            watch.cancel()
            Site.keep(applicationContext, client)
        }
        // Refusé par le site : l'état le dit dans les réglages ; le service s'arrête (rien ne sert d'insister).
        Connection.setStatus(LinkStatus.Refused)
        stopSelf()
    }

    private inner class Handler(private val client: SiteClient) : LinkHandler {
        override suspend fun message(m: DeviceMessage) = Notices.message(this@ConnectionService, m)
        override suspend fun order(o: DeviceOrder) = Orders.run(this@ConnectionService, o)
        override fun position(from: String, fix: PositionFix) {
            Connection.listeners.forEach { runCatching { it.onPosition(this@ConnectionService, from, fix) } }
        }
        override fun other(e: Event) {
            when (e) {
                // Les états servent aussi à l'écran, s'il est ouvert (le magasin de la maison est le même).
                is Event.State -> House.store.apply(e)
                Event.Opened -> scope.launch { sendState(client) }
                else -> {}
            }
        }
    }

    /** La batterie et l'écran, à chaque ouverture du flux (page « Appareils » du site). */
    private suspend fun sendState(client: SiteClient) {
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.let {
            val l = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val s = it.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (l >= 0 && s > 0) l * 100 / s else null
        }
        val plugged = battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)?.let { it != 0 }
        val screen = (getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
        try { client.deviceState(level, plugged, screen) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }

    private fun startInForeground(status: LinkStatus) {
        val n = Notices.connection(this, status)
        if (Build.VERSION.SDK_INT >= 34) startForeground(Notices.CONNECTION_ID, n, foregroundType())
        else startForeground(Notices.CONNECTION_ID, n)
    }

    override fun onDestroy() {
        Connection.listeners.forEach { runCatching { it.onStopped(this) } }
        Ringer.stop(this)
        scope.cancel()
        if (Connection.status.value != LinkStatus.Refused) Connection.setStatus(LinkStatus.Off)
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP_RING = "work.igor.telephone.ARRETER_SONNERIE"

        /** Le type du service au premier plan (Android 14 et plus) ; le chantier B y ajoute la position. */
        fun foregroundType(): Int = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
    }
}

/** Au démarrage du téléphone (et après une mise à jour de l'application) : la connexion repart si elle est activée. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> Connection.start(context)
        }
    }
}
