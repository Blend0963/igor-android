// Igor Connect : une fausse montre Garmin pour les essais (AGPL-3.0, voir LICENSE). Copie de connect-garmin/src/test (même fichier).
// Elle joue la montre en suivant le code de Gadgetbridge (commit 87c7c32) : la gestion des canaux ML de
// CommunicatorV2, les trames GFDI des messages repris (5024, 5050, 5002/5004, 5008, 5033 à 5036, 5043/5044, 5052)
// et les cas de CommunicatorV2Test. Toutes les valeurs (nom, numéro de série, fichiers, pouls) sont inventées.
package work.igor.connect.montre

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import nodomain.freeyourgadget.gadgetbridge.devices.garmin.GarminCapability
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiDeviceStatus
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiHttp
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiSmartProto.Smart
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.ChecksumCalculator
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.communicator.CobsCoDec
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

    fun ajouter(index: Int, sousType: Int = 4, taille: Int = 350, dateUnix: Long = 1_796_000_000L + index * 3600L): Fichier {
        val octets = ByteArray(taille) { ((it * 7 + index * 13) and 0xff).toByte() }
        return Fichier(index, 128, sousType, dateUnix, octets).also { fichiers += it }
    }
}

class FausseMontre(
    val etat: EtatMontre = EtatMontre(),
    val v1: Boolean = false,
    override val mtu: Int = 247,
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

    private val decodeur = CobsCoDec()
    private val canaux = linkedMapOf<Int, Int>() // service → canal
    private var transfert: Transfert? = null
    private var notifEnCours: ByteArrayOutputStream? = null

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
                    ))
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
        l.int // taille totale
        val longueur = l.int
        val octets = ByteArray(longueur).also { l.get(it) }
        envoyer(5000, octetsLE { putShort(type.toShort()); put(0); putShort(demande); putInt(decalage); put(0); put(0) })
        val smart = Smart.parseFrom(octets)
        if (type == 5044) {
            reponsesProtobuf += smart
        } else if (smart.hasDeviceStatusService() && smart.deviceStatusService.hasRemoteDeviceBatteryStatusRequest()) {
            val reponse = Smart.newBuilder().setDeviceStatusService(
                GdiDeviceStatus.DeviceStatusService.newBuilder().setRemoteDeviceBatteryStatusResponse(
                    GdiDeviceStatus.RemoteDeviceBatteryStatusResponse.newBuilder()
                        .setStatus(GdiDeviceStatus.RemoteDeviceBatteryStatusResponse.ResponseStatus.OK)
                        .setCurrentBatteryLevel(BATTERIE)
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
