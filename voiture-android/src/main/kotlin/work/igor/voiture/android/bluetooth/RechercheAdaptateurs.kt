package work.igor.voiture.android.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import work.igor.voiture.android.Adaptateur
import work.igor.voiture.android.Lien
import work.igor.voiture.android.Niveaux

sealed interface Association {
    data object Repos : Association
    data class EnCours(val adresse: String) : Association
    data class Faite(val adresse: String) : Association
    data class Ratee(val adresse: String) : Association
}

/**
 * La recherche et l'association des adaptateurs dans l'application, pour les autoradios dont l'écran Bluetooth ne
 * montre que des téléphones : la recherche classique (Vgate iCar Pro Bluetooth 3.0) et la recherche BLE (version
 * BLE 4.0) tournent ensemble, et l'association répond elle-même au code (1234, puis 0000 : les codes d'usine des
 * ELM327). Les permissions sont vérifiées par l'appelant. Porté du `BluetoothScanner` de l'ancienne application OBD.
 */
@SuppressLint("MissingPermission")
class RechercheAdaptateurs(private val contexte: Context, private val sdk: Int = Build.VERSION.SDK_INT) {
    private val bluetooth: BluetoothAdapter? = contexte.getSystemService(BluetoothManager::class.java)?.adapter
    private val main = Handler(Looper.getMainLooper())

    private val _trouves = MutableStateFlow<List<Adaptateur>>(emptyList())
    val trouves: StateFlow<List<Adaptateur>> = _trouves.asStateFlow()
    private val _enRecherche = MutableStateFlow(false)
    val enRecherche: StateFlow<Boolean> = _enRecherche.asStateFlow()
    private val _association = MutableStateFlow<Association>(Association.Repos)
    val association: StateFlow<Association> = _association.asStateFlow()

    /** Les codes encore à essayer pour l'appareil en cours d'association. */
    private var codes: List<String> = emptyList()
    private var enAssociation: String? = null
    private var inscrit = false
    private val fin = Runnable { arrete() }

    val disponible: Boolean get() = bluetooth != null
    val allume: Boolean get() = bluetooth?.isEnabled == true

    private val recepteur = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val appareil = intent.appareil() ?: return
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val nom = intent.getStringExtra(BluetoothDevice.EXTRA_NAME) ?: runCatching { appareil.name }.getOrNull()
                    ajoute(appareil, nom, appareil.type == BluetoothDevice.DEVICE_TYPE_LE)
                }
                BluetoothDevice.ACTION_PAIRING_REQUEST -> {
                    // Un autoradio peut n'avoir aucune fenêtre d'association : on répond au code nous-mêmes
                    val variante = intent.getIntExtra(BluetoothDevice.EXTRA_PAIRING_VARIANT, -1)
                    if (variante == BluetoothDevice.PAIRING_VARIANT_PIN && appareil.address == enAssociation) {
                        val code = codes.firstOrNull() ?: CODES.first()
                        runCatching { appareil.setPin(code.toByteArray()) }.onSuccess { abortBroadcast() }
                    }
                }
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    if (appareil.address != enAssociation) return
                    when (intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)) {
                        BluetoothDevice.BOND_BONDED -> {
                            enAssociation = null
                            _association.value = Association.Faite(appareil.address)
                            ajoute(appareil, runCatching { appareil.name }.getOrNull(), appareil.type == BluetoothDevice.DEVICE_TYPE_LE)
                        }
                        BluetoothDevice.BOND_NONE -> {
                            // Mauvais code : le suivant, après un court répit
                            codes = codes.drop(1)
                            if (codes.isNotEmpty()) main.postDelayed({ if (enAssociation == appareil.address) lanceAssociation(appareil.address) }, REPIT_MS)
                            else { enAssociation = null; _association.value = Association.Ratee(appareil.address) }
                        }
                    }
                }
            }
        }
    }

    private val rappelBle = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            ajoute(result.device, result.scanRecord?.deviceName ?: runCatching { result.device.name }.getOrNull(), ble = true)
        }
    }

    /** Demande à l'utilisateur d'allumer le Bluetooth (fenêtre du système). */
    fun demandeAllumage(): Boolean =
        runCatching { contexte.startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

    fun cherche(dureeMs: Long = DUREE_MS) {
        val b = bluetooth ?: return
        inscris()
        arrete()
        _trouves.value = Adaptateurs.associes(contexte)
        _enRecherche.value = true
        runCatching { b.startDiscovery() }
        runCatching { b.bluetoothLeScanner?.startScan(rappelBle) }
        main.postDelayed(fin, dureeMs)
    }

    fun arrete() {
        main.removeCallbacks(fin)
        val b = bluetooth ?: return
        runCatching { if (b.isDiscovering) b.cancelDiscovery() }
        runCatching { b.bluetoothLeScanner?.stopScan(rappelBle) }
        _enRecherche.value = false
    }

    /** Associe un adaptateur classique en essayant chaque code à son tour ; la suite est dans [association]. */
    fun associe(adresse: String, codes: List<String> = CODES): Boolean {
        val b = bluetooth ?: return false
        inscris()
        arrete()  // la recherche ralentit l'association
        if (runCatching { b.getRemoteDevice(adresse).bondState }.getOrNull() == BluetoothDevice.BOND_BONDED) {
            _association.value = Association.Faite(adresse)
            return true
        }
        this.codes = codes
        enAssociation = adresse
        return lanceAssociation(adresse)
    }

    private fun lanceAssociation(adresse: String): Boolean {
        _association.value = Association.EnCours(adresse)
        val lancee = bluetooth?.let { b -> runCatching { b.getRemoteDevice(adresse).createBond() }.getOrDefault(false) } == true
        if (!lancee) {
            enAssociation = null
            _association.value = Association.Ratee(adresse)
        }
        return lancee
    }

    fun libere() {
        main.removeCallbacksAndMessages(null)
        arrete()
        if (inscrit) {
            runCatching { contexte.unregisterReceiver(recepteur) }
            inscrit = false
        }
    }

    private fun inscris() {
        if (inscrit) return
        val filtre = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_PAIRING_REQUEST)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            priority = IntentFilter.SYSTEM_HIGH_PRIORITY - 1
        }
        // Envoyées par le processus du Bluetooth : le récepteur doit être ouvert (dit à partir d'Android 13)
        runCatching {
            if (Niveaux.recepteurDeclare(sdk)) contexte.registerReceiver(recepteur, filtre, Context.RECEIVER_EXPORTED)
            else contexte.registerReceiver(recepteur, filtre)
            inscrit = true
        }
    }

    private fun ajoute(appareil: BluetoothDevice, nom: String?, ble: Boolean) {
        val nouveau = Adaptateur(appareil.address, nom, ble = ble, associe = appareil.bondState == BluetoothDevice.BOND_BONDED, lien = if (ble) Lien.BLE else Lien.AUTO)
        _trouves.value = fusionne(_trouves.value, nouveau)
    }

    private fun Intent.appareil(): BluetoothDevice? =
        if (Niveaux.extraType(sdk)) getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        else @Suppress("DEPRECATION") getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)

    companion object {
        val CODES = listOf("1234", "0000")
        private const val REPIT_MS = 1_500L
        const val DUREE_MS = 15_000L

        /** Un appareil revu garde son nom s'il en avait un, et reste associé s'il l'était. */
        fun fusionne(liste: List<Adaptateur>, nouveau: Adaptateur): List<Adaptateur> =
            if (liste.none { it.adresse == nouveau.adresse }) liste + nouveau
            else liste.map { if (it.adresse != nouveau.adresse) it else it.copy(nom = it.nom ?: nouveau.nom, associe = it.associe || nouveau.associe) }
    }
}
