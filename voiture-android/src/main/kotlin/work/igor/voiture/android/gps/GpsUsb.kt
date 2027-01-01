package work.igor.voiture.android.gps

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.voiture.Journal
import work.igor.voiture.Memoire
import work.igor.voiture.PositionVoiture
import work.igor.voiture.SourceGps
import work.igor.voiture.android.Reglages
import work.igor.voiture.gps.DebitsGps
import work.igor.voiture.gps.EtatGpsUsb
import work.igor.voiture.gps.LineSplitter
import work.igor.voiture.gps.NmeaAccumulator
import work.igor.voiture.gps.SerieUsb
import work.igor.voiture.portail.PrisesUsb

/**
 * Le récepteur GPS branché sur le port USB de l'autoradio, lu ici et donné au poste GPS ([PositionFictive.poste]), qui le
 * donne à Android comme son GPS : ce que faisait UsbGps4Droid, sans seconde application et sans appuyer sur « Start ».
 * Il suit son réglage ([suit]) et revient de lui-même quand le récepteur est rebranché. Porté de l'ancienne application de la voiture.
 *
 * Le débit : le dernier qui a marché (gardé dans la mémoire des réglages), sinon 4800, 9600, 38400, 115200, 19200,
 * 57600, chacun essayé 4 s jusqu'à ce que des phrases arrivent.
 */
class GpsUsb(c: Context, private val memoire: Memoire, private val journal: Journal) {
    private val app = c.applicationContext
    private val usb: UsbManager? = app.getSystemService(Context.USB_SERVICE) as? UsbManager
    private val poste = PositionFictive.poste(app)
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _etat = MutableStateFlow<EtatGpsUsb>(EtatGpsUsb.Arret)
    val etat: StateFlow<EtatGpsUsb> = _etat

    private var tache: Job? = null
    private var actif = false
    private var ecoute = false
    /** L'écoute de la réponse d'accès a pu se dire « non exportée » (Android 13 et plus) ; sinon, on trie par le paquet. */
    @Volatile private var accesNonExporte = false
    // La fenêtre d'accès d'Android est montrée une fois au plus par branchement.
    @Volatile private var demande = false
    /** Cherche encore : un branchement manqué, un accès donné, une prise rendue par le portail. */
    private val reveil = Channel<Unit>(Channel.CONFLATED)
    /** Les appareils série restés muets à tous les débits (le modem interne d'un autoradio). */
    private val muets = java.util.Collections.synchronizedSet(HashSet<String>())
    /** Les appareils USB vus sans récepteur parmi eux, notés une fois. */
    private var vus = emptySet<String>()

    private val annonces = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            when (intent.action) {
                // Rebranché : Android peut redemander une fois (jamais en boucle).
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> { demande = false; muets.clear(); relance() }
                // La réponse à la demande d'accès. On ne croit pas l'annonce (une autre application peut l'imiter) : on
                // relit l'accès auprès d'Android, et une lecture en cours n'est jamais interrompue par elle. Refusé ou
                // fenêtre fermée : pas redemandé avant un rebranchement.
                ACTION_ACCES -> if ((accesNonExporte || GardesGps.accesPourNous(intent.`package`, app.packageName))) reveil.trySend(Unit)
                UsbManager.ACTION_USB_DEVICE_DETACHED -> if (trouve() == null) {
                    demande = false
                    poste.oublieUsb(System.currentTimeMillis())
                    relance()
                }
            }
        }
    }

    /** Le réglage « GPS USB » : allumé, la lecture commence (et recommence à chaque branchement) ; éteint, tout s'arrête. */
    @Synchronized fun suit(actif: Boolean) {
        if (actif == this.actif) return
        this.actif = actif
        PrisesUsb.partagees.gpsAllume = actif
        if (actif) demarre() else arrete()
    }

    private fun demarre() {
        if (usb == null) { _etat.value = EtatGpsUsb.AucunRecepteur; return }
        if (poste.journal == null) poste.journal = journal
        if (!ecoute) {
            val filtre = IntentFilter().apply {
                addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
                addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            }
            // La réponse à la demande d'accès ne vient que d'Android, au nom de l'application : écoute non exportée.
            ecoute = runCatching { inscrit(filtre, exporte = true); accesNonExporte = inscrit(IntentFilter(ACTION_ACCES), exporte = false) }
                .onFailure { runCatching { app.unregisterReceiver(annonces) } }
                .isSuccess
        }
        demande = false
        relance()
    }

    // Les annonces USB viennent du système. « Exporté » ou non ne se dit qu'à partir d'Android 13 ; un autoradio qui ment
    // sur sa version n'a pas l'appel : l'ancien suit, et la réponse à la demande d'accès est alors triée par son paquet
    // ([GardesGps.accesPourNous]).
    @SuppressLint("UnspecifiedRegisterReceiverFlag", "InlinedApi")
    private fun inscrit(filtre: IntentFilter, exporte: Boolean): Boolean {
        if (GardesGps.ecouteDeclaree(Build.VERSION.SDK_INT)) {
            try {
                app.registerReceiver(annonces, filtre, if (exporte) Context.RECEIVER_EXPORTED else Context.RECEIVER_NOT_EXPORTED)
                return true
            } catch (e: NoSuchMethodError) {
                // Faux « Android 13 ».
            }
        }
        app.registerReceiver(annonces, filtre)
        return false
    }

    private fun arrete() {
        tache?.cancel()
        tache = null
        if (ecoute) { runCatching { app.unregisterReceiver(annonces) }; ecoute = false }
        poste.oublieUsb(System.currentTimeMillis())
        _etat.value = EtatGpsUsb.Arret
    }

    @Synchronized private fun relance() {
        if (!actif) return
        tache?.cancel()
        val avant = tache
        tache = portee.launch {
            // Deux lectures du même port se gêneraient : la précédente rend d'abord l'appareil.
            avant?.join()
            while (isActive) {
                val attente = try { lit() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                    journal.note("GPS USB : lecture interrompue (${e.javaClass.simpleName})")
                    _etat.value = EtatGpsUsb.Inouvrable
                    REPRISE_MS
                }
                // Au réveil d'un autoradio, l'annonce du branchement peut manquer : on regarde encore de temps en temps.
                if (attente == null) reveil.receive() else withTimeoutOrNull(attente) { reveil.receive() }
            }
        }
    }

    /** Un appareil de même puce que le récepteur n'était pas le boîtier du portail : la recherche reprend, sauf lecture en cours. */
    fun priseLibre() { reveil.trySend(Unit) }

    /** Le premier appareil série, sauf le boîtier du portail et ce qu'il faut encore lui demander ([PrisesUsb]). */
    private fun trouve(): UsbDevice? = runCatching {
        SerieUsb.choix(candidats(), UsbDevice::getDeviceName, muets)
    }.getOrNull()

    /**
     * Les appareils série qui peuvent être le récepteur, les puces connues d'abord. Un autre appareil série (le modem
     * interne de certains autoradios) n'est essayé que si l'accès est déjà là, ou le réglage allumé à la main.
     */
    private fun candidats(): List<UsbDevice> = usb?.deviceList?.values.orEmpty()
        .filter { UsbSerialPort.looksLikeSerial(it) && PrisesUsb.partagees.pourGps(it.vendorId, it.deviceName) }
        .filter { it.vendorId in SerieUsb.VENDEURS || usb?.hasPermission(it) == true || memoire.lit(Reglages.GPS_USB) == "1" }
        .sortedWith(compareBy({ it.vendorId !in SerieUsb.VENDEURS }, { it.deviceName }))

    /** Rien trouvé : ce qui est branché est noté une fois (marque et modèle de la puce seulement), pour le comprendre dans le journal. */
    private fun aucun(): Long {
        val la = runCatching { usb?.deviceList?.values.orEmpty().map { "%04x:%04x".format(it.vendorId, it.productId) }.toSet() }.getOrDefault(emptySet())
        if (la != vus && la.isNotEmpty()) journal.note("GPS USB : aucun récepteur parmi les appareils USB (${la.sorted().joinToString()})")
        vus = la
        _etat.value = EtatGpsUsb.AucunRecepteur
        return REPRISE_MS
    }

    /** Une lecture ; rend l'attente avant la suivante (ms), null : seulement après un branchement ou un accès donné. */
    private suspend fun lit(): Long? {
        val usb = usb ?: return null
        val appareil = trouve() ?: return aucun()
        if (!usb.hasPermission(appareil)) {
            // L'application choisie « toujours » pour ce récepteur reçoit l'accès d'Android lui-même au branchement ou au
            // démarrage (l'activité invisible ouverte pour lui) : on l'attend avant de demander par une fenêtre.
            _etat.value = EtatGpsUsb.AttenteAcces
            val jusqua = System.currentTimeMillis() + ATTENTE_ACCES_MS
            while (System.currentTimeMillis() < jusqua && !usb.hasPermission(appareil)) {
                delay(500)
                if (trouve() == null) return aucun()
            }
        }
        if (!usb.hasPermission(appareil)) {
            if (demande) { _etat.value = EtatGpsUsb.AccesRefuse; journal.note("GPS USB : accès refusé"); return null }
            demande = true
            _etat.value = EtatGpsUsb.DemandeAcces
            val pi = PendingIntent.getBroadcast(
                app, 0, Intent(ACTION_ACCES).setPackage(app.packageName), GardesGps.drapeauxAcces(Build.VERSION.SDK_INT),
            )
            usb.requestPermission(appareil, pi)  // la réponse revient par ACTION_ACCES, qui réveille la recherche
            return null
        }
        val conn = usb.openDevice(appareil) ?: run { _etat.value = EtatGpsUsb.Inouvrable; return REPRISE_MS }
        val port = UsbSerialPort(appareil, conn)
        try {
            val debits = DebitsGps.lit(memoire.lit(DebitsGps.CLE))
            var debitGarde: Int? = null
            PrisesUsb.partagees.gpsPrend(appareil.vendorId, appareil.deviceName)
            var essais = 0
            if (!port.open(debits.courant)) { _etat.value = EtatGpsUsb.SansLiaison; muets += appareil.deviceName; return REPRISE_MS }
            // Le nom du produit seulement : ni numéro de série ni chemin de l'appareil.
            journal.note("GPS USB : ${appareil.productName ?: "récepteur"} (${port.chip})")
            var acc = NmeaAccumulator()
            var depuis = System.currentTimeMillis()
            var dernierPoint = 0L
            var derniereRecherche = 0L
            var derniereVeille = 0L
            var phrases = 0
            var phraseA = 0L
            val rechercheDepuis = System.currentTimeMillis()
            var refusNote = false
            val coupe = LineSplitter { ligne ->
                acc.feed(ligne)?.let { point ->
                    val maintenant = System.currentTimeMillis()
                    dernierPoint = maintenant
                    // Donner la position à Android ne doit jamais arrêter la lecture.
                    val refus = runCatching {
                        poste.usb(PositionVoiture(SourceGps.Usb, point.latitude, point.longitude, maintenant, point.satellites, point.vitesse), point.detail, maintenant)
                    }.getOrNull()
                    if (refus != null && !refusNote) journal.note("GPS USB : position non transmise à Android")
                    refusNote = refus != null
                    _etat.value = EtatGpsUsb.Position(point.satellites, point.precision.toInt(), refus)
                }
            }
            val tampon = ByteArray(512)
            _etat.value = EtatGpsUsb.Recherche(null, null, 0)
            while (currentCoroutineContext().isActive) {
                val n = port.read(tampon, 1000)
                // Parti, ou revenu sous un autre nom après une mise en veille.
                if (n < 0 && usb.deviceList?.containsKey(appareil.deviceName) != true) break
                if (n > 0) coupe.feed(tampon, n)
                val maintenant = System.currentTimeMillis()
                if (acc.sentences != phrases || maintenant < phraseA) { phrases = acc.sentences; phraseA = maintenant }
                // Il parlait et se tait : sa liaison n'a pas survécu à la veille, elle est rouverte.
                if (phrases > 0 && maintenant - phraseA > SILENCE_MS) { journal.note("GPS USB : récepteur muet, liaison rouverte"); return 0 }
                // Chaque seconde : sans position depuis 5 s, le poste passe la main (au téléphone, ou au GPS de l'autoradio).
                if (maintenant - derniereVeille >= 1_000 || maintenant < derniereVeille) {
                    derniereVeille = maintenant
                    poste.veille(maintenant)
                }
                // Toujours pas de position : dire ce que le récepteur voit, toutes les 2 s.
                if (acc.sentences > 0 && maintenant - dernierPoint > 5_000 && maintenant - derniereRecherche > 2_000) {
                    derniereRecherche = maintenant
                    val minutes = (maintenant - (if (dernierPoint > 0) dernierPoint else rechercheDepuis)) / 60_000
                    _etat.value = EtatGpsUsb.Recherche(acc.inView, acc.used, minutes.coerceAtLeast(0))
                }
                // Aucune phrase à ce débit au bout de 4 s : essayer le suivant.
                if (acc.sentences == 0 && maintenant - depuis > ESSAI_DEBIT_MS) {
                    // Tous essayés, jamais une phrase : c'est peut-être le boîtier du portail, qui n'avait pas répondu à temps.
                    if (debitGarde == null && ++essais >= DebitsGps.DEBITS.size && PrisesUsb.partagees.gpsRend(appareil.deviceName)) {
                        return aucun()
                    }
                    // Un autre appareil série attend : c'est peut-être lui, le récepteur.
                    if (debitGarde == null && essais >= DebitsGps.DEBITS.size && candidats().any { it.deviceName != appareil.deviceName && it.deviceName !in muets }) {
                        muets += appareil.deviceName
                        return 0
                    }
                    port.setBaud(debits.suivant())
                    acc = NmeaAccumulator()
                    depuis = maintenant
                    _etat.value = EtatGpsUsb.EssaiDebit(debits.courant)
                } else if (acc.sentences > 0 && debitGarde != debits.courant) {
                    debitGarde = debits.courant
                    memoire.ecrit(DebitsGps.CLE, debits.courant.toString())
                    journal.note("GPS USB : ${debits.courant} bauds")
                }
                if (n <= 0) delay(50)
            }
            currentCoroutineContext().ensureActive()
            _etat.value = EtatGpsUsb.Debranche
            return REPRISE_MS
        } finally {
            port.close()
            poste.oublieUsb(System.currentTimeMillis())
        }
    }

    companion object {
        /** La réponse d'Android à la demande d'accès au récepteur (limitée à cette application). */
        const val ACTION_ACCES = "work.igor.voiture.ACCES_GPS_USB"
        private const val ATTENTE_ACCES_MS = 15_000L
        private const val ESSAI_DEBIT_MS = 4_000L
        private const val REPRISE_MS = 15_000L
        private const val SILENCE_MS = 20_000L
    }
}
