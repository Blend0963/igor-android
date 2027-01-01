package work.igor.telephone.socle

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import work.igor.commun.LinkStatus
import work.igor.commun.explorer.EntreesMontee
import work.igor.commun.explorer.GesteMontee
import work.igor.commun.explorer.MonteeVoiture
import work.igor.commun.liaison.LiaisonContrat
import work.igor.commun.liaison.OrdreLiaison
import work.igor.commun.liaison.ResultatLiaison
import work.igor.commun.voiture.LienVoiture
import work.igor.telephone.ConnectionListener
import work.igor.telephone.Notices
import work.igor.telephone.R
import work.igor.telephone.actions.Abilities
import work.igor.telephone.actions.Abilities.carAddress
import work.igor.telephone.actions.CarLink

/**
 * La montée en voiture, sur la connexion permanente (logique : commun, MonteeVoiture) : le téléphone posé sur le socle
 * (chargeur sans fil) pendant que la voiture tourne (`event: voiture`) ou que son autoradio est en ligne
 * (`event: autoradio`) allume son Bluetooth et se connecte à l'appareil de la voiture par Igor Liaison ; sans elle, ou
 * si elle échoue, la demande d'Android et la notification « Téléphone non connecté à la voiture ».
 * Réglage « Allumer et connecter le Bluetooth… » (`socle-sans-fil`, allumé au départ), sur un téléphone seulement, avec
 * l'appareil de la voiture choisi et l'accès au Bluetooth accordé. Ici, seulement Android. Fil principal.
 */
@SuppressLint("StaticFieldLeak")
object MonteeLink : ConnectionListener {
    private var app: Context? = null
    private var scope: CoroutineScope? = null
    private var machine = MonteeVoiture()
    private var surSocle = false
    private var marche = false
    private val _autoradio = MutableStateFlow(false)
    private val autoradio: Boolean get() = _autoradio.value
    /** L'autoradio du même propriétaire est en ligne, suivi en direct. */
    val autoradioEnDirect: StateFlow<Boolean> = _autoradio.asStateFlow()
    private var connecte = false
    private val lien = LienVoiture()

    fun voulu(c: Context): Boolean = Abilities.phone(c) && Abilities.dockWireless(c) && c.carAddress != null &&
        (Abilities.bluetoothPermission()?.let { Abilities.has(c, it) } ?: true)

    /** Le site dit si la voiture du même propriétaire tourne ; lu sur le fil du flux, appliqué sur le fil principal. */
    fun voitureEnMarche(v: Boolean) = principal { if (marche != v) { marche = v; change() } }

    /** L'autoradio du même propriétaire est en ligne (dit par le site), pour le guidage (croquis 144). */
    val autoradioVu: Boolean get() = autoradio

    private val _enVoiture = MutableStateFlow(false)
    /** Le téléphone est sur le socle d'une voiture en marche, ou dont l'autoradio est en ligne. */
    val enVoiture: StateFlow<Boolean> = _enVoiture.asStateFlow()

    /** Le site dit si l'autoradio du même propriétaire est en ligne (un site ancien ne le dit jamais). */
    fun autoradioEnLigne(v: Boolean) = principal { if (autoradio != v) { _autoradio.value = v; change() } }

    override fun onStarted(service: Context) {
        app = service.applicationContext
        refresh()
    }

    override fun onStopped(service: Context) {
        arrete()
        marche = false; _autoradio.value = false
        app = null
    }

    override fun onStatus(status: LinkStatus) {
        // Le flux tombé, ni la voiture ni l'autoradio ne sont plus sus : le site les redit à la réouverture.
        if (status != LinkStatus.Connected) { voitureEnMarche(false); autoradioEnLigne(false) }
    }

    /** Les réglages relus (l'écran des capacités l'appelle) ; rien si la connexion ne tourne pas. */
    fun refresh() {
        val c = app ?: return
        if (voulu(c)) demarre(c) else arrete()
    }

    private fun principal(bloc: () -> Unit) { Handler(Looper.getMainLooper()).post(bloc) }

    private fun demarre(c: Context) {
        if (scope != null) { change(); return }
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = s
        machine = MonteeVoiture()
        canal(c)
        val filtre = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED); addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        // EXPORTED voulu, comme pour le socle : des diffusions protégées, que seul le système envoie.
        ContextCompat.registerReceiver(c, recepteur, filtre, ContextCompat.RECEIVER_EXPORTED)
        surSocle = sansFil(c)
        connecte = lien.commence(CarLink.lecture(c))
        change()
        s.launch {
            while (isActive) {
                delay(5_000)
                // Le chargeur sans fil n'a pas d'annonce à lui : relu ici (et au branchement).
                val sf = sansFil(c); val avant = connecte
                connecte = lien.relit(CarLink.lecture(c))
                if (sf != surSocle || connecte != avant) { surSocle = sf; change() } else applique(machine.tic(System.currentTimeMillis()))
            }
        }
    }

    private fun arrete() {
        val c = app
        scope?.cancel(); scope = null
        c?.let { runCatching { it.unregisterReceiver(recepteur) }; efface(it) }
        // Ce que le site a dit de la voiture reste su : il ne le redit qu'au changement.
        _enVoiture.value = false
    }

    private val recepteur = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_POWER_CONNECTED, Intent.ACTION_POWER_DISCONNECTED -> {
                    surSocle = sansFil(c)
                    // Posé sur le socle : la réponse du site est attendue, l'essai suivant n'attend pas son délai.
                    if (surSocle) work.igor.telephone.Connection.reprend(neuf = false)
                }
                BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    @Suppress("DEPRECATION") val d = i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                    val voulu = c.carAddress
                    if (d == null || voulu == null || !d.address.equals(voulu, ignoreCase = true)) return
                    connecte = lien.annonce(i.action == BluetoothDevice.ACTION_ACL_CONNECTED, CarLink.lecture(c))
                }
                BluetoothAdapter.ACTION_STATE_CHANGED -> if (i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) != BluetoothAdapter.STATE_ON) connecte = lien.commence(false)
                else -> return
            }
            change()
        }
    }

    private fun change() {
        val c = app ?: return
        if (scope == null) return
        _enVoiture.value = surSocle && (marche || autoradio)
        val e = EntreesMontee(
            voulu = voulu(c), surSocle = surSocle, voitureEnMarche = marche, autoradioEnLigne = autoradio,
            bluetooth = bluetoothAllume(c), connecte = connecte, liaison = Liaison.etat(c) == Liaison.Etat.Prete,
        )
        applique(machine.etat(e, System.currentTimeMillis()))
    }

    private fun applique(gestes: List<GesteMontee>) {
        val c = app ?: return
        for (g in gestes) when (g) {
            GesteMontee.Allume -> ordre(c, OrdreLiaison.Allume, null)
            GesteMontee.Connecte -> LiaisonContrat.adresse(c.carAddress)?.let { ordre(c, OrdreLiaison.Connecte, it) }
                ?: applique(machine.resultat(OrdreLiaison.Connecte, ResultatLiaison.Inconnu, System.currentTimeMillis()))
            GesteMontee.DemandeAllumage -> demandeAllumage(c)
            GesteMontee.NonConnecte -> nonConnecte(c)
            GesteMontee.Efface -> efface(c)
        }
    }

    private fun ordre(c: Context, o: OrdreLiaison, adresse: String?) {
        Liaison.envoie(c, o, adresse) { r ->
            if (scope == null) return@envoie
            // Pas de réponse (Liaison retirée entre-temps) : comme un refus.
            applique(machine.resultat(o, r ?: ResultatLiaison.Erreur, System.currentTimeMillis()))
            change()
        }
    }

    /** Ce qu'il manque en ce moment pour que le Bluetooth s'allume seul (écran des capacités). */
    fun resume(c: Context): String =
        MonteeVoiture.resume(sansFil(c), marche, autoradio, work.igor.telephone.Connection.status.value == LinkStatus.Connected)

    private fun bluetoothAllume(c: Context): Boolean =
        runCatching { c.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled }.getOrNull() == true

    /** Le téléphone charge sans fil (sur le socle). */
    fun sansFil(c: Context): Boolean {
        val branche = runCatching { c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
            ?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        return branche and BatteryManager.BATTERY_PLUGGED_WIRELESS != 0
    }

    // --- les deux notifications : Android ne permet pas d'ouvrir un écran depuis l'arrière-plan ---
    private fun canal(c: Context) {
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CANAL, "Connexion à la voiture", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Quand le téléphone, posé sur le socle, n'arrive pas à se connecter au Bluetooth de la voiture."
            })
    }

    private fun notifie(c: Context, id: Int, titre: String, texte: String, intent: Intent) {
        val n = NotificationCompat.Builder(c, CANAL)
            .setSmallIcon(R.drawable.ic_igor)
            .setContentTitle(titre)
            .setContentText(texte)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texte))
            .setAutoCancel(true).setOnlyAlertOnce(true)
            .setContentIntent(PendingIntent.getActivity(c, id, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .build()
        runCatching { c.getSystemService(NotificationManager::class.java).notify(id, n) }
    }

    private fun demandeAllumage(c: Context) = notifie(c, NOTIF_ALLUMER, "Allumer le Bluetooth pour la voiture",
        "Le téléphone est sur le socle et la voiture a démarré : touchez pour allumer le Bluetooth.", Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))

    private fun nonConnecte(c: Context) {
        c.getSystemService(NotificationManager::class.java).cancel(NOTIF_ALLUMER)
        notifie(c, NOTIF_CONNEXION, "Téléphone non connecté à la voiture",
            "Touchez pour ouvrir les réglages Bluetooth et choisir la voiture.", Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    }

    private fun efface(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.cancel(NOTIF_ALLUMER); nm.cancel(NOTIF_CONNEXION)
    }

    private const val CANAL = "voiture-connexion"
    private const val NOTIF_ALLUMER = Notices.MONTEE_ALLUMER_ID
    private const val NOTIF_CONNEXION = Notices.MONTEE_CONNEXION_ID
}
