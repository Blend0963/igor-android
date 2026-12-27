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
import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEventFindPhone
import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEventMusicControl
import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEventNotificationControl
import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEventVersionInfo
import nodomain.freeyourgadget.gadgetbridge.devices.garmin.GarminCapability
import nodomain.freeyourgadget.gadgetbridge.model.WeatherSpec
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiDeviceStatus
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiSmartProto.Smart
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.FileTransferHandler
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.FileType
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.FitLocalMessageHandler
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.GarminSupport
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.MessageHandler
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.NotificationsHandler
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.ProtocolBufferHandler
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.agps.AgpsSource
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.communicator.ICommunicator
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.communicator.v1.CommunicatorV1
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.communicator.v2.CommunicatorV2
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.deviceevents.CapabilitiesDeviceEvent
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.deviceevents.FileDownloadedDeviceEvent
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.deviceevents.MaxPacketSizeDeviceEvent
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.deviceevents.NotificationSubscriptionDeviceEvent
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.deviceevents.WeatherRequestDeviceEvent
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.CurrentTimeRequestMessage
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.DeviceInformationMessage
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.GFDIMessage
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.MusicControlEntityUpdateMessage
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.SetDeviceSettingsMessage
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.SetFileFlagsMessage
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.SupportedFileTypesMessage
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.SystemEventMessage
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.SystemEventMessage.GarminSystemEventType
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.status.FilterStatusMessage
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.status.NotificationSubscriptionStatusMessage
import org.slf4j.LoggerFactory
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiCalendar
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiCore
import work.igor.connect.contrat.AgendaMontre
import work.igor.connect.contrat.CommandeMusique
import work.igor.connect.contrat.FonctionsMontre
import work.igor.connect.contrat.PositionTelephone
import work.igor.connect.contrat.Demande
import work.igor.connect.contrat.FichierMontre
import work.igor.connect.contrat.Meteo
import work.igor.connect.contrat.Musique
import work.igor.connect.contrat.RaisonParcours
import work.igor.connect.contrat.SorteDemande
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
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
    /** Sur son chargeur (état de la batterie du protocole : CHARGING ou FULLY_CHARGED) ; null : inconnu. */
    val enCharge: Boolean? = null,
    /** La version du micrologiciel annoncée à la connexion (DeviceInformation, « 15.20 ») ; null : inconnue. */
    val micrologiciel: String? = null,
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
    /** Les données satellites (AGPS) gardées par Connect, servies aux demandes de la montre ; par défaut, aucune. */
    private val agps: AgpsSource = AgpsSource.NONE,
) {
    private val verrou = Mutex()
    private val sortie = Channel<Any>(Channel.UNLIMITED) // Pair<UUID, ByteArray> ou un repère de vidange
    private val support = Support()
    private val fichiers = FileTransferHandler(support)
    private val protobufs = ProtocolBufferHandler(support)
    internal val notificationsHandler = NotificationsHandler()
    /** Les gestionnaires des messages ; un envoi de météo en FIT y ajoute le sien le temps de l'envoi. */
    private val gestionnaires = CopyOnWriteArrayList<MessageHandler>(listOf(fichiers, protobufs, notificationsHandler))

    private val _etat = MutableStateFlow(EtatSession())
    val etat: StateFlow<EtatSession> = _etat.asStateFlow()
    private val _pouls = MutableSharedFlow<PoulsBrut>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val pouls: Flow<PoulsBrut> = _pouls.asSharedFlow()

    private val _demandes = MutableSharedFlow<Demande>(extraBufferCapacity = 64)
    /**
     * Les appuis sur la montre qui vont à Igor tels quels : trouver le téléphone (5039, 5040), musique (5041) ; et
     * (montre-fin) les demandes d'agenda ou de position que Connect ne peut pas servir seul.
     */
    val demandes: Flow<Demande> = _demandes.asSharedFlow()

    private val _meteoDemandee = MutableSharedFlow<Boolean>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    /** La montre a demandé la météo (HTTP ou FIT 5014) : true si elle a été servie, false si rien n'était gardé. */
    val meteoDemandee: Flow<Boolean> = _meteoDemandee.asSharedFlow()

    private val _repertoire = MutableStateFlow<List<FichierMontre>>(emptyList())
    /** Le dernier répertoire lu de la montre (diagnostic : type, sous-type, taille, archivé ; aucun nom ni date). */
    val repertoire: StateFlow<List<FichierMontre>> = _repertoire.asStateFlow()
    private val repertoireEnCours = ArrayList<FichierMontre>()

    /** La météo servie à la montre (celle d'Igor, traduite) ; null : les demandes sont refusées. */
    @Volatile private var meteo: WeatherSpec? = null
    private var capacites: Set<GarminCapability> = emptySet()
    /** Les noms des capacités annoncées (ceux de Diagnostic.capacites), pour FonctionsMontre. */
    @Volatile private var nomsCapacites: Set<String> = emptySet()

    // montre-fin, § 4 : l'agenda et la position donnés par Igor, en mémoire seulement.
    @Volatile private var agenda: AgendaMontre? = null
    @Volatile private var agendaRecu: Long? = null
    @Volatile private var position: PositionTelephone? = null
    @Volatile private var positionPermise = true
    @Volatile private var derniereDemandeAgenda: Long? = null
    @Volatile private var derniereDemandePosition: Long? = null
    private var attenteChercher: CompletableDeferred<Boolean>? = null
    private var taillePaquet = TAILLE_PAQUET_PAR_DEFAUT
    private var envoiMeteo: FitLocalMessageHandler? = null
    private var debutEnvoiMeteo = 0L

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
    private var micrologiciel: String? = null
    private var numeroSerie: Long? = null
    private val ouverture = CompletableDeferred<Ouverture>()

    // La synchronisation en cours (lancée par synchroniser() ou par la montre).
    private var enSynchro = false
    @Volatile private var activiteEnvoi = 0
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
    private var envoiParcours: CompletableDeferred<String?>? = null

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
        // Un envoi de parcours en cours finit d'abord (il a sa propre limite de silence) : jamais deux transferts mêlés.
        while (verrou.withLock { envoiParcours != null && !coupee }) kotlinx.coroutines.delay(500)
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

    /** La météo à servir aux demandes de la montre (null : les refuser, comme avant M2). */
    fun donnerMeteo(m: Meteo?) {
        meteo = m?.let { MeteoGarmin.spec(it) }
    }

    /**
     * Pousse la météo gardée sans demande, en FIT, comme onSendWeather de Gadgetbridge : seulement si la montre annonce
     * WEATHER_CONDITIONS (sinon elle la demandera en HTTP). Rend true si l'envoi est parti.
     */
    suspend fun pousserMeteo(): Boolean {
        val parti = verrou.withLock {
            if (coupee || !ouverte) return false
            envoyerMeteoFit()
        }
        vider()
        return parti
    }

    /** Ce qui joue sur le téléphone, comme onSetMusicInfo puis onSetMusicState et onSetPhoneVolume de Gadgetbridge. */
    suspend fun musique(m: Musique) {
        verrou.withLock {
            if (coupee || !ouverte) return
            val info = LinkedHashMap<MusicControlEntityUpdateMessage.MusicEntity, String>()
            info[MusicControlEntityUpdateMessage.TRACK.ARTIST] = court(m.artiste)
            info[MusicControlEntityUpdateMessage.TRACK.ALBUM] = court(m.album)
            info[MusicControlEntityUpdateMessage.TRACK.TITLE] = court(m.titre)
            info[MusicControlEntityUpdateMessage.TRACK.DURATION] = (m.dureeS ?: 0).coerceAtLeast(0).toString()
            support.envoyer(MusicControlEntityUpdateMessage(info))
            val etat = LinkedHashMap<MusicControlEntityUpdateMessage.MusicEntity, String>()
            val position = (m.positionS ?: 0).coerceAtLeast(0).toFloat()
            etat[MusicControlEntityUpdateMessage.PLAYER.PLAYBACK_INFO] = if (m.lecture) {
                String.format(Locale.ROOT, "%d,%.1f,%.3f", 1, 1.0f, position)
            } else {
                String.format(Locale.ROOT, "%d,%.1f,%.3f", 0, 0f, position)
            }
            m.volume?.let {
                etat[MusicControlEntityUpdateMessage.PLAYER.VOLUME] = String.format(Locale.ROOT, "%.2f", it.coerceIn(0, 100) / 100f)
            }
            support.envoyer(MusicControlEntityUpdateMessage(etat))
        }
        vider()
    }

    /** Arrête la session (sans fermer la liaison Bluetooth, qui appartient au lot D). */
    // ---------- Envoyer un parcours ----------

    /**
     * Envoie un parcours (un FIT déjà relu) à la montre. Rend null s'il est arrivé, sinon une raison de
     * [RaisonParcours]. Seulement si la montre annonce [GarminCapability.COURSE_DOWNLOAD] ; un envoi à la fois ; une
     * synchronisation en cours est attendue tant qu'elle avance (2 min de silence au plus). 30 s sans nouvelle de la montre : coupure, et l'envoi
     * suivant repart du début. Le type de fichier est fixé ici (parcours) et vérifié encore par FileTransferHandler.
     */
    suspend fun envoyerParcours(fit: ByteArray, progres: (Int) -> Unit): String? =
        envoyerFichier(fit, FileType.FILETYPE.COURSES, { GarminCapability.COURSE_DOWNLOAD in capacites }, progres)

    /**
     * montre-fin, § 4 : des points (un FIT Locations déjà relu), comme un parcours ; seulement si la montre annonce
     * WAYPOINT_TRANSFER ou EXPLORE_SYNC (FonctionsMontre.points). Rend null s'ils sont arrivés, sinon une RaisonParcours.
     */
    suspend fun envoyerPoints(fit: ByteArray): String? =
        envoyerFichier(fit, FileType.FILETYPE.LOCATION, { FonctionsMontre.points(nomsCapacites) }) {}

    /**
     * montre-fin, § 4 : des réglages (un FIT Settings déjà relu : les alarmes), comme un parcours ; seulement si la
     * montre a annoncé ses capacités sans REALTIME_SETTINGS (FonctionsMontre.alarmes, la règle de Gadgetbridge).
     */
    suspend fun envoyerReglages(fit: ByteArray): String? =
        envoyerFichier(fit, FileType.FILETYPE.SETTINGS, { FonctionsMontre.alarmes(nomsCapacites) }) {}

    /**
     * montre-fin, § 4 : faire sonner la montre ([actif]) ou l'arrêter, comme onFindDevice de Gadgetbridge (protobuf
     * FindMyWatchService, 60 s). Seulement si elle annonce FIND_MY_WATCH. Rend null si la montre l'a pris (ou n'a pas
     * répondu en [DELAI_CHERCHER] : rien ne dit qu'elle répond toujours), sinon une RaisonParcours.
     */
    suspend fun chercher(actif: Boolean): String? {
        val attente = verrou.withLock {
            when {
                coupee || !ouverte -> return RaisonParcours.MONTRE_ABSENTE
                !FonctionsMontre.trouver(nomsCapacites) -> return RaisonParcours.NON_PRIS
            }
            attenteChercher?.complete(true)
            CompletableDeferred<Boolean>().also {
                attenteChercher = it
                support.envoyer(protobufs.prepareFindMyWatch(actif))
            }
        }
        vider()
        val ok = withTimeoutOrNull(DELAI_CHERCHER) { attente.await() } ?: true
        verrou.withLock { if (attenteChercher === attente) attenteChercher = null }
        return when {
            coupee -> RaisonParcours.COUPURE
            ok -> null
            else -> RaisonParcours.MONTRE_REFUSE
        }
    }

    /** montre-fin, § 4 : l'agenda d'Igor à donner aux demandes de la montre (null : aucun). Mémoire seulement. */
    fun donnerAgenda(a: AgendaMontre?) {
        agenda = a
        agendaRecu = a?.let { horloge() }
    }

    /**
     * montre-fin, § 4 : la position du téléphone à donner quand la montre la demande ; [permise] faux (réglage
     * éteint) : la montre n'en reçoit aucune et Igor n'est plus sollicité. Mémoire seulement, jamais au journal.
     */
    fun donnerPosition(p: PositionTelephone?, permise: Boolean) {
        position = if (permise) p else null
        positionPermise = permise
    }

    /**
     * Le cœur commun des envois de fichiers à la montre (parcours, points, réglages) : [accepte] dit si la montre
     * annonce la capacité voulue (lu sous le verrou).
     */
    private suspend fun envoyerFichier(fit: ByteArray, type: FileType.FILETYPE, accepte: () -> Boolean, progres: (Int) -> Unit): String? {
        var silence = 0L
        var vuSynchro = activite
        var fin: CompletableDeferred<String?>? = null
        while (fin == null) {
            val refus: String? = verrou.withLock {
                when {
                    coupee || !ouverte -> RaisonParcours.MONTRE_ABSENTE
                    !accepte() -> RaisonParcours.NON_PRIS
                    envoiParcours != null -> RaisonParcours.OCCUPE
                    enSynchro || fichiers.isDownloading -> null
                    else -> {
                        val d = CompletableDeferred<String?>()
                        envoiParcours = d
                        support.envoyer(fichiers.initiateUpload(fit, type, object : FileTransferHandler.UploadListener {
                            override fun onProgress(percentage: Int) {
                                activite++
                                activiteEnvoi++
                                runCatching { progres(percentage) }
                            }

                            override fun onComplete(success: Boolean) {
                                d.complete(if (success) null else RaisonParcours.MONTRE_REFUSE)
                                support.envoyer(fichiers.takeDeferredFilter())
                            }
                        }))
                        fin = d
                        null
                    }
                }
            }
            if (refus != null) return refus
            if (fin == null) {
                // Une synchronisation qui avance est attendue jusqu'au bout ; muette trop longtemps : occupé.
                if (activite != vuSynchro) { vuSynchro = activite; silence = 0 }
                if (silence >= DELAI_ATTENTE_SYNCHRO) return RaisonParcours.OCCUPE
                kotlinx.coroutines.delay(500)
                silence += 500
            }
        }
        val attendu = fin!!
        var r: String? = null
        var fini = false
        while (!fini) {
            // Seuls les accusés de l'envoi comptent : le pouls, la musique ou la météo ne le tiennent pas en vie.
            val vu = activiteEnvoi
            val issue = withTimeoutOrNull(DELAI_ENVOI_SILENCE) { attendu.await() }
            when {
                attendu.isCompleted -> { r = issue; fini = true }
                activiteEnvoi == vu -> { r = RaisonParcours.COUPURE; fini = true }
            }
        }
        verrou.withLock {
            if (r != null) {
                attendu.complete(r)
                fichiers.abandonUpload()
            }
            envoiParcours = null
        }
        vider()
        LOG.info(if (r == null) "Fichier envoyé à la montre ({})" else "Fichier refusé ({}) : {}", type, r)
        return r
    }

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
        envoiParcours?.complete(RaisonParcours.COUPURE)
        attenteChercher?.complete(false)
        sortie.close()
    }

    private fun debuterSynchro() {
        enSynchro = true
        repertoireLu = false
        recus = 0
        misDeCote = 0
    }

    private fun terminerSynchro(envoyerFin: Boolean): Bilan {
        if (envoyerFin) support.envoyer(SystemEventMessage(GarminSystemEventType.SYNC_COMPLETE, 0)) else fichiers.abandonDownload()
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

    /**
     * Sous le verrou : la météo gardée en FIT (GarminSupport.sendWeatherConditions de Gadgetbridge), si la montre a
     * WEATHER_CONDITIONS. Un seul envoi à la fois ; un envoi resté sans réponse plus de [DELAI_ENVOI_METEO] est remplacé.
     */
    private fun envoyerMeteoFit(): Boolean {
        val spec = meteo ?: return false
        if (GarminCapability.WEATHER_CONDITIONS !in capacites) return false
        envoiMeteo?.let { ancien ->
            if (ancien in gestionnaires && horloge() - debutEnvoiMeteo < DELAI_ENVOI_METEO) return false
            gestionnaires.remove(ancien)
        }
        val envoi = FitLocalMessageHandler(support, MeteoFit.encoder(spec), taillePaquet)
        gestionnaires.add(envoi)
        envoiMeteo = envoi
        debutEnvoiMeteo = horloge()
        support.envoyer(envoi.init())
        return true
    }

    /** Un texte de musique pour la montre : 90 octets UTF-8 au plus, sans couper un caractère. */
    private fun court(texte: String?): String {
        var t = texte ?: return ""
        while (t.toByteArray(Charsets.UTF_8).size > TEXTE_MUSIQUE_MAX) t = t.dropLast(1)
        if (t.isNotEmpty() && Character.isHighSurrogate(t.last())) t = t.dropLast(1)
        return t
    }

    /** Comme completeInitialization de Gadgetbridge (sans la liste des applications ni les réglages temps réel). */
    private fun terminerInitialisation() {
        support.envoyer(SupportedFileTypesMessage())
        // Comme Gadgetbridge : la météo allumée (Igor Connect la sert lui-même, sans Internet), pas ses alertes.
        support.envoyer(SetDeviceSettingsMessage(linkedMapOf<SetDeviceSettingsMessage.GarminDeviceSetting, Any>(
            SetDeviceSettingsMessage.GarminDeviceSetting.AUTO_UPLOAD_ENABLED to true,
            SetDeviceSettingsMessage.GarminDeviceSetting.WEATHER_CONDITIONS_ENABLED to true,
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

    /**
     * La clé d'un fichier : sous-type, index, date de la montre (secondes) et taille. La taille compte : un fichier lu
     * pendant que la montre l'écrivait encore (un sommeil en cours de nuit) garde son index et sa date, et sans elle il
     * serait pris pour « déjà reçu » une fois complet.
     */
    private fun cle(e: FileTransferHandler.DirectoryEntry): String =
        "${e.filetype.subType}-${e.fileIndex}-${(e.fileDate?.time ?: 0L) / 1000}-${e.fileSize.toLong() and 0xFFFFFFFFL}"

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
                capacites = evenement.capabilities.toSet()
                nomsCapacites = capacites.map { it.name }.toSet()
                terminerInitialisation()
                val capacites = evenement.capabilities.map { it.name }.toSet()
                _etat.update {
                    it.copy(connectee = true, nom = nom, protocole = protocole, numeroSerie = numeroSerie, micrologiciel = micrologiciel)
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
                taillePaquet = evenement.maxPacketSize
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
            is GBDeviceEventBatteryInfo -> _etat.update {
                it.copy(
                    batterie = if (evenement.level >= 0) evenement.level.toInt() else it.batterie,
                    enCharge = evenement.charging ?: it.enCharge,
                )
            }
            is GBDeviceEventVersionInfo -> {
                micrologiciel = evenement.fwVersion?.takeIf { it.isNotBlank() && it != "N/A" }?.take(MICROLOGICIEL_MAX)
                if (ouverte) _etat.update { it.copy(micrologiciel = micrologiciel) }
            }
            is GBDeviceEventNotificationControl, is GBDeviceEventCallControl -> controles.tryEmit(evenement)
            is WeatherRequestDeviceEvent -> _meteoDemandee.tryEmit(envoyerMeteoFit())
            is GBDeviceEventFindPhone -> when (evenement.event) {
                GBDeviceEventFindPhone.Event.START, GBDeviceEventFindPhone.Event.START_VIBRATE ->
                    _demandes.tryEmit(Demande(SorteDemande.TrouverTelephone))
                GBDeviceEventFindPhone.Event.STOP -> _demandes.tryEmit(Demande(SorteDemande.TrouverTelephoneFin))
                else -> Unit
            }
            is GBDeviceEventMusicControl -> commandeMusique(evenement.event)?.let {
                _demandes.tryEmit(Demande(SorteDemande.Musique, action = it))
            }
            else -> Unit
        }
    }

    private fun commandeMusique(e: GBDeviceEventMusicControl.Event?): String? = when (e) {
        GBDeviceEventMusicControl.Event.PLAYPAUSE -> CommandeMusique.BASCULE
        GBDeviceEventMusicControl.Event.PLAY -> CommandeMusique.LECTURE
        GBDeviceEventMusicControl.Event.PAUSE -> CommandeMusique.PAUSE
        GBDeviceEventMusicControl.Event.NEXT -> CommandeMusique.SUIVANT
        GBDeviceEventMusicControl.Event.PREVIOUS -> CommandeMusique.PRECEDENT
        GBDeviceEventMusicControl.Event.VOLUMEUP -> CommandeMusique.VOLUME_PLUS
        GBDeviceEventMusicControl.Event.VOLUMEDOWN -> CommandeMusique.VOLUME_MOINS
        else -> null // avance et retour rapides : pas dans le contrat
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
            _repertoire.value = repertoireEnCours.toList()
            repertoireEnCours.clear()
        }

        override fun onDirectoryEntry(dataType: Int, subType: Int, size: Int, flags: Int) {
            if (repertoireEnCours.size >= REPERTOIRE_MAX) return
            repertoireEnCours += FichierMontre(dataType, subType, size.toLong() and 0xFFFFFFFFL, archive = flags and DRAPEAU_ARCHIVE != 0)
        }


        override fun onRealtimeHeartRate(type: Int, heartRate: Int, resting: Int) {
            _pouls.tryEmit(PoulsBrut(horloge(), heartRate, resting.takeIf { it in 1..254 }))
        }

        override fun unregisterHandler(handler: MessageHandler) {
            gestionnaires.remove(handler)
            if (handler === envoiMeteo) envoiMeteo = null
        }

        override fun getWeatherSpec(): WeatherSpec? = meteo

        override fun getAgpsSource(): AgpsSource = agps

        override fun onWeatherRequested(served: Boolean) {
            _meteoDemandee.tryEmit(served)
        }

        override fun onCalendarEventsRequest(request: GdiCalendar.CalendarEventsRequest): GdiCalendar.CalendarEventsResponse {
            val t = horloge()
            if (FonctionsMontre.agenda(nomsCapacites)) {
                // Pas d'agenda, ou un vieux : Igor est prévenu (au plus une fois par 10 min) ; la réponse part tout de suite.
                val recu = agendaRecu
                val vieux = recu == null || t - recu > MontreFinGarmin.AGENDA_VIEUX_MS
                if (vieux && derniereDemandeAgenda.let { it == null || t - it >= DEMANDE_AGENDA_MS }) {
                    derniereDemandeAgenda = t
                    _demandes.tryEmit(Demande(SorteDemande.Agenda))
                }
            }
            LOG.info("La montre demande l'agenda")
            return MontreFinGarmin.reponseAgenda(request, agenda, nomsCapacites, t)
        }

        override fun onLocationRequest(): GdiCore.GetLocationResponse {
            val t = horloge()
            val r = MontreFinGarmin.reponsePosition(position, positionPermise, nomsCapacites, t)
            if (r.status == GdiCore.GetLocationResponse.Status.TRY_AGAIN_LATER &&
                derniereDemandePosition.let { it == null || t - it >= DEMANDE_POSITION_MS }) {
                derniereDemandePosition = t
                _demandes.tryEmit(Demande(SorteDemande.Position))
            }
            LOG.info("La montre demande la position : {}", r.status)
            return r
        }

        override fun onFindMyWatchResponse(ok: Boolean) {
            attenteChercher?.complete(ok)
            attenteChercher = null
        }
    }

    private companion object {
        val LOG = LoggerFactory.getLogger(Session::class.java)
        const val DELAI_OUVERTURE = 30_000L
        const val DELAI_INACTIVITE = 60_000L
        const val DELAI_DIRECT = 10_000L
        const val DELAI_HEURE = 10_000L
        const val DELAI_VIDANGE = 30_000L
        const val DELAI_ENVOI_METEO = 60_000L
        /** Sans nouvelle de la montre pendant un envoi de parcours : coupure. */
        const val DELAI_ENVOI_SILENCE = 30_000L
        const val DELAI_ATTENTE_SYNCHRO = 120_000L
        /** Comme Gadgetbridge avant que la montre donne la sienne (DeviceInformation). */
        const val TAILLE_PAQUET_PAR_DEFAUT = 375
        const val TEXTE_MUSIQUE_MAX = 90
        const val MICROLOGICIEL_MAX = 40
        /** Le drapeau « archivé » d'une entrée du répertoire (SetFileFlagsMessage.FileFlags.ARCHIVE). */
        const val DRAPEAU_ARCHIVE = 0x10
        const val REPERTOIRE_MAX = 500
        const val DELAI_CHERCHER = 10_000L
        const val DEMANDE_AGENDA_MS = 10 * 60_000L
        const val DEMANDE_POSITION_MS = 60_000L
    }
}
