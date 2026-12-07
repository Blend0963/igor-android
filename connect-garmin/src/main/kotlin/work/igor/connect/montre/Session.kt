// Igor Connect (AGPL-3.0, voir LICENSE) : la session avec la montre Garmin, sans Android.
// Elle tient le rôle de GarminSupport de Gadgetbridge (commit 87c7c32) : même ordre de traitement des messages
// (gestionnaires, accusé, réponse, suite, événements, file des téléchargements), mêmes messages d'initialisation.
// Ce qui touchait Android, la base ou les préférences est remplacé par Gatt (lot D), Rangement et l'état exposé.
package work.igor.connect.montre

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEvent
import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEventBatteryInfo
import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEventCallControl
import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEventNotificationControl
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiDeviceStatus
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiSmartProto.Smart
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.FileTransferHandler
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.FileType
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.GarminSupport
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.MessageHandler
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.NotificationsHandler
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.ProtocolBufferHandler
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.communicator.ICommunicator
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.communicator.v1.CommunicatorV1
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.communicator.v2.CommunicatorV2
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.deviceevents.CapabilitiesDeviceEvent
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.deviceevents.FileDownloadedDeviceEvent
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.deviceevents.MaxPacketSizeDeviceEvent
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.deviceevents.NotificationSubscriptionDeviceEvent
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.CurrentTimeRequestMessage
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.DeviceInformationMessage
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.GFDIMessage
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.SetDeviceSettingsMessage
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.SetFileFlagsMessage
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.SupportedFileTypesMessage
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.SystemEventMessage
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.SystemEventMessage.GarminSystemEventType
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.status.FilterStatusMessage
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.status.NotificationSubscriptionStatusMessage
import org.slf4j.LoggerFactory
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

/**
 * La liaison Bluetooth avec la montre, fournie par le lot D sur Android et par FausseMontre dans les essais.
 * [recus] : les notifications de toutes les caractéristiques auxquelles l'application est abonnée ; le flux qui se
 * termine (ou une exception de [ecrire]) veut dire que la liaison est coupée. [caracteristiques] : celles que la montre
 * offre (pour choisir entre le protocole V2 et V1). Une écriture à la fois, dans l'ordre.
 */
interface Gatt {
    suspend fun ecrire(caracteristique: UUID, octets: ByteArray)
    val recus: Flow<Pair<UUID, ByteArray>>
    val mtu: Int
    val caracteristiques: Set<UUID>
}

/**
 * Où vont les fichiers reçus. [garder] reçoit pour [nom] la clé du fichier (« sous-type-index-date de la montre en
 * secondes », par exemple « 4-12-1796003600 ») et pour [type] le sous-type FIT (4 activité, 32 suivi, 49 sommeil…) ;
 * il lève une exception s'il n'a pas pu garder le fichier, qui reste alors sur la montre. [dejaRecu] reconnaît la clé.
 */
interface Rangement {
    fun garder(nom: String, type: Int, octets: ByteArray): String
    fun dejaRecu(cle: String): Boolean
}

sealed interface Ouverture {
    /** [protocole] : 2 (multilink, pouls en direct possible) ou 1. [capacites] : les noms des capacités Garmin. */
    data class Ok(val nom: String, val protocole: Int, val capacites: Set<String>) : Ouverture
    data class Echec(val raison: String) : Ouverture
}

data class Bilan(val recus: Int, val misDeCote: Int)

/** Une mesure du pouls en direct ; [repos] est null quand la montre ne le donne pas (0 ou 255). */
data class PoulsBrut(val t: Long, val bpm: Int, val repos: Int?)

data class EtatSession(
    val connectee: Boolean = false,
    val batterie: Int? = null,
    val nom: String? = null,
    val protocole: Int? = null,
    val direct: Boolean = false,
    /** Le numéro de série de la montre (pour le Lecteur FIT et l'identifiant des séances). */
    val numeroSerie: Long? = null,
)

/**
 * Une session par connexion : après une coupure, le lot D en crée une nouvelle (la synchronisation reprend alors là où
 * elle s'était arrêtée, puisque seuls les fichiers rangés sont archivés sur la montre).
 */
class Session(
    private val gatt: Gatt,
    private val horloge: () -> Long,
    private val rangement: Rangement,
    internal val scope: CoroutineScope,
) {
    private val verrou = Mutex()
    private val sortie = Channel<Any>(Channel.UNLIMITED) // Pair<UUID, ByteArray> ou un repère de vidange
    private val support = Support()
    private val fichiers = FileTransferHandler(support)
    private val protobufs = ProtocolBufferHandler(support)
    internal val notificationsHandler = NotificationsHandler()
    private val gestionnaires: List<MessageHandler> = listOf(fichiers, protobufs, notificationsHandler)

    private val _etat = MutableStateFlow(EtatSession())
    val etat: StateFlow<EtatSession> = _etat.asStateFlow()
    private val _pouls = MutableSharedFlow<PoulsBrut>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val pouls: Flow<PoulsBrut> = _pouls.asSharedFlow()

    /** Pour Notifications : la montre est-elle abonnée (5036) ? */
    internal val abonnement = MutableStateFlow(false)
    /** Pour Notifications : les appuis sur la montre (notifications et appels). */
    internal val controles = MutableSharedFlow<GBDeviceEvent>(extraBufferCapacity = 64)

    private var communicateur: ICommunicator? = null
    private var lecture: Job? = null
    private var ecriture: Job? = null
    private var demarree = false
    private var ouverte = false
    @Volatile private var coupee = false
    private var premiereConnexion = false
    private var protocole = 0
    private var nom: String? = null
    private var numeroSerie: Long? = null
    private val ouverture = CompletableDeferred<Ouverture>()

    // La synchronisation en cours (lancée par synchroniser() ou par la montre).
    private var enSynchro = false
    private var repertoireLu = false
    private val aTelecharger = ArrayDeque<FileTransferHandler.DirectoryEntry>()
    private var courant: FileTransferHandler.DirectoryEntry? = null
    @Volatile private var recus = 0
    @Volatile private var misDeCote = 0
    private var finSynchro: CompletableDeferred<Bilan>? = null
    @Volatile private var activite = 0L

    private var attenteDirect: CompletableDeferred<Boolean>? = null
    private var cibleDirect = false
    private var attenteHeure: CompletableDeferred<Unit>? = null

    /** Ouvre la session : canaux, informations, configuration, puis l'initialisation de Gadgetbridge. */
    suspend fun ouvrir(premiereConnexion: Boolean = false): Ouverture {
        check(!demarree) { "session déjà ouverte" }
        demarree = true
        this.premiereConnexion = premiereConnexion
        val caracteristiques = gatt.caracteristiques
        val choisi = verrou.withLock {
            val v2 = CommunicatorV2(support).apply { onMtuChanged(gatt.mtu) }
            if (v2.initializeDevice(caracteristiques)) {
                protocole = 2
                v2
            } else {
                val v1 = CommunicatorV1(support).apply { onMtuChanged(gatt.mtu) }
                if (v1.initializeDevice(caracteristiques)) {
                    protocole = 1
                    v1
                } else {
                    null
                }
            }
        }
        if (choisi == null) {
            coupure("la montre n'offre pas le service Garmin attendu")
            return ouverture.await()
        }
        communicateur = choisi
        LOG.info("Ouverture de la session (protocole {})", protocole)
        lancer()
        val resultat = withTimeoutOrNull(DELAI_OUVERTURE) { ouverture.await() }
            ?: Ouverture.Echec("la montre ne répond pas")
        if (resultat is Ouverture.Echec) fermer()
        return resultat
    }

    /** Récupère les fichiers FIT nouveaux de la montre ; chaque fichier rangé est ensuite archivé sur la montre. */
    suspend fun synchroniser(): Bilan {
        val fin = verrou.withLock {
            if (coupee || !ouverte) return Bilan(0, 0)
            finSynchro ?: CompletableDeferred<Bilan>().also {
                finSynchro = it
                if (!enSynchro) {
                    debuterSynchro()
                    support.envoyer(demandeBatterie())
                    support.envoyer(fichiers.initiateDownload())
                }
            }
        }
        var bilan: Bilan? = null
        while (bilan == null) {
            val vu = activite
            bilan = withTimeoutOrNull(DELAI_INACTIVITE) { fin.await() }
            if (bilan == null && activite == vu) {
                LOG.warn("Synchronisation abandonnée : la montre ne répond plus")
                bilan = verrou.withLock { terminerSynchro(envoyerFin = false) }
            }
        }
        vider()
        LOG.info("Synchronisation : {} reçu(s), {} mis de côté", bilan.recus, bilan.misDeCote)
        return bilan
    }

    /** Ouvre ou ferme le canal du pouls en direct (V2 seulement) ; rend true si la montre l'a fait. */
    suspend fun direct(actif: Boolean): Boolean {
        val attente = verrou.withLock {
            val v2 = communicateur as? CommunicatorV2 ?: return false
            if (coupee || !ouverte) return false
            if (v2.isRealtimeHeartRateEnabled() == actif) {
                _etat.update { it.copy(direct = actif) }
                return true
            }
            attenteDirect?.complete(false)
            cibleDirect = actif
            v2.onEnableRealtimeHeartRateMeasurement(actif)
            CompletableDeferred<Boolean>().also { attenteDirect = it }
        }
        return withTimeoutOrNull(DELAI_DIRECT) { attente.await() } ?: false
    }

    /** Remet la montre à l'heure de [horloge] (TIME_UPDATED ; la montre demande alors l'heure, 5052). */
    suspend fun mettreHeure() {
        val attente = verrou.withLock {
            if (coupee || !ouverte) return
            CompletableDeferred<Unit>().also {
                attenteHeure = it
                support.envoyer(SystemEventMessage(GarminSystemEventType.TIME_UPDATED, 0))
            }
        }
        withTimeoutOrNull(DELAI_HEURE) { attente.await() }
        vider()
    }

    /** Arrête la session (sans fermer la liaison Bluetooth, qui appartient au lot D). */
    fun fermer() {
        coupure("session fermée")
        lecture?.cancel()
        ecriture?.cancel()
    }

    // ---------- Pour Notifications ----------

    /** Fait préparer un message par le gestionnaire des notifications et l'envoie, puis attend qu'il soit écrit. */
    internal suspend fun avecNotifications(bloc: (NotificationsHandler) -> GFDIMessage?) {
        verrou.withLock {
            if (!coupee) support.envoyer(bloc(notificationsHandler))
        }
        vider()
    }

    // ---------- Fonctionnement ----------

    private fun lancer() {
        ecriture = scope.launch {
            try {
                for (element in sortie) {
                    if (element is CompletableDeferred<*>) {
                        @Suppress("UNCHECKED_CAST")
                        (element as CompletableDeferred<Unit>).complete(Unit)
                    } else if (!coupee) {
                        @Suppress("UNCHECKED_CAST")
                        val ecrit = element as Pair<UUID, ByteArray>
                        gatt.ecrire(ecrit.first, ecrit.second)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LOG.warn("Écriture impossible : {}", e.javaClass.simpleName)
                coupure("écriture impossible")
            } finally {
                // Les repères de vidange restés en file ne doivent pas faire attendre.
                while (true) {
                    val reste = sortie.tryReceive().getOrNull() ?: break
                    (reste as? CompletableDeferred<*>)?.cancel()
                }
            }
        }
        lecture = scope.launch {
            try {
                gatt.recus.collect { (caracteristique, octets) ->
                    verrou.withLock { recevoir(caracteristique, octets) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LOG.warn("Lecture interrompue : {}", e.javaClass.simpleName)
            } finally {
                coupure("liaison perdue")
            }
        }
    }

    /** Attend que tout ce qui est en file soit écrit (ou que la liaison soit coupée). */
    private suspend fun vider() {
        val repere = CompletableDeferred<Unit>()
        if (sortie.trySend(repere).isSuccess) {
            withTimeoutOrNull(DELAI_VIDANGE) {
                try {
                    repere.await()
                } catch (e: CancellationException) {
                    if (!repere.isCancelled) throw e
                }
            }
        }
    }

    private fun recevoir(caracteristique: UUID, octets: ByteArray) {
        activite++
        val com = communicateur ?: return
        try {
            com.onCharacteristicChanged(caracteristique, octets)
        } catch (e: Exception) {
            LOG.warn("Message de la montre ignoré : {}", e.javaClass.simpleName)
        }
        verifierDirect()
    }

    private fun verifierDirect() {
        val v2 = communicateur as? CommunicatorV2 ?: return
        val ouvert = v2.isRealtimeHeartRateEnabled()
        if (_etat.value.direct != ouvert) _etat.update { it.copy(direct = ouvert) }
        val attente = attenteDirect ?: return
        if (ouvert == cibleDirect) {
            attenteDirect = null
            attente.complete(true)
        }
    }

    private fun coupure(raison: String) {
        if (coupee) return
        coupee = true
        LOG.info("Session arrêtée : {}", raison)
        _etat.update { it.copy(connectee = false, direct = false) }
        ouverture.complete(Ouverture.Echec(raison))
        finSynchro?.complete(Bilan(recus, misDeCote))
        attenteDirect?.complete(false)
        attenteHeure?.complete(Unit)
        sortie.close()
    }

    private fun debuterSynchro() {
        enSynchro = true
        repertoireLu = false
        recus = 0
        misDeCote = 0
    }

    private fun terminerSynchro(envoyerFin: Boolean): Bilan {
        if (envoyerFin) support.envoyer(SystemEventMessage(GarminSystemEventType.SYNC_COMPLETE, 0))
        enSynchro = false
        aTelecharger.clear()
        courant = null
        val bilan = Bilan(recus, misDeCote)
        finSynchro?.complete(bilan)
        finSynchro = null
        return bilan
    }

    private fun demandeBatterie(): GFDIMessage? = protobufs.prepareProtobufRequest(
        Smart.newBuilder().setDeviceStatusService(
            GdiDeviceStatus.DeviceStatusService.newBuilder().setRemoteDeviceBatteryStatusRequest(
                GdiDeviceStatus.RemoteDeviceBatteryStatusRequest.newBuilder()
            )
        ).build()
    )

    /** Comme completeInitialization de Gadgetbridge (sans la liste des applications ni les réglages temps réel). */
    private fun terminerInitialisation() {
        support.envoyer(SupportedFileTypesMessage())
        // Gadgetbridge allume aussi la météo ; Igor Connect n'en donne pas (les requêtes web sont refusées).
        support.envoyer(SetDeviceSettingsMessage(linkedMapOf<SetDeviceSettingsMessage.GarminDeviceSetting, Any>(
            SetDeviceSettingsMessage.GarminDeviceSetting.AUTO_UPLOAD_ENABLED to true,
            SetDeviceSettingsMessage.GarminDeviceSetting.WEATHER_CONDITIONS_ENABLED to false,
            SetDeviceSettingsMessage.GarminDeviceSetting.WEATHER_ALERTS_ENABLED to false,
        )))
        support.envoyer(SystemEventMessage(GarminSystemEventType.TIME_UPDATED, 0))
        support.envoyer(SystemEventMessage(GarminSystemEventType.SYNC_READY, 0))
        support.envoyer(demandeBatterie())
        if (premiereConnexion) {
            support.envoyer(SystemEventMessage(GarminSystemEventType.PAIR_COMPLETE, 0))
            support.envoyer(SystemEventMessage(GarminSystemEventType.SYNC_COMPLETE, 0))
            support.envoyer(SystemEventMessage(GarminSystemEventType.SETUP_WIZARD_COMPLETE, 0))
        }
    }

    /** La clé d'un fichier : sous-type, index et date de la montre (secondes). */
    private fun cle(e: FileTransferHandler.DirectoryEntry): String =
        "${e.filetype.subType}-${e.fileIndex}-${(e.fileDate?.time ?: 0L) / 1000}"

    /** Comme processDownloadQueue de Gadgetbridge : un fichier à la fois, puis la fin de la synchronisation. */
    private fun suiteDesTelechargements() {
        if (courant == null) {
            while (aTelecharger.isNotEmpty()) {
                val entree = aTelecharger.removeFirst()
                val deja = try {
                    rangement.dejaRecu(cle(entree))
                } catch (e: Exception) {
                    false
                }
                if (deja) {
                    // Comme Gadgetbridge : déjà reçu, il est archivé sans être redemandé.
                    support.envoyer(SetFileFlagsMessage(entree.fileIndex, SetFileFlagsMessage.FileFlags.ARCHIVE))
                    continue
                }
                courant = entree
                support.envoyer(fichiers.downloadDirectoryEntry(entree))
                return
            }
        }
        if (enSynchro && repertoireLu && courant == null && aTelecharger.isEmpty() && !fichiers.isDownloading()) {
            terminerSynchro(envoyerFin = true)
        }
    }

    private fun ranger(entree: FileTransferHandler.DirectoryEntry, octets: ByteArray) {
        courant = null
        try {
            rangement.garder(cle(entree), entree.filetype.subType, octets)
        } catch (e: Exception) {
            misDeCote++
            LOG.warn("Fichier reçu mais pas rangé, laissé sur la montre : {}", e.javaClass.simpleName)
            return
        }
        recus++
        LOG.info("Fichier reçu et rangé")
        support.envoyer(SetFileFlagsMessage(entree.fileIndex, SetFileFlagsMessage.FileFlags.ARCHIVE))
    }

    private fun evaluer(evenement: GBDeviceEvent) {
        when (evenement) {
            is CapabilitiesDeviceEvent -> {
                if (ouverte) return
                ouverte = true
                terminerInitialisation()
                val capacites = evenement.capabilities.map { it.name }.toSet()
                _etat.update {
                    it.copy(connectee = true, nom = nom, protocole = protocole, numeroSerie = numeroSerie)
                }
                ouverture.complete(Ouverture.Ok(nom ?: "Garmin", protocole, capacites))
            }
            is NotificationSubscriptionDeviceEvent -> {
                notificationsHandler.setEnabled(evenement.enable)
                support.envoyer(NotificationSubscriptionStatusMessage(
                    GFDIMessage.Status.ACK,
                    NotificationSubscriptionStatusMessage.NotificationStatus.ENABLED,
                    evenement.enable,
                    0,
                ))
                abonnement.value = evenement.enable
            }
            is MaxPacketSizeDeviceEvent -> {
                fichiers.setMaxPacketSize(evenement.maxPacketSize)
                protobufs.setMaxPacketSize(evenement.maxPacketSize)
            }
            is FileDownloadedDeviceEvent -> {
                val entree = evenement.directoryEntry
                if (entree != null && entree.filetype == FileType.FILETYPE.DIRECTORY) {
                    LOG.warn("Répertoire de la montre illisible")
                    repertoireLu = true
                } else {
                    LOG.warn("Fichier mal reçu, laissé sur la montre")
                    misDeCote++
                    courant = null
                }
            }
            is GBDeviceEventBatteryInfo -> if (evenement.level >= 0) {
                _etat.update { it.copy(batterie = evenement.level.toInt()) }
            }
            is GBDeviceEventNotificationControl, is GBDeviceEventCallControl -> controles.tryEmit(evenement)
            else -> Unit
        }
    }

    /** Ce que les fichiers repris de Gadgetbridge appellent (toujours sous le verrou). */
    private inner class Support : GarminSupport {
        fun envoyer(message: GFDIMessage?) = sendOutgoingMessage("", message)

        override fun onMessage(message: ByteArray?) {
            if (message == null) return // message pas encore complet
            val recu = GFDIMessage.parseIncoming(message) ?: return
            var suite: GFDIMessage? = null
            for (g in gestionnaires) {
                suite = g.handle(recu)
                if (suite != null) break
            }
            if (recu is CurrentTimeRequestMessage) recu.setNowMillis(horloge())
            if (recu is DeviceInformationMessage) {
                nom = recu.deviceName?.takeIf { it.isNotBlank() } ?: recu.bluetoothFriendlyName
                numeroSerie = recu.unitNumber?.toLongOrNull()
            }
            if (recu is FilterStatusMessage && !enSynchro) debuterSynchro() // synchronisation lancée par la montre
            recu.ackBytestream?.let { communicateur?.sendMessage("accusé", it) }
            envoyer(recu)
            envoyer(suite)
            if (recu is CurrentTimeRequestMessage) {
                attenteHeure?.complete(Unit)
                attenteHeure = null
            }
            for (evenement in recu.gbDeviceEvent) evaluer(evenement)
            suiteDesTelechargements()
        }

        override fun write(characteristic: UUID, value: ByteArray) {
            sortie.trySend(characteristic to value)
        }

        override fun sendOutgoingMessage(taskName: String, message: GFDIMessage?) {
            val octets = message?.outgoingMessage ?: return
            communicateur?.sendMessage(taskName, octets)
        }

        override fun evaluateGBDeviceEvent(deviceEvent: GBDeviceEvent) = evaluer(deviceEvent)

        override fun addFileToDownloadList(directoryEntry: FileTransferHandler.DirectoryEntry) {
            if (directoryEntry.filetype?.isFitFile != true) {
                LOG.debug("Fichier non FIT laissé sur la montre")
                return
            }
            if (!enSynchro) { // fichier annoncé par la montre (5009) hors synchronisation
                debuterSynchro()
                repertoireLu = true
            }
            aTelecharger.addLast(directoryEntry)
        }

        override fun onFileDownloadProgress(progress: Int) {
            activite++
        }

        override fun onFileDownloaded(directoryEntry: FileTransferHandler.DirectoryEntry, contents: ByteArray) =
            ranger(directoryEntry, contents)

        override fun onDirectoryParsed() {
            repertoireLu = true
        }

        override fun onRealtimeHeartRate(type: Int, heartRate: Int, resting: Int) {
            _pouls.tryEmit(PoulsBrut(horloge(), heartRate, resting.takeIf { it in 1..254 }))
        }
    }

    private companion object {
        val LOG = LoggerFactory.getLogger(Session::class.java)
        const val DELAI_OUVERTURE = 30_000L
        const val DELAI_INACTIVITE = 60_000L
        const val DELAI_DIRECT = 10_000L
        const val DELAI_HEURE = 10_000L
        const val DELAI_VIDANGE = 30_000L
    }
}
