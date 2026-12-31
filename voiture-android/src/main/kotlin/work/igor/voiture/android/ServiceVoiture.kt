package work.igor.voiture.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import work.igor.voiture.android.bluetooth.Liaisons
import work.igor.voiture.android.bluetooth.RelanceBluetooth

/**
 * La lecture de la voiture, au premier plan (type « appareil connecté »). Elle ne dépend pas de la connexion au site :
 * elle démarre sans réseau et sans appairage. Tout le travail est dans [Collecte] ; ici, seulement ce qui est
 * d'Android : la notification, les réveils de l'appareil, la vie du service.
 */
class ServiceVoiture : Service() {
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tache: Job? = null
    private var ecoute = false
    private var dernierTexte = ""

    /**
     * Un autoradio s'endort avec le contact au lieu de redémarrer : quand l'écran se rallume ou que le Bluetooth
     * revient, on réessaie tout de suite au lieu d'attendre.
     */
    private val reveil = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val reveille = when (intent.action) {
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> true
                BluetoothAdapter.ACTION_STATE_CHANGED -> intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) == BluetoothAdapter.STATE_ON
                else -> false
            }
            if (reveille) Voiture.collecte?.reveil()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Voiture.service = this
        getSystemService(NotificationManager::class.java)
            ?.createNotificationChannel(NotificationChannel(CANAL, "Lecture de la voiture", NotificationManager.IMPORTANCE_LOW))
        val filtre = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        // L'annonce du Bluetooth vient de son propre processus : le récepteur doit être ouvert (dit à partir d'Android 13)
        runCatching {
            if (Niveaux.recepteurDeclare(Build.VERSION.SDK_INT)) registerReceiver(reveil, filtre, Context.RECEIVER_EXPORTED)
            else registerReceiver(reveil, filtre)
            ecoute = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Voiture.enMarche = true
        if (!premierPlan("Démarrage…")) { arrete(false, "Android a refusé la lecture au premier plan."); return START_NOT_STICKY }
        val reglages = ReglagesVoiture(this).reglages
        // Android relance un service tué : les mêmes règles valent alors
        if (!reglages.autoradio || Voiture.arreteParLUtilisateur) { arrete(false); return START_NOT_STICKY }
        val b = Voiture.branche(this)
        if (b == null) { arrete(false, "La lecture de la voiture n'est pas branchée dans cette version."); return START_NOT_STICKY }
        val collecte = Collecte(
            reglages = reglages,
            liaisons = { a, echecs -> Liaisons.cree(this, a, Voiture.journal, echecs) },
            moteurs = b.moteur, trajets = b.trajets, envoyeur = b.envoyeur,
            horloge = HorlogeAndroid, journal = Voiture.journal, etat = Voiture.etatVivant, dit = ::notifie,
            secours = RelanceBluetooth(applicationContext, Voiture.journal), gene = ::ancienneApplication,
            releves = b.releves, disque = Dispatchers.IO,
        )
        Voiture.collecte = collecte
        runCatching { b.gpsUsb?.invoke(reglages.gpsUsb) }
        val ancienne = tache
        tache = portee.launch {
            ancienne?.cancelAndJoin()
            collecte.tourne()
        }
        return START_STICKY
    }

    /** Arrête la lecture et le service. [parLUtilisateur] : le trajet en cours se ferme et part dans la file. */
    internal fun arrete(parLUtilisateur: Boolean, message: String? = null) {
        val collecte = Voiture.collecte
        Voiture.collecte = null
        Voiture.enMarche = false
        if (parLUtilisateur) collecte?.termineTrajet()
        val t = tache
        tache = null
        if (t != null) t.invokeOnCompletion { Voiture.aLArret(message) } else Voiture.aLArret(message)
        t?.cancel()
        runCatching { Voiture.branche(this)?.gpsUsb?.invoke(false) }
        if (message != null) Voiture.journal.note(message)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (ecoute) runCatching { unregisterReceiver(reveil) }
        if (Voiture.service === this) {
            Voiture.service = null
            Voiture.collecte = null
            Voiture.enMarche = false
        }
        portee.cancel()
        super.onDestroy()
    }

    /** Le type du service n'existe qu'à partir d'Android 10 ; Android 14 le refuse sans le Bluetooth permis. */
    private fun premierPlan(texte: String): Boolean = runCatching {
        if (Niveaux.serviceType(Build.VERSION.SDK_INT)) startForeground(NOTIFICATION, notification(texte), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        else startForeground(NOTIFICATION, notification(texte))
    }.onFailure { Voiture.journal.note("Premier plan refusé : ${it.javaClass.simpleName}") }.isSuccess

    private fun notification(texte: String): Notification {
        val ouvre = packageManager.getLaunchIntentForPackage(packageName)
        return Notification.Builder(this, CANAL)
            .setContentTitle("Igor · voiture")
            .setContentText(texte)
            .setSmallIcon(R.drawable.ic_voiture)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .apply { if (ouvre != null) setContentIntent(PendingIntent.getActivity(this@ServiceVoiture, 0, ouvre, PendingIntent.FLAG_IMMUTABLE)) }
            .build()
    }

    /** L'ancienne application OBD, si elle est restée installée, prend l'adaptateur en même temps qu'Igor. */
    private fun ancienneApplication(): String? =
        if (runCatching { packageManager.getApplicationInfo(ANCIENNE, 0).enabled }.getOrDefault(false)) "l'ancienne application OBD est encore installée et peut tenir l'adaptateur : désinstallez-la"
        else null

    private fun notifie(texte: String) {
        if (texte == dernierTexte || Voiture.collecte == null) return
        dernierTexte = texte
        runCatching { getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION, notification(texte)) }
    }

    private companion object {
        const val CANAL = "voiture"
        const val ANCIENNE = "com.frodrigues.obdmqtt"
        const val NOTIFICATION = 4071
    }
}
