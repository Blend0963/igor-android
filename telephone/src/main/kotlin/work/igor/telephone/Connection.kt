package work.igor.telephone

/*
 * La connexion permanente (plan 5).
 *
 * Un service au premier plan tient ouvert le flux du site (/site/app/evenements,
 * le même que celui de l'écran : [Live]),
 * le rouvre après une attente croissante (60 s au plus), affiche les
 * notifications d'Igor, exécute ses ordres et acquitte le tout (/site/app/recu).
 * La logique (lecture, validation, dédoublonnage, acquittement, attente) est
 * dans `commun` (Link.kt) et y est essayée ; ici, seulement Android.
 *
 * Position et autoradio : [work.igor.telephone.position.PositionLink], enregistré
 * dans [ConnectionService.registerExtensions], écoute la connexion
 * ([ConnectionListener]) : au démarrage du service, l'état de l'appareil, la
 * position du téléphone et le relais GPS de l'autoradio selon les réglages ;
 * chaque position relayée par le site (`event: position`, lue et bornée par
 * `commun`) va au relais.
 *
 * Type du service : specialUse, plus `location` quand la position sert et que
 * son autorisation est accordée, plus `mediaPlayback` tant qu'une musique est en
 * main sur le téléphone ([ConnectionService.foregroundType], Android 14 et plus).
 */

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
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
import work.igor.commun.Fix
import work.igor.commun.LinkHandler
import work.igor.commun.LinkSource
import work.igor.commun.LinkStatus
import work.igor.commun.SeenIds
import work.igor.commun.SigneDeVie
import work.igor.telephone.position.PositionLink
import work.igor.telephone.position.PositionPrefs
import work.igor.telephone.position.LocationAccess
import work.igor.commun.DeviceRules
import java.util.concurrent.CopyOnWriteArrayList

/** Ce qu'une autre brique (la position, l'autoradio) écoute de la connexion permanente. */
interface ConnectionListener {
    fun onStarted(service: Context) {}
    fun onStopped(service: Context) {}
    fun onStatus(status: LinkStatus) {}
    fun onPosition(context: Context, from: String, fix: Fix) {}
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

    /** Le lien en cours, tant que le service le tient. */
    @Volatile internal var lien: DeviceLink? = null

    /** Le chemin vers Igor est revenu : essayer maintenant, sans attendre. [neuf] : les liaisons d'avant sont mortes, même ouvertes. */
    fun reprend(neuf: Boolean) {
        if (neuf) Live.relance()
        lien?.reveille()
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
}

/** Le service au premier plan qui tient la connexion. */
class ConnectionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Notices.channels(this)
        // Android 12 et plus peut refuser un service au premier plan relancé de l'arrière-plan : on s'arrête
        // proprement, la connexion repartira à la prochaine ouverture ou au prochain démarrage.
        try {
            startInForeground(Connection.status.value)
        } catch (e: RuntimeException) {
            // IllegalStateException (ForegroundServiceStartNotAllowedException) ou SecurityException.
            refusedStart = true
            stopSelf()
            return
        }
        registerExtensions()
        Connection.listeners.forEach { runCatching { it.onStarted(this) } }
        scope.launch {
            Connection.status.collect { s -> runCatching { Notices.updateConnection(this@ConnectionService, s) } }
        }
    }

    /** Les écouteurs des autres briques, enregistrés à chaque démarrage (y compris celui du téléphone). */
    private fun registerExtensions() {
        // Position et autoradio : état de l'appareil, position du téléphone, relais GPS.
        Connection.register(PositionLink)
        // Le téléphone et l'IA : déclencheurs, état de l'appel et de la musique pour l'autoradio.
        Connection.register(work.igor.telephone.actions.PhoneLink)
        // Le socle : le trajet enregistré quand le téléphone charge, connecté à la voiture.
        Connection.register(work.igor.telephone.socle.SocleLink)
        // La fin de trajet décidée par le téléphone (croquis 147, B) : dans la voiture, le trajet suivi, guidé ou non.
        Connection.register(work.igor.telephone.voiture.FinTrajetLink)
        // La montée en voiture : sur le socle, voiture ou autoradio démarrés, le Bluetooth allumé et connecté (Igor Liaison).
        Connection.register(work.igor.telephone.socle.MonteeLink)
        // Le widget vivant v2 : le résumé du téléphone (batterie, casque, messages résumés), le téléphone seulement.
        Connection.register(work.igor.telephone.resume.ResumeLink)
        // La montre (croquis 145) : Igor se relie à Connect dès que la connexion démarre, sans attendre l'écran.
        Connection.register(work.igor.telephone.montre.MontreLien)
    }

    /** Android a refusé le premier plan (onCreate) : le service s'arrête sans rien lancer. */
    private var refusedStart = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (refusedStart) return START_NOT_STICKY
        val store = Store(applicationContext)
        if (intent?.action == ACTION_STOP_RING) {
            Sonnerie.arrete(this)
            // Une vieille notification touchée, connexion coupée : rien ne repart.
            if (!store.connection || store.saved == null) { stopSelf(); return START_NOT_STICKY }
            return START_STICKY
        }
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
        // Le flux partagé avec l'écran : un seul par appareil (Live) ; les acquittements passent par le client.
        val source = object : LinkSource by client { override fun events() = Live.events(applicationContext) }
        val link = DeviceLink(source, Handler(client::siteNow), SeenIds.decode(store.seen), onSeen = { store.seen = it.encode() })
        // Le flux perdu : les messages du téléphone poussés à l'autoradio ne sont plus tenus à jour. Ils ne sont oubliés
        // qu'après le délai de grâce du lien (GraceLien) : une coupure courte (réseau mobile en roulant) ne les efface pas.
        var oubli: Job? = null
        val watch = scope.launch {
            link.status.collect { s ->
                Connection.setStatus(s)
                if (s == LinkStatus.Connected) {
                    oubli?.cancel(); oubli = null
                    Site.keep(applicationContext, client)
                } else if (oubli?.isActive != true) {
                    oubli = scope.launch {
                        kotlinx.coroutines.delay(work.igor.telephone.voiture.GraceLien.GRACE_MS)
                        work.igor.telephone.actions.RemotePhone.oublieMessages()
                    }
                }
            }
        }
        // Le signe de vie de l'autoradio (SigneDeVie) : son état, signé, toutes les 60 s tant que le flux est ouvert,
        // pour que le site ne le compte pas hors ligne quand il n'a aucune lecture OBD à envoyer.
        val signe = scope.launch {
            SigneDeVie(envoie = {
                val c = Site.client(applicationContext) ?: return@SigneDeVie
                try { c.sendState(work.igor.telephone.position.DeviceStateReporter.etat(applicationContext)) } finally { Site.keep(applicationContext, c) }
            }).suis(link.status) { DeviceRules.car(Store(applicationContext).role) }
        }
        Connection.lien = link
        try {
            link.run()
        } finally {
            if (Connection.lien === link) Connection.lien = null
            signe.cancel()
            watch.cancel()
            oubli?.cancel()
            work.igor.telephone.actions.RemotePhone.oublieMessages()
            Site.keep(applicationContext, client)
        }
        // Refusé par le site : l'état le dit dans les réglages ; le service s'arrête (rien ne sert d'insister).
        Connection.setStatus(LinkStatus.Refused)
        stopSelf()
    }

    private inner class Handler(private val siteNow: () -> Long) : LinkHandler {
        // Le retour à la maison (M2) : le tracé seul, pour la tablette ; jamais une notification.
        // La sourdine, le mode invité et l'alarme de la maison (maison/) : leurs propres notifications.
        override suspend fun message(m: DeviceMessage) = when {
            m.maison != null -> work.igor.telephone.maison.MaisonTelephone.recoit(this@ConnectionService, m.maison!!)
            m.trace != null -> RetourMurTablette.recu(this@ConnectionService, m, siteNow())
            else -> Notices.message(this@ConnectionService, m)
        }
        override suspend fun order(o: DeviceOrder) = Orders.run(this@ConnectionService, o)
        override fun position(from: String, fix: Fix) {
            Connection.listeners.forEach { runCatching { it.onPosition(this@ConnectionService, from, fix) } }
        }
        // La route guidée de l'autoradio (bloc p8) : ignorées tant que ses écrans n'ont pas démarré la route (le téléphone).
        override fun guidage(t: work.igor.commun.guidage.TrameGuidage) = work.igor.telephone.voiture.RouteAutoradio.guidage(t)
        override fun igor(message: kotlinx.serialization.json.JsonObject) = work.igor.telephone.voiture.RouteAutoradio.igor(message)
        override fun other(e: Event) {
            when (e) {
                // Les états servent aussi à l'écran, s'il est ouvert (le magasin de la maison est le même).
                is Event.State -> {
                    House.store.apply(e)
                    // La musique des widgets : un lecteur de la maison a changé de titre, ou joue, ou s'arrête.
                    work.igor.telephone.widgets.MusiqueAccueil.etatMaison(e.state)
                }
                // Home Assistant est revenu : ce qui jouait a pu changer sans être dit.
                Event.Reload -> work.igor.telephone.widgets.MusiqueAccueil.connexion()
                // Une demande d'Igor (contrat téléphone-IA § 2) : vérifiée, exécutée et répondue hors du fil du flux.
                is Event.Action -> work.igor.telephone.actions.PhoneActions.handle(this@ConnectionService, e.request)
                // L'autoradio : l'état du téléphone du propriétaire, pour son écran « Téléphone ».
                is Event.Phone -> work.igor.telephone.actions.RemotePhone.update(e.state)
                // La voiture du même propriétaire tourne ou non, son autoradio en ligne ou non : la montée en voiture (MonteeLink).
                is Event.Voiture -> work.igor.telephone.socle.MonteeLink.voitureEnMarche(e.marche)
                is Event.Autoradio -> work.igor.telephone.socle.MonteeLink.autoradioEnLigne(e.enLigne)
                // Le mode dégradé : la clé Mistral relue à la connexion (au plus une fois par heure) et quand elle change.
                // Le flux ouvert : le site répond (le mode dégradé ne reste pas collé à une panne passée).
                Event.Opened -> {
                    House.reussi(); work.igor.telephone.horsligne.ModeDegrade.connexion(this@ConnectionService)
                    work.igor.telephone.widgets.MusiqueAccueil.connexion()
                    // La sourdine et le mode invité, relus à chaque ouverture du flux (pas sur l'autoradio).
                    if (!DeviceRules.car(Store(applicationContext).role)) work.igor.telephone.maison.MaisonTelephone.relis(this@ConnectionService)
                }
                is Event.CleDegradee -> work.igor.telephone.horsligne.ModeDegrade.evenement(this@ConnectionService, e.version)
                // Le widget vivant (conception météo et widgets § 4.3) : gardé, puis les deux widgets se redessinent.
                is Event.Moment -> scope.launch {
                    try { work.igor.telephone.widgets.DonneesMoments.recu(this@ConnectionService, e.liste) } catch (x: kotlinx.coroutines.CancellationException) { throw x } catch (_: Exception) {}
                }
                // Un morceau entré dans les musiques reconnues (conception du 11 décembre 2026) : la carte se relit.
                is Event.Reconnues -> work.igor.telephone.musique.ReconnuesTel.signal()
                // La batterie et l'écran : DeviceStateReporter (PositionLink), à chaque changement notable.
                else -> {}
            }
        }
    }

    private fun startInForeground(status: LinkStatus) {
        val n = Notices.connection(this, status)
        if (Build.VERSION.SDK_INT >= 34) {
            val type = foregroundType(this)
            val special = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            // Android 14 et plus refuse `location` sans l'autorisation, ou lancé de l'arrière-plan sans « Toujours autoriser »,
            // et peut refuser `mediaPlayback` de l'arrière-plan : la connexion tient quand même, avec ce qui reste permis.
            val essais = listOf(type, type and ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK.inv(), type and ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION.inv(), special).distinct()
            for (t in essais) try {
                startForeground(Notices.CONNECTION_ID, n, t)
                shownType = t
                return
            } catch (e: RuntimeException) {
                if (t == special) throw e
            }
        } else {
            startForeground(Notices.CONNECTION_ID, n)
        }
    }

    /** Le type revu (un réglage de position changé, une autorisation accordée), le service déjà au premier plan. */
    fun refreshForeground() {
        if (Build.VERSION.SDK_INT >= 34 && foregroundType(this) != shownType) runCatching { startInForeground(Connection.status.value) }
    }

    /** Le type demandé à Android la dernière fois (Android 14 et plus). */
    private var shownType = 0

    override fun onDestroy() {
        Connection.listeners.forEach { runCatching { it.onStopped(this) } }
        // La connexion s'arrête : la sonnerie demandée par Igor aussi (celle de la montre ne passe pas par ici).
        Sonnerie.arreteSi(this, work.igor.commun.CauseSonnerie.IGOR)
        scope.cancel()
        if (Connection.status.value != LinkStatus.Refused) Connection.setStatus(LinkStatus.Off)
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP_RING = "work.igor.telephone.ARRETER_SONNERIE"

        /**
         * Le type du service au premier plan (Android 14 et plus) : specialUse, plus
         * `location` seulement si la position sert (position du téléphone, ou relais
         * GPS de l'autoradio) ET que son autorisation est accordée ; sans elle,
         * Android 14 lève une SecurityException. Plus `mediaPlayback` tant qu'une
         * musique est en main sur le téléphone. 0 avant Android 14 (le manifeste décide).
         */
        fun foregroundType(ctx: Context): Int {
            if (Build.VERSION.SDK_INT < 34) return 0
            val prefs = PositionPrefs(ctx)
            val role = Store(ctx.applicationContext).role
            val wanted = (prefs.phonePosition && DeviceRules.sendsOwnPosition(role)) || (prefs.gpsRelay && DeviceRules.relaysGps(role)) ||
                work.igor.telephone.socle.SocleLink.enregistre || work.igor.telephone.voiture.FinTrajetLink.enregistre ||
                // Un guidage d'Explorer en cours : sa position doit arriver l'écran fermé (GuidageNotification).
                work.igor.commun.guidage.GuidageEnCours.actif
            return ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or (if (wanted && LocationAccess.any(ctx)) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0) or
                (if (work.igor.telephone.musique.EnceinteTelephone.tenue) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0)
        }
    }
}

/** Au démarrage du téléphone (et après une mise à jour de l'application) : la connexion repart si elle est activée. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> Connection.start(context)
        }
        // Après un démarrage : dire si Igor n'est plus l'assistant d'Android (AssistantRappel.kt).
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) AssistantRappel.apresDemarrage(context)
    }
}
