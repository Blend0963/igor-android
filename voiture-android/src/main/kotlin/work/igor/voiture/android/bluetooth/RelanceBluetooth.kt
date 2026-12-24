package work.igor.voiture.android.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.media.AudioManager
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.voiture.Journal
import work.igor.voiture.android.Secours

/**
 * Allume le Bluetooth de l'autoradio, ou l'éteint et le rallume : ce que fait un redémarrage de l'appareil, sans
 * redémarrer. Android le permet à l'application jusqu'à Android 12 (beaucoup d'autoradios « Android 13 » sont des
 * Android 10 ou 11) ; au-delà il refuse, et on le dit dans le journal.
 */
@SuppressLint("MissingPermission")
@Suppress("DEPRECATION")
class RelanceBluetooth(private val c: Context, private val journal: Journal) : Secours {
    private val adaptateur: BluetoothAdapter? get() = c.getSystemService(BluetoothManager::class.java)?.adapter

    override fun eteint(): Boolean = runCatching { adaptateur?.isEnabled == false }.getOrDefault(false)

    override suspend fun allume(): Boolean {
        val a = adaptateur ?: return false
        if (!runCatching { a.enable() }.getOrDefault(false)) { journal.note("Android refuse d'allumer le Bluetooth"); return false }
        return attend(a, BluetoothAdapter.STATE_ON, 15_000)
    }

    override suspend fun relance(): Boolean {
        val a = adaptateur ?: return false
        // Jamais pendant un appel : le téléphone passe peut-être par ce même Bluetooth
        val son = c.getSystemService(AudioManager::class.java)?.mode ?: AudioManager.MODE_NORMAL
        if (son == AudioManager.MODE_IN_CALL || son == AudioManager.MODE_IN_COMMUNICATION) return false
        // Une fois éteint, il est toujours rallumé, même si la lecture s'arrête entre-temps
        return withContext(NonCancellable) {
            if (!runCatching { a.disable() }.getOrDefault(false)) {
                journal.note("Android refuse de relancer le Bluetooth")
                return@withContext false
            }
            attend(a, BluetoothAdapter.STATE_OFF, 10_000)
            delay(1_000)
            allume()
        }
    }

    private suspend fun attend(a: BluetoothAdapter, etat: Int, delaiMs: Long): Boolean =
        withTimeoutOrNull(delaiMs) { while (a.state != etat) delay(250); true } ?: false
}
