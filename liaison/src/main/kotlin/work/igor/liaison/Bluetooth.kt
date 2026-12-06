package work.igor.liaison

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.Looper
import work.igor.commun.liaison.LiaisonContrat
import work.igor.commun.liaison.ReponseProfil
import work.igor.commun.liaison.ResultatLiaison
import java.lang.reflect.InvocationTargetException

/**
 * Ce que Liaison fait avec le Bluetooth d'Android. Déclarée pour Android 11 (cible 30), elle garde le droit d'appeler
 * `BluetoothAdapter.enable()` (refusé à partir de la cible 33) et les méthodes cachées `connect(BluetoothDevice)` des
 * profils A2DP et HEADSET (permises par la liste des API cachées jusqu'à la cible 30). Fil principal.
 */
@SuppressLint("MissingPermission")
object Bluetooth {
    /** Le temps laissé aux profils pour répondre (le récepteur a 10 s en tout). */
    private const val DELAI_MS = 6_000L

    fun adaptateur(c: Context): BluetoothAdapter? = c.getSystemService(BluetoothManager::class.java)?.adapter

    fun allume(c: Context): ResultatLiaison {
        val a = adaptateur(c) ?: return ResultatLiaison.Erreur
        if (runCatching { a.isEnabled }.getOrDefault(false)) return ResultatLiaison.Ok
        @Suppress("DEPRECATION")
        val accepte = try { a.enable() } catch (e: SecurityException) { null }
        return LiaisonContrat.bilanAllumage(dejaAllume = false, accepte = accepte)
    }

    /** La connexion à un appareil déjà appairé, par chaque profil ; [fini] est appelé une fois. */
    fun connecte(c: Context, adresse: String, fini: (ResultatLiaison) -> Unit) {
        val a = adaptateur(c) ?: return fini(ResultatLiaison.Erreur)
        if (!runCatching { a.isEnabled }.getOrDefault(false)) return fini(ResultatLiaison.BluetoothRefuse)
        val appaires = try { a.bondedDevices } catch (e: SecurityException) { return fini(ResultatLiaison.BluetoothRefuse) }
        val appareil = appaires?.firstOrNull { it.address.equals(adresse, ignoreCase = true) } ?: return fini(ResultatLiaison.NonAppaire)
        val h = Handler(Looper.getMainLooper())
        val collecte = Collecte(LiaisonContrat.profils)
        val delai = Runnable { collecte.delai()?.let(fini) }
        h.postDelayed(delai, DELAI_MS)
        fun rend(r: ResultatLiaison?) { if (r != null) { h.removeCallbacks(delai); fini(r) } }
        for (p in LiaisonContrat.profils) {
            val ecoute = object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    val r = appelle(proxy, appareil)
                    runCatching { a.closeProfileProxy(profile, proxy) }
                    rend(collecte.reponse(p, r))
                }
                override fun onServiceDisconnected(profile: Int) {}
            }
            val demande = runCatching { a.getProfileProxy(c, ecoute, p.android) }.getOrDefault(false)
            if (!demande) rend(collecte.reponse(p, ReponseProfil.Absent))
        }
    }

    /** `connect(BluetoothDevice)`, cachée : oui, non, ou bloquée par Android (méthode absente, interdite, permission). */
    private fun appelle(proxy: BluetoothProfile, d: BluetoothDevice): ReponseProfil = try {
        val m = proxy.javaClass.getMethod("connect", BluetoothDevice::class.java)
        if (m.invoke(proxy, d) == true) ReponseProfil.Oui else ReponseProfil.Non
    } catch (e: NoSuchMethodException) {
        ReponseProfil.Bloque
    } catch (e: IllegalAccessException) {
        ReponseProfil.Bloque
    } catch (e: SecurityException) {
        ReponseProfil.Bloque
    } catch (e: InvocationTargetException) {
        if (e.cause is SecurityException) ReponseProfil.Bloque else ReponseProfil.Erreur
    } catch (e: Exception) {
        ReponseProfil.Erreur
    }
}
