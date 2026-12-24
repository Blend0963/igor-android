package work.igor.voiture.android.bluetooth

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
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import work.igor.voiture.Journal
import work.igor.voiture.Liaison
import work.igor.voiture.android.Niveaux
import java.io.IOException
import java.util.UUID

/** La disposition GATT d'un ELM327 en BLE : un service, une caractéristique pour écrire, une pour recevoir (parfois la même). */
data class ProfilBle(val service: UUID, val ecriture: UUID, val reception: UUID) {
    constructor(service: String, ecriture: String, reception: String = ecriture) :
        this(UUID.fromString(service), UUID.fromString(ecriture), UUID.fromString(reception))

    companion object {
        val CONNUS = listOf(
            // Vgate iCar Pro BLE 4.0 (et les autres adaptateurs BLE de Vgate)
            ProfilBle("e7810a71-73ae-499d-8c15-faa9aef0c3f2", "bef8d6c9-9c21-4c9e-b632-bd58c1009f9f"),
            // Les copies d'ELM327 en BLE
            ProfilBle("0000fff0-0000-1000-8000-00805f9b34fb", "0000fff1-0000-1000-8000-00805f9b34fb", "0000fff2-0000-1000-8000-00805f9b34fb"),
            // Les modules du genre HM-10
            ProfilBle("0000ffe0-0000-1000-8000-00805f9b34fb", "0000ffe1-0000-1000-8000-00805f9b34fb"),
        )
    }
}

/**
 * Le Bluetooth basse consommation (GATT). Porté du `BleTransport` de l'ancienne application OBD ; les appels d'Android 13 (API 33) sont
 * gardés par le niveau réel ([sdk]) : un autoradio qui se dit « Android 13 » est souvent un Android 10 ou 11.
 */
@SuppressLint("MissingPermission")
class LiaisonBle(
    private val contexte: Context,
    private val appareil: BluetoothDevice,
    private val journal: Journal,
    private val profils: List<ProfilBle> = ProfilBle.CONNUS,
    private val sdk: Int = Build.VERSION.SDK_INT,
    /** Laisse Android guetter l'adaptateur au lieu d'une tentative directe : plus lent, mais il le retrouve quand la directe échoue. */
    private val guette: Boolean = false,
) : Liaison {
    private var gatt: BluetoothGatt? = null
    private var ecriture: BluetoothGattCharacteristic? = null
    private var tampon = Tampon()
    private var pret = CompletableDeferred<Unit>()
    @Volatile override var ouverte = false
        private set

    private val rappels = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                g.discoverServices()
            } else {
                ouverte = false
                val e = IOException("BLE déconnecté (état $status)")
                if (!pret.isCompleted) pret.completeExceptionally(e)
                tampon.casse(e)
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                pret.completeExceptionally(IOException("Découverte des services échouée : $status"))
                return
            }
            val trouve = profils.firstNotNullOfOrNull { p ->
                val service = g.getService(p.service) ?: return@firstNotNullOfOrNull null
                val e = service.getCharacteristic(p.ecriture) ?: return@firstNotNullOfOrNull null
                val r = service.getCharacteristic(p.reception) ?: return@firstNotNullOfOrNull null
                e to r
            }
            if (trouve == null) {
                journal.note("BLE : aucun service OBD connu (${g.services.joinToString { it.uuid.toString().take(8) }})")
                pret.completeExceptionally(IOException("Service OBD BLE inconnu sur cet adaptateur"))
                return
            }
            val (e, reception) = trouve
            journal.note("BLE : service ${e.service.uuid.toString().take(8)} trouvé")
            ecriture = e
            g.setCharacteristicNotification(reception, true)
            val descripteur = reception.getDescriptor(CCCD)
            if (descripteur == null) {
                pret.completeExceptionally(IOException("Descripteur de notification introuvable"))
                return
            }
            val indication = reception.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY == 0 &&
                reception.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0
            val valeur = if (indication) BluetoothGattDescriptor.ENABLE_INDICATION_VALUE else BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            if (Niveaux.ecritureBleAvecOctets(sdk)) {
                g.writeDescriptor(descripteur, valeur)
            } else {
                @Suppress("DEPRECATION")
                descripteur.value = valeur
                @Suppress("DEPRECATION")
                g.writeDescriptor(descripteur)
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                ouverte = true
                pret.complete(Unit)
            } else {
                pret.completeExceptionally(IOException("Activation des notifications échouée : $status"))
            }
        }

        // Android 13 et plus
        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) = tampon.depose(value)

        // Android 8 à 12 n'appellent que celle-ci
        @Deprecated("Remplacée à l'API 33")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            characteristic.value?.let { tampon.depose(it.copyOf()) }
        }
    }

    override suspend fun ouvre() {
        tampon = Tampon()
        pret = CompletableDeferred()
        gatt = appareil.connectGatt(contexte, guette, rappels, BluetoothDevice.TRANSPORT_LE)
        try {
            withTimeout(if (guette) DELAI_GUET_MS else DELAI_CONNEXION_MS) { pret.await() }
        } catch (e: Exception) {
            // Une liste de services périmée empêche parfois de revenir : on la fait oublier (méthode cachée, sans suite si absente)
            runCatching { gatt?.let { it.javaClass.getMethod("refresh").invoke(it) } }
            ferme()
            if (e is CancellationException && e !is TimeoutCancellationException) throw e
            throw if (e is IOException) e else IOException("Connexion BLE impossible : ${e.message}", e)
        }
    }

    override suspend fun ecrit(octets: ByteArray) {
        val g = gatt ?: throw IOException("Liaison fermée")
        val c = ecriture ?: throw IOException("Liaison fermée")
        tampon.vide()
        val type =
            if (c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE == 0 &&
                c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            else BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        val fait = if (Niveaux.ecritureBleAvecOctets(sdk)) {
            g.writeCharacteristic(c, octets, type) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            c.writeType = type
            @Suppress("DEPRECATION")
            c.value = octets
            @Suppress("DEPRECATION")
            g.writeCharacteristic(c)
        }
        if (!fait) throw IOException("Écriture BLE refusée")
    }

    override suspend fun lit(delaiMs: Long): ByteArray = tampon.prend(delaiMs)

    override fun ferme() {
        ouverte = false
        val g = gatt
        gatt = null
        ecriture = null
        runCatching { g?.disconnect() }
        runCatching { g?.close() }
    }

    private companion object {
        const val DELAI_CONNEXION_MS = 10_000L
        const val DELAI_GUET_MS = 25_000L
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
