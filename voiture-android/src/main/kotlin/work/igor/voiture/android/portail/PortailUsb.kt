package work.igor.voiture.android.portail

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.voiture.Journal
import work.igor.voiture.android.gps.GardesGps
import work.igor.voiture.android.gps.UsbSerialPort
import work.igor.voiture.portail.EtatPortail
import work.igor.voiture.portail.LiaisonPortail
import work.igor.voiture.portail.PortailVu
import work.igor.voiture.portail.PrisesUsb

/**
 * Le boîtier du portail, branché sur l'USB de l'autoradio ([LiaisonPortail] pour ce qui se dit). Il est cherché tant que
 * l'autoradio tourne, sans réglage ni réseau. Seul [ouvre], appelé par le bouton tenu à l'écran, envoie l'ordre :
 * aucune annonce d'Android, aucun message du site n'y mène.
 *
 * [libere] : un appareil de la même puce n'est pas le boîtier (ou n'a pas été autorisé) : le GPS peut le prendre.
 */
class PortailUsb(c: Context, private val journal: Journal, private val prises: PrisesUsb = PrisesUsb.partagees, private val libere: () -> Unit) {
    private val app = c.applicationContext
    private val usb: UsbManager? = app.getSystemService(Context.USB_SERVICE) as? UsbManager
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _portails = MutableStateFlow<List<PortailVu>>(emptyList())
    /** Les portails du boîtier ; vide : jamais vu, pas de bouton. */
    val portails: StateFlow<List<PortailVu>> = _portails

    private var tache: Job? = null
    private var inscrit = false
    @Volatile private var liaison: LiaisonPortail? = null
    /** Les appareils pour lesquels la fenêtre d'accès a déjà été montrée : une fois par branchement. */
    private val demandes = HashSet<String>()
    /** La fenêtre d'accès a eu sa réponse (relue auprès d'Android) : inutile d'attendre plus. */
    @Volatile private var repondu = false
    /** Réveille la recherche : un branchement, une réponse d'accès. */
    private val reveil = Channel<Unit>(Channel.CONFLATED)

    // Une annonce ne fait que réveiller la recherche, qui relit tout auprès d'Android : une annonce imitée est sans effet.
    private val annonces = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) { if (intent.action == ACTION_ACCES) repondu = true; reveil.trySend(Unit) }
    }

    @Synchronized fun demarre() {
        if (usb == null || tache != null) return
        prises.suitPortail(true)
        if (!inscrit) inscrit = runCatching { inscris() }.isSuccess
        tache = portee.launch {
            try { while (isActive) {
                try { cherche() } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    journal.note("Portail : lecture interrompue (${e.javaClass.simpleName})")
                }
                liaison = null
                _portails.update { l -> l.map { if (it.etat == EtatPortail.EnAttente) it else it.copy(etat = EtatPortail.Deconnecte) } }
                withTimeoutOrNull(REPRISE_MS) { reveil.receive() }
            } } finally { liaison = null; _portails.value = emptyList() }
        }
    }

    @Synchronized fun arrete() {
        tache?.cancel(); tache = null
        if (inscrit) { runCatching { app.unregisterReceiver(annonces) }; inscrit = false }
        prises.suitPortail(false)
    }

    /** Le bouton a été tenu : un ordre, un seul. */
    fun ouvre(numero: Int) {
        val l = liaison ?: return
        val a = SystemClock.elapsedRealtime()
        if (l.ouvre(a, numero)) _portails.value = l.portails(a)
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag", "InlinedApi")
    private fun inscris() {
        val filtre = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED); addAction(UsbManager.ACTION_USB_DEVICE_DETACHED); addAction(ACTION_ACCES)
        }
        if (GardesGps.ecouteDeclaree(Build.VERSION.SDK_INT)) {
            try { app.registerReceiver(annonces, filtre, Context.RECEIVER_EXPORTED); return } catch (e: NoSuchMethodError) { /* faux « Android 13 » */ }
        }
        app.registerReceiver(annonces, filtre)
    }

    private suspend fun cherche() {
        val usb = usb ?: return
        val la = usb.deviceList.values.toList()
        val noms = la.map { it.deviceName }.toSet()
        prises.presents(noms)
        demandes.retainAll(noms)
        prises.reexamine()
        for (appareil in la.filter { prises.pourPortail(it.vendorId, it.deviceName) }) {
            val estLui = try { accede(usb, appareil) && ecoute(usb, appareil) } catch (e: CancellationException) { throw e } catch (e: Exception) {
                journal.note("Portail : appareil illisible (${e.javaClass.simpleName})"); false
            }
            if (estLui) return
            currentCoroutineContext().ensureActive()
            prises.pasLePortail(appareil.deviceName)
            libere()
        }
    }

    private suspend fun ecoute(usb: UsbManager, appareil: UsbDevice): Boolean {
        val port = UsbSerialPort(appareil, usb.openDevice(appareil) ?: return false)
        return try { port.open(LiaisonPortail.DEBIT) && parle(usb, appareil, port) } finally { port.close(); prises.estLePortail(null) }
    }

    private fun present(usb: UsbManager, a: UsbDevice) = usb.deviceList.containsKey(a.deviceName)

    /** L'accès : celui qu'Android a donné au branchement, sinon demandé une fois par sa fenêtre. */
    private suspend fun accede(usb: UsbManager, a: UsbDevice): Boolean {
        repondu = false
        suspend fun attend(ms: Long): Boolean {
            val fin = SystemClock.elapsedRealtime() + ms
            while (!usb.hasPermission(a) && SystemClock.elapsedRealtime() < fin && !repondu && present(usb, a)) delay(500)
            return usb.hasPermission(a)
        }
        if (attend(ATTENTE_ACCES_MS)) return true
        repondu = false
        if (!present(usb, a) || !demandes.add(a.deviceName)) return false
        usb.requestPermission(a, PendingIntent.getBroadcast(app, 1, Intent(ACTION_ACCES).setPackage(app.packageName), GardesGps.drapeauxAcces(Build.VERSION.SDK_INT)))
        return attend(ATTENTE_REPONSE_MS)
    }

    /** Vrai : c'était le boîtier (il est parti) ; faux : il n'a pas dit son nom. */
    private suspend fun parle(usb: UsbManager, a: UsbDevice, port: UsbSerialPort): Boolean {
        val l = LiaisonPortail(SystemClock.elapsedRealtime())
        val tampon = ByteArray(256)
        var note = false
        var vuA = 0L
        var avant: EtatPortail? = null
        while (currentCoroutineContext().isActive) {
            val n = port.read(tampon, 200)
            val t = SystemClock.elapsedRealtime()
            if (n > 0) l.recoit(tampon, n, t)
            if (n < 0 && t - vuA >= 1_000) { vuA = t; if (!present(usb, a)) return l.reconnu }
            if (l.renonce(t)) return false
            if (l.reconnu) {
                if (!note) { note = true; prises.estLePortail(a.deviceName); libere(); journal.note("Portail : boîtier reconnu") }
                liaison = l
                val e = l.etat(t)
                // Muet mais toujours branché (autoradio sorti de veille, puce remise à zéro) : on rouvre tout.
                if (e == EtatPortail.Deconnecte) return true
                if (e != avant) {
                    avant = e
                    if (e == EtatPortail.Emis || e == EtatPortail.SansReponse) journal.note(if (e == EtatPortail.Emis) "Portail : émis" else "Portail : pas de réponse")
                }
                _portails.value = l.portails(t)
            }
            // Un ordre mal écrit n'est jamais renvoyé : sans « OK », l'écran dira « Pas de réponse ».
            l.tic(SystemClock.elapsedRealtime())?.let { port.write(it.toByteArray(Charsets.US_ASCII), 500) }
            if (n <= 0) delay(20)
        }
        return l.reconnu
    }

    private companion object {
        const val ACTION_ACCES = "work.igor.voiture.ACCES_PORTAIL_USB"
        const val REPRISE_MS = 15_000L
        const val ATTENTE_ACCES_MS = 10_000L
        const val ATTENTE_REPONSE_MS = 60_000L
    }
}
