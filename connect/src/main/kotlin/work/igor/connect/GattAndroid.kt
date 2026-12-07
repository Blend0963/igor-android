// Igor Connect (AGPL-3.0, voir LICENSE) : la liaison Bluetooth basse consommation avec la montre, une connexion à la fois.
// La façon de faire reprend ce qui marche dans Gadgetbridge (commit 87c7c32 : BtLEQueue, AbstractBTLEDeviceSupport,
// GarminSupport.initializeDevice) : connexion en LE, découverte des services (ou ceux déjà connus), MTU 515,
// abonnement à la caractéristique de réception, une opération GATT à la fois, et après une coupure on ferme tout
// et on recommence par une nouvelle connexion. Réécrit en Kotlin pour Igor Connect, sans la file générique.
package work.igor.connect

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.connect.montre.Gatt
import java.io.IOException
import java.util.UUID

/**
 * Une connexion à la montre. [preparer] la rend utilisable (sinon : [fermer]) ; ensuite la Session écrit par [ecrire]
 * et lit [recus], qui se termine à la coupure. Les permissions Bluetooth sont vérifiées par l'appelant (LienAndroid).
 */
@SuppressLint("MissingPermission")
class GattAndroid(private val context: Context, private val appareil: BluetoothDevice) : Gatt {
    private val canal = Channel<Pair<UUID, ByteArray>>(Channel.UNLIMITED)
    override val recus: Flow<Pair<UUID, ByteArray>> = canal.receiveAsFlow()

    @Volatile override var mtu: Int = MTU_DE_BASE
        private set
    @Volatile override var caracteristiques: Set<UUID> = emptySet()
        private set

    @Volatile private var gatt: BluetoothGatt? = null
    @Volatile private var coupee = false
    private val connectee = CompletableDeferred<Boolean>()
    private val file = Mutex()
    @Volatile private var enCours: CompletableDeferred<Int>? = null
    private val parUuid = HashMap<UUID, BluetoothGattCharacteristic>()

    private val rappels = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, etat: Int) {
            if (etat == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                connectee.complete(true)
            } else if (etat == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                connectee.complete(false)
                coupure()
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            enCours?.complete(status)
        }

        override fun onMtuChanged(g: BluetoothGatt, nouvelle: Int, status: Int) {
            // Comme Gadgetbridge : une MTU trop petite est ignorée.
            if (status == BluetoothGatt.GATT_SUCCESS && nouvelle >= MTU_DE_BASE) mtu = nouvelle
            enCours?.complete(status)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            enCours?.complete(status)
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            enCours?.complete(status)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, valeur: ByteArray) {
            canal.trySend(c.uuid to valeur.copyOf())
        }

        @Deprecated("Avant Android 13")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                val valeur = c.value ?: return
                canal.trySend(c.uuid to valeur.copyOf())
            }
        }
    }

    /**
     * Se connecte et prépare la liaison : services, MTU, abonnement. [enAttente] : connexion qu'Android garde en
     * attente jusqu'à ce que la montre soit à portée (autoConnect), sinon un essai direct (35 s au plus).
     */
    suspend fun preparer(enAttente: Boolean): Boolean {
        try {
            val g = appareil.connectGatt(context, enAttente, rappels, BluetoothDevice.TRANSPORT_LE) ?: return false
            gatt = g
            val ok = if (enAttente) connectee.await() else withTimeoutOrNull(DELAI_CONNEXION) { connectee.await() } ?: false
            if (!ok || coupee) return false
            // Gadgetbridge attend un peu avant la découverte (problèmes de certains téléphones).
            delay(DELAI_AVANT_DECOUVERTE)
            if (g.services.isNullOrEmpty() && operation(DELAI_DECOUVERTE) { g.discoverServices() } != BluetoothGatt.GATT_SUCCESS) {
                return false
            }
            operation(DELAI_OPERATION) { g.requestMtu(MTU_VOULUE) } // un refus garde 23
            val (reception, envoi) = choisir(g) ?: return false
            if (!abonner(g, reception)) return false
            parUuid[envoi.uuid] = envoi
            caracteristiques = setOf(reception.uuid, envoi.uuid)
            return !coupee
        } catch (e: CancellationException) {
            fermer()
            throw e
        } catch (_: SecurityException) {
            return false
        }
    }

    /** La paire réception / envoi, comme CommunicatorV2 puis CommunicatorV1 la choisissent. */
    private fun choisir(g: BluetoothGatt): Pair<BluetoothGattCharacteristic, BluetoothGattCharacteristic>? {
        val toutes = g.services.orEmpty().flatMap { it.characteristics.orEmpty() }.associateBy { it.uuid }
        for (i in V2_RECEPTION.indices) {
            val r = toutes[V2_RECEPTION[i]]
            val e = toutes[V2_ENVOI[i]]
            if (r != null && e != null) return r to e
        }
        for ((r, e) in listOf(V1_RECEPTION to V1_ENVOI, V0_RECEPTION to V0_ENVOI)) {
            val cr = toutes[r]
            val ce = toutes[e]
            if (cr != null && ce != null) return cr to ce
        }
        return null
    }

    @Suppress("DEPRECATION")
    private suspend fun abonner(g: BluetoothGatt, c: BluetoothGattCharacteristic): Boolean {
        if (!g.setCharacteristicNotification(c, true)) return false
        val d = c.getDescriptor(CCCD) ?: return false
        val valeur = if (c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) {
            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        } else {
            BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
        }
        return operation(DELAI_OPERATION) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeDescriptor(d, valeur) == BluetoothStatusCodes.SUCCESS
            } else {
                d.value = valeur
                g.writeDescriptor(d)
            }
        } == BluetoothGatt.GATT_SUCCESS
    }

    @Suppress("DEPRECATION")
    override suspend fun ecrire(caracteristique: UUID, octets: ByteArray) {
        val g = gatt
        if (coupee || g == null) throw IOException("liaison coupée")
        val c = parUuid[caracteristique] ?: throw IOException("caractéristique inconnue")
        val type = if (c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        }
        val status = operation(DELAI_OPERATION) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                g.writeCharacteristic(c, octets, type) == BluetoothStatusCodes.SUCCESS
            } else {
                c.writeType = type
                c.value = octets
                g.writeCharacteristic(c)
            }
        }
        if (status != BluetoothGatt.GATT_SUCCESS) {
            fermer()
            throw IOException("écriture refusée")
        }
    }

    /** Une opération GATT à la fois : on la lance, puis on attend son rappel (ou le délai). */
    private suspend fun operation(delai: Long, lancer: () -> Boolean): Int = file.withLock {
        if (coupee) return ECHEC
        val attente = CompletableDeferred<Int>()
        enCours = attente
        try {
            if (!lancer()) return ECHEC
            withTimeoutOrNull(delai) { attente.await() } ?: ECHEC
        } finally {
            enCours = null
        }
    }

    private fun coupure() {
        if (coupee) return
        coupee = true
        enCours?.complete(ECHEC)
        canal.close()
        runCatching { gatt?.close() }
    }

    /** Ferme la liaison (Gadgetbridge : disconnect puis close) ; la Session voit alors [recus] se terminer. */
    fun fermer() {
        val g = gatt
        coupure()
        connectee.complete(false)
        runCatching { g?.disconnect() }
        runCatching { g?.close() }
    }

    companion object {
        const val MTU_DE_BASE = 23
        const val MTU_VOULUE = 515
        private const val ECHEC = -1
        private const val DELAI_CONNEXION = 35_000L
        private const val DELAI_AVANT_DECOUVERTE = 600L
        private const val DELAI_DECOUVERTE = 30_000L
        private const val DELAI_OPERATION = 10_000L

        private fun uuid(s: String): UUID = UUID.fromString(s)
        private val CCCD = uuid("00002902-0000-1000-8000-00805f9b34fb")
        private const val SUFFIXE = "-667b-11e3-949a-0800200c9a66"
        val V2_RECEPTION = (0x2810..0x2814).map { uuid("6a4e${it.toString(16)}$SUFFIXE") }
        val V2_ENVOI = (0x2820..0x2824).map { uuid("6a4e${it.toString(16)}$SUFFIXE") }
        val V1_ENVOI = uuid("6a4e4c80$SUFFIXE")
        val V1_RECEPTION = uuid("6a4ecd28$SUFFIXE")
        val V0_ENVOI = uuid("df334c80-e6a7-d082-274d-78fc66f85e16")
        val V0_RECEPTION = uuid("4acbcd28-7425-868e-f447-915c8f00d0cb")
    }
}
