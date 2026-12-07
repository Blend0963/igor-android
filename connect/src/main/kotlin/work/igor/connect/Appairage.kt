// Igor Connect (AGPL-3.0, voir LICENSE) : appairer la montre par le gestionnaire d'appareils compagnons d'Android.
// Même démarche que Gadgetbridge (commit 87c7c32 : BondingUtil, CompanionDeviceUtil) : association par
// CompanionDeviceManager, puis lien Bluetooth (createBond) s'il n'existe pas, puis observation de la présence ; pour
// oublier : fin de l'observation, retrait du lien, fin de l'association. Réécrit en Kotlin pour Igor Connect.
package work.igor.connect

import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanResult
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothLeDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.os.Build
import android.os.Parcelable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.regex.Pattern

/** La montre appairée : son adresse (gardée dans les préférences privées de Connect) et les gestes d'Android. */
@SuppressLint("MissingPermission")
class Appairage(context: Context, private val journal: Journal) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("montre", Context.MODE_PRIVATE)
    private val _appairee = MutableStateFlow(adresse != null)
    val appairee: StateFlow<Boolean> = _appairee.asStateFlow()

    /** L'adresse Bluetooth de la montre, ou null. Elle ne quitte jamais Connect. */
    val adresse: String? get() = prefs.getString(CLE_ADRESSE, null)?.takeIf { BluetoothAdapter.checkBluetoothAddress(it) }

    /** La prochaine connexion est la première après l'appairage (lue une fois). */
    @Synchronized
    fun prendrePremiere(): Boolean {
        val p = prefs.getBoolean(CLE_PREMIERE, false)
        if (p) prefs.edit().putBoolean(CLE_PREMIERE, false).apply()
        return p
    }

    private fun gestionnaire(): CompanionDeviceManager? = app.getSystemService(CompanionDeviceManager::class.java)
    fun adaptateur(): BluetoothAdapter? = app.getSystemService(BluetoothManager::class.java)?.adapter

    /**
     * Montre le choix d'Android (montres « Instinct 2… » à portée) ; le résultat revient à [activite] par
     * onActivityResult([DEMANDE]) puis [resultat].
     */
    fun demander(activite: Activity, echec: (String) -> Unit) {
        val cdm = gestionnaire() ?: return echec("appareils compagnons absents de ce téléphone")
        val filtre = BluetoothLeDeviceFilter.Builder().setNamePattern(Pattern.compile(NOMS)).build()
        val requete = AssociationRequest.Builder().addDeviceFilter(filtre).setSingleDevice(false).build()
        var lance = false
        val rappel = object : CompanionDeviceManager.Callback() {
            @Deprecated("Remplacé par onAssociationPending (Android 13)")
            override fun onDeviceFound(choix: IntentSender) = lancer(choix)

            override fun onAssociationPending(choix: IntentSender) = lancer(choix)

            private fun lancer(choix: IntentSender) {
                if (lance) return
                lance = true
                try {
                    @Suppress("DEPRECATION")
                    activite.startIntentSenderForResult(choix, DEMANDE, null, 0, 0, 0)
                } catch (_: IntentSender.SendIntentException) {
                    echec("choix de la montre impossible")
                }
            }

            override fun onFailure(erreur: CharSequence?) {
                journal.note(Evenement.AppairageEchoue)
                echec("aucune montre Instinct 2 trouvée")
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            cdm.associate(requete, app.mainExecutor, rappel)
        } else {
            @Suppress("DEPRECATION")
            cdm.associate(requete, rappel, null)
        }
    }

    /** Le retour du choix d'Android : la montre choisie est gardée, liée (bond) et observée. */
    fun resultat(code: Int, donnees: Intent?): Boolean {
        if (code != Activity.RESULT_OK || donnees == null) {
            journal.note(Evenement.AppairageEchoue)
            return false
        }
        val appareil = appareilDe(donnees)
        if (appareil == null) {
            journal.note(Evenement.AppairageEchoue)
            return false
        }
        // Comme Gadgetbridge : le lien Bluetooth après l'association, s'il n'existe pas déjà.
        runCatching { if (appareil.bondState != BluetoothDevice.BOND_BONDED) appareil.createBond() }
        prefs.edit().putString(CLE_ADRESSE, appareil.address.uppercase(Locale.ROOT)).putBoolean(CLE_PREMIERE, true).apply()
        observer(true)
        journal.note(Evenement.AppairageFait)
        _appairee.value = true
        return true
    }

    @Suppress("DEPRECATION")
    private fun appareilDe(donnees: Intent): BluetoothDevice? {
        val extra: Parcelable? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            donnees.getParcelableExtra(CompanionDeviceManager.EXTRA_DEVICE, Parcelable::class.java)
        } else {
            donnees.getParcelableExtra(CompanionDeviceManager.EXTRA_DEVICE)
        }
        when (extra) {
            is BluetoothDevice -> return extra
            is ScanResult -> return extra.device
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val info = donnees.getParcelableExtra(CompanionDeviceManager.EXTRA_ASSOCIATION, AssociationInfo::class.java)
            val mac = info?.deviceMacAddress?.toString()?.uppercase(Locale.ROOT) ?: return null
            return adaptateur()?.getRemoteDevice(mac)
        }
        return null
    }

    /** Android prévient Connect (PresenceService) quand la montre revient à portée : Android 12 et plus. */
    @Suppress("DEPRECATION")
    fun observer(actif: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val a = adresse ?: return
        val cdm = gestionnaire() ?: return
        runCatching { if (actif) cdm.startObservingDevicePresence(a) else cdm.stopObservingDevicePresence(a) }
    }

    /** Oublier : plus d'observation, plus de lien Bluetooth, plus d'association, plus d'adresse. */
    @Suppress("DEPRECATION")
    fun oublier() {
        val a = adresse
        if (a != null) {
            observer(false)
            val cdm = gestionnaire()
            val association = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                runCatching { cdm?.myAssociations?.firstOrNull { it.deviceMacAddress?.toString()?.equals(a, true) == true } }.getOrNull()
            } else null
            var lienRetire = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && association != null && cdm != null) {
                lienRetire = runCatching { cdm.removeBond(association.id) }.getOrDefault(false)
            }
            if (!lienRetire) runCatching {
                // Comme Gadgetbridge avant Android 16 : removeBond n'est pas public.
                val appareil = adaptateur()?.getRemoteDevice(a)
                if (appareil != null && appareil.bondState != BluetoothDevice.BOND_NONE) {
                    appareil.javaClass.getMethod("removeBond").invoke(appareil)
                }
            }
            runCatching {
                if (association != null) cdm?.disassociate(association.id) else cdm?.disassociate(a)
            }
        }
        prefs.edit().clear().apply()
        _appairee.value = false
    }

    companion object {
        const val DEMANDE = 4207
        /** Les Instinct 2 et leurs variantes (Solar, 2S, 2X, SolTac…), comme les coordinateurs de Gadgetbridge. */
        const val NOMS = "^Instinct 2.*"
        private const val CLE_ADRESSE = "adresse"
        private const val CLE_PREMIERE = "premiere"
    }
}
