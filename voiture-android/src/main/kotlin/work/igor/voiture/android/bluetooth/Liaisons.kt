package work.igor.voiture.android.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import work.igor.voiture.Journal
import work.igor.voiture.Liaison
import work.igor.voiture.android.Adaptateur
import work.igor.voiture.android.Lien
import work.igor.voiture.android.Niveaux
import java.io.IOException

/** La fabrique des liaisons : classique ou BLE, selon la façon dont l'adaptateur a été choisi. */
object Liaisons {
    /**
     * [lien] vient du choix de l'adaptateur : un appareil trouvé par la recherche BLE de l'application n'est pas
     * associé, Android peut donc ne pas encore connaître son type ([typeBle] faux à tort).
     */
    fun ble(lien: Lien, typeBle: Boolean): Boolean = when (lien) {
        Lien.BLE -> true
        Lien.CLASSIQUE -> false
        Lien.AUTO -> typeBle
    }

    /** Le Bluetooth est-il permis ? Android 12 et plus : demandé à l'usage ; avant : accordé à l'installation. */
    fun permis(c: Context, sdk: Int = Build.VERSION.SDK_INT): Boolean =
        Niveaux.permissionsBluetooth(sdk).filter { it.endsWith("CONNECT") }.all { c.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    /** Lève une `IOException` en français quand le Bluetooth manque, est éteint ou n'est pas permis. */
    @SuppressLint("MissingPermission")
    fun cree(c: Context, a: Adaptateur, journal: Journal): Liaison {
        if (!permis(c)) throw IOException("Bluetooth non autorisé : accordez « Appareils à proximité » à Igor")
        val bluetooth = c.getSystemService(BluetoothManager::class.java)?.adapter ?: throw IOException("Bluetooth indisponible sur cet appareil")
        if (!bluetooth.isEnabled) throw IOException("Bluetooth éteint")
        val appareil = try { bluetooth.getRemoteDevice(a.adresse) } catch (_: IllegalArgumentException) { throw IOException("Adaptateur inconnu : choisissez-le de nouveau") }
        return if (ble(a.lien, appareil.type == BluetoothDevice.DEVICE_TYPE_LE)) LiaisonBle(c.applicationContext, appareil, journal) else LiaisonClassique(appareil, journal)
    }
}
