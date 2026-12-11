// Igor Connect : une fausse montre Garmin pour les essais (AGPL-3.0, voir LICENSE). Copie de connect-garmin/src/test (même fichier).
// Elle joue la montre en suivant le code de Gadgetbridge (commit 87c7c32) : la gestion des canaux ML de
// CommunicatorV2, les trames GFDI des messages repris (5024, 5050, 5002/5004, 5008, 5033 à 5036, 5043/5044, 5052 ;
// M2 : 5011/5012 et 5014 pour la météo, 5039/5040 pour « trouver le téléphone », 5041/5042/5049 pour la musique)
// et les cas de CommunicatorV2Test. Toutes les valeurs (nom, numéro de série, fichiers, pouls, météo) sont inventées.
package work.igor.connect.montre

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import nodomain.freeyourgadget.gadgetbridge.devices.garmin.GarminCapability
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiCalendar
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiCore
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiDeviceStatus
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiFindMyWatch
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiHttp
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiSmartProto.Smart
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.ChecksumCalculator
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.communicator.CobsCoDec
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.RecordData
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.FitDataMessage
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.FitDefinitionMessage
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.GFDIMessage
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.EnumSet
import java.util.UUID

/** Ce que la montre garde d'une connexion à l'autre : ses fichiers et ceux qui sont archivés. */
class EtatMontre {
    class Fichier(val index: Int, val type: Int, val sousType: Int, val dateUnix: Long, val octets: ByteArray)

    val fichiers = mutableListOf<Fichier>()
    val archives = mutableSetOf<Int>()
    /** Les index demandés (DownloadRequest, 0 = le répertoire), toutes connexions confondues. */
    val demandes = mutableListOf<Int>()

    /** [fit] : les octets commencent par un en-tête FIT (14 octets, « .FIT » aux octets 8 à 11), le reste est inventé. */
    fun ajouter(index: Int, sousType: Int = 4, taille: Int = 350, dateUnix: Long = 1_796_000_000L + index * 3600L, fit: Boolean = false): Fichier {
        val octets = ByteArray(taille) { ((it * 7 + index * 13) and 0xff).toByte() }
        if (fit) {
            octets[0] = 14
            ".FIT".toByteArray(Charsets.US_ASCII).copyInto(octets, 8)
        }
        return Fichier(index, 128, sousType, dateUnix, octets).also { fichiers += it }
    }
}

class FausseMontre(
    val etat: EtatMontre = EtatMontre(),
    val v1: Boolean = false,
    override val mtu: Int = 247,
    /** Des capacités en plus de celles de base (WEATHER_CONDITIONS pour la météo en FIT, par exemple). */
    val capacitesEnPlus: Set<GarminCapability> = emptySet(),
    /** L'état de la batterie donné avec son niveau (CHARGING sur le chargeur, par exemple) ; null : la montre ne le dit pas. */
    val etatBatterie: GdiDeviceStatus.RemoteDeviceBatteryStatusBatteryStatus? = null,
) : Gatt {
    /** Une trame GFDI reçue de l'application : son type et sa charge (sans taille ni CRC). */
    class Trame(val type: Int, val charge: ByteArray) {
        fun lecteur(): ByteBuffer = ByteBuffer.wrap(charge).order(ByteOrder.LITTLE_ENDIAN)
    }

    /** Une notification telle que la montre l'a lue (5034 → 5035). */
    class NotifMontre(val id: Int, val titre: String, val texte: String, val actions: List<Pair<Int, String>>)

    private val canal = Channel<Pair<UUID, ByteArray>>(Channel.UNLIMITED)
    override val recus: Flow<Pair<UUID, ByteArray>> = canal.receiveAsFlow()
    override val caracteristiques: Set<UUID> = if (v1) setOf(V1_ENVOI, V1_RECOIT) else setOf(ML_RX, ML_TX)

    val trames = mutableListOf<Trame>()
    val evenements = mutableListOf<Int>()
    val heuresRecues = mutableListOf<Int>()
    val reponsesProtobuf = mutableListOf<Smart>()
    /** Les messages FIT reçus (5011 définitions, 5012 données), entiers (taille, type, charge, CRC). */
    val definitionsFit = mutableListOf<ByteArray>()
    val donneesFit = mutableListOf<ByteArray>()
    /** Les commandes de musique annoncées par l'application (réponse à 5042). */
    var commandesMusique: List<Int>? = null
        private set
    val notifications = linkedMapOf<Int, NotifMontre>()
    val misesAJour = mutableListOf<Pair<Int, Int>>() // (type de mise à jour, id)
    var abonnementConfirme = false
        private set
    var reponseInfos: ByteArray? = null
        private set
    var coupee = false
        private set

    /** Couper la liaison au lieu d'envoyer ce morceau (index du fichier, numéro du morceau à partir de 0). */
    var couperAu: Pair<Int, Int>? = null
    /** Envoyer ce fichier avec un CRC faux au premier morceau. */
    var morceauFaux: Int? = null
    /** Lire chaque notification annoncée (5034) ; sinon la montre ne fait rien. */
    var lireNotifications = true

    // ---------- L'envoi d'un fichier vers la montre (5005, 5003, 5004) ----------
    /** Les fichiers que l'application a demandé à créer : (type, sous-type, taille). */
    val creations = mutableListOf<Triple<Int, Int, Int>>()
    /** Les fichiers reçus en entier. */
    val fichiersRecus = mutableListOf<ByteArray>()
    /** La réponse à la création (CreateStatus : 0 OK, 2 NO_SPACE, 3 UNSUPPORTED…). */
    var statutCreation = 0
    /** Couper la liaison au lieu d'accepter ce morceau (numéro à partir de 0). */
    var couperEnvoiAu: Int? = null
    /** Ne plus rien répondre à partir de ce morceau. */
    var muetteAu: Int? = null
    /** Refuser ce morceau (TransferStatus 2, CRC faux). */
    var refuserMorceau: Int? = null
    /** La taille maximale annoncée en réponse à la demande d'envoi (null : la taille demandée). */
    var tailleMaxAnnoncee: Int? = null
    private var envoi: Envoi? = null

    // ---------- montre-fin ----------
    /** « Trouver la montre » reçus : la durée demandée (s), ou -1 pour un arrêt. */
    val chercheRecus = mutableListOf<Int>()
    /** Le statut rendu à « trouver la montre » (100 OK, 200 ERROR) ; null : la montre ne répond pas. */
    var reponseChercher: Int? = 100

    private class Envoi(val taille: Int) {
        val octets = ByteArrayOutputStream()
        var crc = 0
        var morceaux = 0
    }

    private val decodeur = CobsCoDec()
    private val canaux = linkedMapOf<Int, Int>() // service → canal
    private var transfert: Transfert? = null
    private var notifEnCours: ByteArrayOutputStream? = null
    private val protobufsEnCours = HashMap<Int, ByteArrayOutputStream>()

    private class Transfert(val index: Int, val octets: ByteArray) {
        var position = 0
        var crc = 0
        var morceaux = 0
    }

    init {
        // En V1, la montre parle la première dès que l'application s'abonne.
        if (v1) envoyerInfos()
    }

    // ---------- Ce que l'application écrit ----------

    override suspend fun ecrire(caracteristique: UUID, octets: ByteArray) {
        if (coupee) throw IOException("liaison coupée")
        if (v1) {
            check(caracteristique == V1_ENVOI) { "écriture sur $caracteristique" }
            decodeur.receivedBytes(octets)
            decodeur.retrieveMessage()?.let { recevoir(it) }
            return
        }
        check(caracteristique == ML_TX) { "écriture sur $caracteristique" }
        val canalVise = octets[0].toInt() and 0xff
        if (canalVise == 0) {
            gestion(ByteBuffer.wrap(octets, 1, octets.size - 1).order(ByteOrder.LITTLE_ENDIAN))
        } else if (canalVise == canaux[SERVICE_GFDI]) {
            decodeur.receivedBytes(octets.copyOfRange(1, octets.size))
            decodeur.retrieveMessage()?.let { recevoir(it) }
        } else {
            error("écriture sur le canal inconnu $canalVise")
        }
    }

    private fun gestion(b: ByteBuffer) {
        val type = b.get().toInt()
        val client = b.long
        check(client == 2L) { "client $client" }
        when (type) {
            5 -> { // CLOSE_ALL_REQ → CLOSE_ALL_RESP
                canaux.clear()
                versApplication(ML_RX, octetsLE { put(0); put(6); putLong(2L); putShort(0) })
            }
            0 -> { // REGISTER_ML_REQ → REGISTER_ML_RESP
                val service = b.short.toInt()
                val numero = when (service) { SERVICE_GFDI -> 1; SERVICE_POULS -> 2; else -> 0 }
                val statut = if (numero == 0) 1 else 0
                if (numero != 0) canaux[service] = numero
                versApplication(ML_RX, octetsLE {
                    put(0); put(1); putLong(2L); putShort(service.toShort()); put(statut.toByte()); put(numero.toByte()); put(0)
                })
                if (service == SERVICE_GFDI) envoyerInfos()
            }
            2 -> { // CLOSE_HANDLE_REQ → CLOSE_HANDLE_RESP
                val service = b.short.toInt()
                val numero = b.get().toInt()
                canaux.remove(service)
                versApplication(ML_RX, octetsLE {
                    put(0); put(3); putLong(2L); putShort(service.toShort()); put(numero.toByte()); put(0)
                })
            }
            else -> error("demande de canal inconnue $type")
        }
    }

    private fun recevoir(message: ByteArray) {
        val b = ByteBuffer.wrap(message).order(ByteOrder.LITTLE_ENDIAN)
        val taille = b.short.toInt() and 0xffff
        check(taille == message.size) { "taille $taille pour ${message.size} octets" }
        val crc = b.getShort(taille - 2).toInt() and 0xffff
        check(crc == ChecksumCalculator.computeCrc(message, 0, taille - 2)) { "CRC faux" }
        val type = b.short.toInt() and 0xffff
        val trame = Trame(type, message.copyOfRange(4, taille - 2))
        trames += trame
        val l = trame.lecteur()
        when (type) {
            5000 -> reponse(l)
            5002 -> telechargement(l)
            5007 -> envoyer(5000, octetsLE { putShort(5007); put(0); put(0) })
            5008 -> archivage(l)
            5030 -> {
                accuser(5030)
                val evenement = l.get().toInt()
                evenements += evenement
                if (evenement == 16) envoyer(5052, octetsLE { putInt(7) }) // TIME_UPDATED → CURRENT_TIME_REQUEST
            }
            5031 -> envoyer(5000, octetsLE { putShort(5031); put(0); put(0) })
            5033 -> miseAJourNotification(l)
            5035 -> donneesNotification(l)
            5043, 5044 -> protobuf(type, l)
            5005 -> creation(l)
            5003 -> demandeEnvoi(l)
            5004 -> morceauRecu(l)
            5011 -> {
                definitionsFit += message
                envoyer(5000, octetsLE { putShort(5011); put(0); put(0) }) // APPLIED
            }
            5012 -> {
                donneesFit += message
                envoyer(5000, octetsLE { putShort(5012); put(0); put(0) }) // APPLIED
            }
            else -> accuser(type)
        }
    }

    private fun reponse(l: ByteBuffer) {
        val origine = l.short.toInt() and 0xffff
        l.get() // statut
        when (origine) {
            5024 -> if (l.remaining() > 0) {
                reponseInfos = trames.last().charge
                envoyer(5050, octetsLE {
                    val capacites = GarminCapability.setToBinary(EnumSet.of(
                        GarminCapability.CONNECT_MOBILE_FIT_LINK, GarminCapability.SYNC,
                        GarminCapability.DEVICE_INITIATES_SYNC, GarminCapability.GNCS, GarminCapability.CONNECTIQ_HTTP,
                    ).apply { addAll(capacitesEnPlus) })
                    put(capacites.size.toByte()); put(capacites)
                })
            }
            5004 -> {
                val statut = l.get().toInt()
                if (statut == 0) envoyerMorceau() else transfert = null
            }
            5052 -> {
                l.int // numéro de la demande
                heuresRecues += l.int
            }
            5036 -> abonnementConfirme = true
            5042 -> commandesMusique = List(l.get().toInt()) { l.get().toInt() }
        }
    }

    private fun creation(l: ByteBuffer) {
        val taille = l.int
        val type = l.get().toInt() and 0xff
        val sousType = l.get().toInt() and 0xff
        creations += Triple(type, sousType, taille)
        if (statutCreation == 0) envoi = Envoi(taille)
        envoyer(5000, octetsLE {
            putShort(5005); put(0); put(statutCreation.toByte()); putShort(0x42); put(type.toByte()); put(sousType.toByte()); putShort(1)
        })
    }

    private fun demandeEnvoi(l: ByteBuffer) {
        val index = l.short.toInt() and 0xffff
        val taille = l.int
        check(index == 0x42) { "index $index" }
        check(taille == envoi?.taille) { "taille $taille" }
        envoyer(5000, octetsLE { putShort(5003); put(0); put(0); putInt(0); putInt(tailleMaxAnnoncee ?: taille); putShort(0) })
    }

    private fun morceauRecu(l: ByteBuffer) {
        val e = envoi ?: error("morceau sans envoi")
        l.get() // drapeaux
        val crc = l.short.toInt() and 0xffff
        val position = l.int
        val donnees = ByteArray(l.remaining()).also { l.get(it) }
        check(position == e.octets.size()) { "décalage $position pour ${e.octets.size()}" }
        if (couperEnvoiAu == e.morceaux) { couper(); return }
        if (muetteAu == e.morceaux) return
        if (refuserMorceau == e.morceaux) {
            envoyer(5000, octetsLE { putShort(5004); put(0); put(2); putInt(position) })
            envoi = null
            return
        }
        e.crc = ChecksumCalculator.computeCrc(e.crc, donnees, 0, donnees.size)
        check(crc == e.crc) { "CRC du morceau faux" }
        e.octets.write(donnees)
        e.morceaux++
        envoyer(5000, octetsLE { putShort(5004); put(0); put(0); putInt(e.octets.size()) })
        if (e.octets.size() >= e.taille) {
            fichiersRecus += e.octets.toByteArray()
            envoi = null
        }
    }

    private fun telechargement(l: ByteBuffer) {
        val index = l.short.toInt() and 0xffff
        etat.demandes += index
        val octets = if (index == 0) repertoire() else etat.fichiers.firstOrNull { it.index == index }?.octets
        if (octets == null) {
            envoyer(5000, octetsLE { putShort(5002); put(0); put(1); putInt(0) }) // INDEX_NOT_FOUND
            return
        }
        envoyer(5000, octetsLE { putShort(5002); put(0); put(0); putInt(octets.size) })
        transfert = Transfert(index, octets)
        envoyerMorceau()
    }

    private fun envoyerMorceau() {
        val t = transfert ?: return
        if (t.position >= t.octets.size) {
            transfert = null
            return
        }
        if (couperAu == t.index to t.morceaux) {
            couper()
            return
        }
        val morceau = t.octets.copyOfRange(t.position, minOf(t.octets.size, t.position + TAILLE_MORCEAU))
        t.crc = ChecksumCalculator.computeCrc(t.crc, morceau, 0, morceau.size)
        val crc = if (morceauFaux == t.index && t.morceaux == 0) t.crc xor 0x5a5a else t.crc
        envoyer(5004, octetsLE { put(0); putShort(crc.toShort()); putInt(t.position); put(morceau) })
        t.position += morceau.size
        t.morceaux++
    }

    private fun repertoire(): ByteArray = octetsLE {
        for (f in etat.fichiers) {
            if (f.index in etat.archives) continue
            putShort(f.index.toShort()); put(f.type.toByte()); put(f.sousType.toByte())
            putShort(f.index.toShort()); put(0); put(0)
            putInt(f.octets.size); putInt((f.dateUnix - 631_065_600L).toInt())
        }
    }

    private fun archivage(l: ByteBuffer) {
        val index = l.short.toInt() and 0xffff
        val drapeaux = l.get().toInt()
        if (drapeaux and 0x10 != 0) etat.archives += index
        envoyer(5000, octetsLE { putShort(5008); put(0); put(0); putShort((index - 1).toShort()); put(drapeaux.toByte()) })
    }

    private fun protobuf(type: Int, l: ByteBuffer) {
        val demande = l.short
        val decalage = l.int
        val total = l.int
        val longueur = l.int
        val morceau = ByteArray(longueur).also { l.get(it) }
        envoyer(5000, octetsLE { putShort(type.toShort()); put(0); putShort(demande); putInt(decalage); put(0); put(0) })
        // Une réponse longue arrive en morceaux : on les recolle (GFDI 5044, décalage et taille totale).
        val enCours = if (decalage == 0) ByteArrayOutputStream().also { protobufsEnCours[demande.toInt()] = it }
        else protobufsEnCours[demande.toInt()] ?: return
        enCours.write(morceau)
        if (enCours.size() < total) return
        protobufsEnCours.remove(demande.toInt())
        val smart = Smart.parseFrom(enCours.toByteArray())
        if (type == 5044) {
            reponsesProtobuf += smart
        } else if (smart.hasFindMyWatchService()) {
            // montre-fin : « trouver la montre » (ou son arrêt) ; la réponse dit OK (100), ERROR (200) ou rien.
            val f = smart.findMyWatchService
            chercheRecus += if (f.hasFindRequest()) f.findRequest.timeout else -1
            reponseChercher?.let { statut ->
                val st = GdiFindMyWatch.ResponseStatus.forNumber(statut)
                val r = GdiFindMyWatch.FindMyWatchResponse.newBuilder().setStatus(st)
                val svc = GdiFindMyWatch.FindMyWatchService.newBuilder()
                if (f.hasFindRequest()) svc.setFindResponse(r) else svc.setCancelResponse(r)
                envoyerProtobuf(5044, demande.toInt(), Smart.newBuilder().setFindMyWatchService(svc).build().toByteArray())
            }
        } else if (smart.hasDeviceStatusService() && smart.deviceStatusService.hasRemoteDeviceBatteryStatusRequest()) {
            val reponse = Smart.newBuilder().setDeviceStatusService(
                GdiDeviceStatus.DeviceStatusService.newBuilder().setRemoteDeviceBatteryStatusResponse(
                    GdiDeviceStatus.RemoteDeviceBatteryStatusResponse.newBuilder()
                        .setStatus(GdiDeviceStatus.RemoteDeviceBatteryStatusResponse.ResponseStatus.OK)
                        .setCurrentBatteryLevel(BATTERIE)
                        .also { r -> etatBatterie?.let { r.setBatteryStatus(it) } }
                )
            ).build().toByteArray()
            envoyerProtobuf(5044, demande.toInt(), reponse)
        }
    }

    private fun miseAJourNotification(l: ByteBuffer) {
        accuser(5033)
        val type = l.get().toInt()
        l.get(); l.get(); l.get() // drapeaux, catégorie, nombre
        val id = l.int
        misesAJour += type to id
        if (type == 2) {
            notifications.remove(id)
        } else if (lireNotifications) {
            // GET_NOTIFICATION_ATTRIBUTES : titre (64), texte (256), actions (256 + 1 octet).
            envoyer(5034, octetsLE {
                put(0); putInt(id)
                put(1); putShort(64)
                put(3); putShort(256)
                put(127); putShort(256); put(0)
            })
        }
    }

    private fun donneesNotification(l: ByteBuffer) {
        val taille = l.short.toInt() and 0xffff
        l.short // CRC
        val decalage = l.short.toInt() and 0xffff
        val morceau = ByteArray(l.remaining()).also { l.get(it) }
        if (decalage == 0) notifEnCours = ByteArrayOutputStream()
        notifEnCours!!.write(morceau)
        envoyer(5000, octetsLE { putShort(5035); put(0); put(0) })
        val tout = notifEnCours!!.toByteArray()
        if (tout.size < taille) return
        notifEnCours = null
        val b = ByteBuffer.wrap(tout).order(ByteOrder.LITTLE_ENDIAN)
        b.get() // commande
        val id = b.int
        var titre = ""
        var texte = ""
        val actions = mutableListOf<Pair<Int, String>>()
        while (b.hasRemaining()) {
            val attribut = b.get().toInt() and 0xff
            val valeur = ByteArray(b.short.toInt() and 0xffff).also { b.get(it) }
            when (attribut) {
                1 -> titre = String(valeur, Charsets.UTF_8)
                3 -> texte = String(valeur, Charsets.UTF_8)
                127 -> {
                    val a = ByteBuffer.wrap(valeur)
                    repeat(a.get().toInt()) {
                        val code = a.get().toInt() and 0xff
                        a.get() // position de l'icône
                        val t = ByteArray(a.get().toInt() and 0xff).also { a.get(it) }
                        actions += code to String(t, Charsets.UTF_8)
                    }
                }
            }
        }
        notifications[id] = NotifMontre(id, titre, texte, actions)
    }

    // ---------- Ce que la montre fait d'elle-même ----------

    private fun envoyerInfos() {
        envoyer(5024, octetsLE {
            putShort(150) // protocole
            putShort(3290) // produit (inventé)
            putInt(NUMERO_SERIE.toInt())
            putShort(1520) // logiciel 15.20
            putShort(375) // taille de paquet
            chaine(NOM); chaine(NOM); chaine(NOM)
        })
    }

    /** La montre lance elle-même une synchronisation (5037, activités). */
    fun lancerSynchro() = envoyer(5037, octetsLE { put(1); put(8); putLong(1L shl 5) })

    /** Une application de la montre demande une page web (5043, ConnectIQ HTTP). */
    fun demanderPageWeb(adresse: String = "https://exemple.invalid/meteo") {
        val smart = Smart.newBuilder().setConnectIqHttpService(
            GdiHttp.ConnectIQHTTPService.newBuilder().setConnectIqHttpRequest(
                GdiHttp.ConnectIQHTTPRequest.newBuilder().setUrl(adresse)
                    .setHttpMethod(GdiHttp.ConnectIQHTTPRequest.HTTPMethod.GET)
            )
        ).build()
        envoyerProtobuf(5043, 42, smart.toByteArray())
    }

    /** Une ressource brute demandée par la montre (5043, RawResourceRequest). */
    fun demanderRessource(adresse: String = "https://exemple.invalid/carte") {
        val smart = Smart.newBuilder().setConnectIqHttpService(
            GdiHttp.ConnectIQHTTPService.newBuilder().setRawResourceRequest(
                GdiHttp.RawResourceRequest.newBuilder().setUrl(adresse)
            )
        ).build()
        envoyerProtobuf(5043, 43, smart.toByteArray())
    }

    /** Une requête web de la montre elle-même (5043, RawResourceRequest), comme la météo ou le jeton OAuth. */
    fun demanderRessourceBrute(
        adresse: String,
        methode: GdiHttp.RawResourceRequest.HTTPMethod = GdiHttp.RawResourceRequest.HTTPMethod.GET,
        corps: String? = null,
        gzip: Boolean = false,
        demande: Int = 44,
    ) {
        val requete = GdiHttp.RawResourceRequest.newBuilder().setUrl(adresse).setMethod(methode)
        if (corps != null) requete.setRawBody(com.google.protobuf.ByteString.copyFromUtf8(corps))
        if (gzip) requete.addHeaders(GdiHttp.RawResourceRequest.HTTPHeader.newBuilder().setKey("Accept-Encoding").setValue("gzip"))
        val smart = Smart.newBuilder().setConnectIqHttpService(
            GdiHttp.ConnectIQHTTPService.newBuilder().setRawResourceRequest(requete)
        ).build()
        envoyerProtobuf(5043, demande, smart.toByteArray())
    }

    /** montre-fin : la montre demande les événements de l'agenda (5043, CalendarService). */
    fun demanderAgenda(debutS: Long, finS: Long, journees: Boolean = true, max: Int = 0, titreMax: Int = 0, lieu: Boolean = true, demande: Int = 60) {
        val q = GdiCalendar.CalendarEventsRequest.newBuilder().setStartDate(debutS).setEndDate(finS)
            .setIncludeAllDay(journees).setMaxEvents(max).setMaxTitleLength(titreMax).setIncludeLocation(lieu)
        val smart = Smart.newBuilder().setCalendarEventsService(GdiCalendar.CalendarService.newBuilder().setCalendarEventsRequest(q)).build()
        envoyerProtobuf(5043, demande, smart.toByteArray())
    }

    /** montre-fin : la montre demande la position du téléphone (5043, core GetLocationRequest). */
    fun demanderPosition(demande: Int = 61) {
        val smart = Smart.newBuilder().setCoreService(GdiCore.CoreService.newBuilder().setGetLocationRequest(GdiCore.GetLocationRequest.newBuilder())).build()
        envoyerProtobuf(5043, demande, smart.toByteArray())
    }

    /** montre-fin : la montre demande le suivi de position en direct (5043, core LocationUpdatedSetEnabledRequest). */
    fun demanderSuiviPosition(demande: Int = 62) {
        val q = GdiCore.LocationUpdatedSetEnabledRequest.newBuilder().setEnabled(true).addRequests(
            GdiCore.LocationUpdatedSetEnabledRequest.Request.newBuilder().setRequested(GdiCore.LocationData.DataType.REALTIME_TRACKING))
        val smart = Smart.newBuilder().setCoreService(GdiCore.CoreService.newBuilder().setLocationUpdatedSetEnabledRequest(q)).build()
        envoyerProtobuf(5043, demande, smart.toByteArray())
    }

    /** La montre annonce d'elle-même un changement de batterie (posée sur le chargeur, retirée), sans niveau. */
    fun changerBatterie(etat: GdiDeviceStatus.RemoteDeviceBatteryStatusBatteryStatus, demande: Int = 47) {
        val smart = Smart.newBuilder().setDeviceStatusService(
            GdiDeviceStatus.DeviceStatusService.newBuilder().setRemoteDeviceBatteryStatusChangedNotification(
                GdiDeviceStatus.RemoteDeviceBatteryStatusChangedNotification.newBuilder().setStatus(etat)
            )
        ).build()
        envoyerProtobuf(5043, demande, smart.toByteArray())
    }

    /** La montre demande la météo en FIT (5014, WeatherRequestMessage) : format, position (inventée), heures. */
    fun demanderMeteoFit(heures: Int = 12) = envoyer(5014, octetsLE { put(0); putInt(123_456_789); putInt(23_456_789); put(heures.toByte()) })

    /** Les enregistrements FIT reçus (5011 puis 5012), décodés avec les classes reprises de Gadgetbridge. */
    fun meteoRecue(): List<RecordData> {
        val definitions = definitionsFit.flatMap {
            FitDefinitionMessage.parseIncoming(lecteur(it), GFDIMessage.GarminMessage.FIT_DEFINITION).recordDefinitions
        }
        return donneesFit.flatMap {
            FitDataMessage.parseIncoming(lecteur(it), GFDIMessage.GarminMessage.FIT_DATA).applyDefinitions(definitions)
        }
    }

    private fun lecteur(message: ByteArray) = GFDIMessage.MessageReader(message).also { it.readShort() } // le type

    /** « Trouver le téléphone » lancé (5039, durée en secondes) puis arrêté (5040) sur la montre. */
    fun trouverTelephone(duree: Int = 30) = envoyer(5039, octetsLE { put(duree.toByte()) })

    fun arreterTrouverTelephone() = envoyer(5040, ByteArray(0))

    /** La montre demande les commandes de musique possibles (5042, sans charge comme certaines montres). */
    fun demanderCapacitesMusique() = envoyer(5042, ByteArray(0))

    /** Une commande de musique (5041) : l'ordinal de GarminMusicControlCommand. */
    fun commandeMusique(numero: Int) = envoyer(5041, octetsLE { put(numero.toByte()) })

    /** Les attributs de musique reçus (5049) : (entité, attribut) → valeur, dans l'ordre d'arrivée. */
    fun musique(): List<Pair<Pair<Int, Int>, String>> = trames(5049).flatMap { t ->
        val l = t.lecteur()
        val liste = mutableListOf<Pair<Pair<Int, Int>, String>>()
        while (l.hasRemaining()) {
            val taille = l.get().toInt() and 0xff
            val entite = l.get().toInt()
            val attribut = l.get().toInt()
            l.get()
            val valeur = ByteArray(taille - 3).also { l.get(it) }
            liste += (entite to attribut) to String(valeur, Charsets.UTF_8)
        }
        liste
    }

    fun abonner(actif: Boolean = true) = envoyer(5036, octetsLE { put(if (actif) 1 else 0); put(0) })

    /** Un appui sur la montre (PERFORM_NOTIFICATION_ACTION) : [code] de l'action, [texte] facultatif. */
    fun agir(id: Int, code: Int, texte: String? = null) = envoyer(5034, octetsLE {
        put(128.toByte()); putInt(id); put(code.toByte())
        if (texte != null) { put(texte.toByteArray(Charsets.UTF_8)); put(0) }
    })

    /** Une mesure du pouls sur le canal REALTIME_HR ; false s'il n'est pas ouvert. */
    fun pouls(bpm: Int, repos: Int): Boolean {
        val numero = canaux[SERVICE_POULS] ?: return false
        versApplication(ML_RX, byteArrayOf(numero.toByte(), 3, bpm.toByte(), repos.toByte(), -1, -1))
        return true
    }

    fun canalPoulsOuvert(): Boolean = SERVICE_POULS in canaux

    fun couper() {
        coupee = true
        canal.close()
    }

    fun trames(type: Int): List<Trame> = trames.filter { it.type == type }

    // ---------- Envoi vers l'application ----------

    private fun accuser(type: Int) = envoyer(5000, octetsLE { putShort(type.toShort()); put(0) })

    private fun envoyerProtobuf(type: Int, demande: Int, octets: ByteArray) = envoyer(type, octetsLE {
        putShort(demande.toShort()); putInt(0); putInt(octets.size); putInt(octets.size); put(octets)
    })

    fun envoyer(type: Int, charge: ByteArray) {
        if (coupee) return
        val message = ByteBuffer.allocate(charge.size + 6).order(ByteOrder.LITTLE_ENDIAN)
        message.putShort((charge.size + 6).toShort()).putShort(type.toShort()).put(charge)
        val sansCrc = message.array().copyOf(charge.size + 4)
        message.putShort(ChecksumCalculator.computeCrc(sansCrc, 0, sansCrc.size).toShort())
        val code = CobsCoDec.encode(message.array())
        if (v1) {
            code.toList().chunked(mtu - 3).forEach { versApplication(V1_RECOIT, it.toByteArray()) }
        } else {
            val numero = canaux[SERVICE_GFDI] ?: error("canal GFDI fermé")
            code.toList().chunked(mtu - 4).forEach { versApplication(ML_RX, byteArrayOf(numero.toByte()) + it.toByteArray()) }
        }
    }

    private fun versApplication(caracteristique: UUID, octets: ByteArray) {
        if (!coupee) canal.trySend(caracteristique to octets)
    }

    companion object {
        val ML_RX: UUID = UUID.fromString("6a4e2810-667b-11e3-949a-0800200c9a66")
        val ML_TX: UUID = UUID.fromString("6a4e2820-667b-11e3-949a-0800200c9a66")
        val V1_ENVOI: UUID = UUID.fromString("6a4e4c80-667b-11e3-949a-0800200c9a66")
        val V1_RECOIT: UUID = UUID.fromString("6a4ecd28-667b-11e3-949a-0800200c9a66")
        const val SERVICE_GFDI = 1
        const val SERVICE_POULS = 6
        const val NOM = "Instinct 2"
        const val NUMERO_SERIE = 3_912_345_678L
        const val BATTERIE = 73
        const val TAILLE_MORCEAU = 100

        fun octetsLE(bloc: ByteBuffer.() -> Unit): ByteArray {
            val b = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN)
            b.bloc()
            return b.array().copyOf(b.position())
        }

        private fun ByteBuffer.chaine(s: String) {
            val o = s.toByteArray(Charsets.UTF_8)
            put(o.size.toByte()); put(o)
        }
    }
}
