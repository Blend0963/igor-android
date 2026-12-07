// Igor Connect (AGPL-3.0, voir LICENSE) : la Liaison du Pilote sur Android (la montre appairée, par GattAndroid).
package work.igor.connect

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

class LienAndroid(context: Context, private val appairage: Appairage, private val journal: Journal) : Liaison {
    private val app = context.applicationContext

    /** Demandé par le Pilote (ordre Appairer d'Igor) : Connect ouvre son écran, qui montre le choix d'Android. */
    var surAppairer: () -> Unit = {}

    override val appairee: StateFlow<Boolean> get() = appairage.appairee

    fun bluetoothPermis(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        app.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    /** D'abord un essai direct ; s'il échoue (montre loin), une connexion qu'Android garde en attente. */
    override suspend fun connecter(): Connexion? {
        if (!bluetoothPermis()) {
            journal.note(Evenement.BluetoothRefuse)
            return null
        }
        val adresse = appairage.adresse ?: return null
        val adaptateur = appairage.adaptateur()
        if (adaptateur == null || !adaptateur.isEnabled) return null
        val appareil = runCatching { adaptateur.getRemoteDevice(adresse) }.getOrNull() ?: return null
        // La session ne s'ouvre qu'avec une montre liée (bond) : la liaison est alors chiffrée et la montre authentifiée.
        if (!LienMontre.attendreLien({ runCatching { appareil.bondState }.getOrDefault(BluetoothDevice.BOND_NONE) }) { delay(it) }) {
            journal.note(Evenement.MontreNonLiee)
            return null
        }
        for (enAttente in listOf(false, true)) {
            val g = GattAndroid(app, appareil)
            val pret = try {
                g.preparer(enAttente)
            } catch (e: CancellationException) {
                g.fermer()
                throw e
            }
            if (pret) return Connexion(g, appairage.prendrePremiere()) { g.fermer() }
            g.fermer()
        }
        return null
    }

    override fun appairer() = surAppairer()

    override suspend fun oublier() = appairage.oublier()
}

/**
 * La règle du lien Bluetooth (bond) avant d'ouvrir la session, pure (essayée sur la JVM). Juste après l'appairage,
 * Appairage a demandé le lien (createBond) : il peut être encore en cours (BOND_BONDING) ; on l'attend alors
 * [ATTENTE_LIEN_MS] au plus, comme Gadgetbridge attend la fin du lien avant sa première connexion (BondingUtil). Sans
 * lien, ou s'il échoue, la session ne s'ouvre pas : le Pilote réessaiera plus tard.
 */
object LienMontre {
    const val ATTENTE_LIEN_MS = 60_000L
    private const val PAS_MS = 1_000L

    suspend fun attendreLien(etat: () -> Int, pause: suspend (Long) -> Unit): Boolean {
        var attendu = 0L
        while (true) {
            when (etat()) {
                BluetoothDevice.BOND_BONDED -> return true
                BluetoothDevice.BOND_BONDING -> if (attendu >= ATTENTE_LIEN_MS) return false
                else -> return false
            }
            pause(PAS_MS)
            attendu += PAS_MS
        }
    }
}
