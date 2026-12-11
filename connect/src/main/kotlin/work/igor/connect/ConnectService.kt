// Igor Connect (AGPL-3.0, voir LICENSE) : le service qu'Igor lie, et le premier plan qui tient la montre.
package work.igor.connect

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import android.os.RemoteException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import work.igor.connect.contrat.Canal
import work.igor.connect.contrat.DeConnect
import work.igor.connect.contrat.DonneesAgps
import work.igor.connect.contrat.EnvoyerParcours
import work.igor.connect.contrat.ImporterFit
import work.igor.connect.contrat.Fichier
import work.igor.connect.contrat.PointsFichier
import work.igor.connect.contrat.Wire
import java.io.File

/**
 * Exporté seulement aux applications qui ont la permission de signature (manifeste) ; en plus, chaque message doit
 * venir du paquet d'Igor (Canal.PAQUET_IGOR), vérifié par l'uid de l'expéditeur. Un seul client : le dernier Messenger
 * d'Igor (replyTo) remplace le précédent ; à sa mort, le pouls en direct s'arrête.
 *
 * Le service est aussi démarré au premier plan (« appareil connecté ») tant qu'une montre est appairée.
 */
class ConnectService : Service() {
    private lateinit var connect: Connect
    private var clientCourant: Messenger? = null
    private var suivi: Job? = null
    private val messager by lazy { Messenger(Handler(Looper.getMainLooper()) { recevoir(it); true }) }

    override fun onCreate() {
        super.onCreate()
        connect = Connect.de(this)
        suivi = connect.scope.launch {
            connect.appairage.appairee.collect { appairee -> if (!appairee) quitterLePremierPlan() }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = if (intent?.action == Canal.ACTION) messager.binder else null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!connect.appairage.appairee.value) {
            quitterLePremierPlan()
            return START_NOT_STICKY
        }
        try {
            val n = notification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(NOTIFICATION, n)
            }
        } catch (_: Exception) {
            connect.journal.note(Evenement.PremierPlanImpossible)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onUnbind(intent: Intent?): Boolean {
        partir()
        return false
    }

    override fun onDestroy() {
        suivi?.cancel()
        partir()
        super.onDestroy()
    }

    private fun quitterLePremierPlan() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // ---------- Les messages d'Igor ----------

    private fun recevoir(msg: Message) {
        if (msg.what != Canal.QUOI_JSON && msg.what != Canal.QUOI_FICHIER) return
        if (!estIgor(msg.sendingUid)) {
            connect.journal.note(Evenement.ClientRefuse)
            fermerDescripteur(msg)
            return
        }
        msg.replyTo?.let { if (it != clientCourant) lier(it) }
        val texte = msg.data?.getString(Canal.CLE_JSON)
        val ordre = texte?.let { Wire.decodeVersConnect(it) } // version plus récente, type inconnu : ignoré
        if (msg.what == Canal.QUOI_FICHIER) {
            val pfd = descripteur(msg)
            when (ordre) {
                // Les points sont lus hors du fil principal, bornés à ce que l'en-tête annonce.
                is EnvoyerParcours -> connect.scope.launch(Dispatchers.IO) {
                    connect.pilote.parcours(ordre, pfd?.let { lireExactement(it, ordre.points.toLong() * PointsFichier.OCTETS) })
                }
                // Un fichier de l'historique de Gadgetbridge : jamais plus de 10 Mo lus (le pilote refuse au-delà).
                is ImporterFit -> connect.scope.launch(Dispatchers.IO) {
                    val octets = if (ordre.taille in 1..ImporterFit.TAILLE_MAX) pfd?.let { lireExactement(it, ordre.taille) } else { fermer(pfd); null }
                    connect.pilote.importer(ordre, octets)
                }
                // Des données satellites choisies dans Igor : 1 Mo au plus (Connect refuse au-delà, sans rien lire).
                is DonneesAgps -> connect.scope.launch(Dispatchers.IO) {
                    val octets = if (ordre.taille in 1..DonneesAgps.TAILLE_MAX) pfd?.let { lireExactement(it, ordre.taille) } else { fermer(pfd); null }
                    connect.pilote.agps(ordre, octets)
                }
                else -> fermer(pfd)
            }
            return
        }
        if (ordre != null) connect.pilote.recevoir(ordre)
    }

    private fun descripteur(msg: Message): ParcelFileDescriptor? = try {
        val b = msg.data ?: return null
        b.classLoader = ParcelFileDescriptor::class.java.classLoader
        @Suppress("DEPRECATION")
        b.getParcelable(Canal.CLE_FICHIER) as? ParcelFileDescriptor
    } catch (_: Exception) {
        null
    }

    private fun fermerDescripteur(msg: Message) = fermer(descripteur(msg))

    private fun fermer(pfd: ParcelFileDescriptor?) {
        try {
            pfd?.close()
        } catch (_: Exception) {
        }
    }

    /** Exactement [attendu] octets : un de plus ou de moins, et le fichier est refusé (null). */
    private fun lireExactement(pfd: ParcelFileDescriptor, attendu: Long): ByteArray? = try {
        ParcelFileDescriptor.AutoCloseInputStream(pfd).use { entree ->
            val tampon = ByteArray((attendu + 1).toInt())
            var lu = 0
            while (lu < tampon.size) {
                val n = entree.read(tampon, lu, tampon.size - lu)
                if (n < 0) break
                lu += n
            }
            if (lu.toLong() == attendu) tampon.copyOf(lu) else null
        }
    } catch (_: Exception) {
        null
    }

    private fun estIgor(uid: Int): Boolean =
        uid >= 0 && packageManager.getPackagesForUid(uid)?.contains(Canal.PAQUET_IGOR) == true

    private fun lier(m: Messenger) {
        clientCourant = m
        val sortie = SortieMessenger(m)
        try {
            m.binder.linkToDeath({ Handler(Looper.getMainLooper()).post { if (clientCourant == m) partir() } }, 0)
        } catch (_: RemoteException) {
            partir()
            return
        }
        connect.pilote.client = sortie
        connect.journal.note(Evenement.IgorLie)
        connect.pilote.annoncer()
    }

    private fun partir() {
        if (clientCourant == null) return
        clientCourant = null
        connect.pilote.clientParti()
        connect.journal.note(Evenement.IgorParti)
    }

    /** Ce que Connect envoie à Igor : un message JSON, ou la réponse à Lire avec le fichier en lecture seule. */
    private inner class SortieMessenger(private val destinataire: Messenger) : Sortie {
        override fun message(m: DeConnect) = envoyer(Canal.QUOI_JSON, Bundle().apply { putString(Canal.CLE_JSON, Wire.encode(m)) })

        override fun fichier(entete: Fichier, chemin: File) {
            val pfd = ParcelFileDescriptor.open(chemin, ParcelFileDescriptor.MODE_READ_ONLY)
            try {
                envoyer(Canal.QUOI_FICHIER, Bundle().apply {
                    putString(Canal.CLE_JSON, Wire.encode(entete))
                    putParcelable(Canal.CLE_FICHIER, pfd)
                })
            } finally {
                pfd.close() // le message emporte sa propre copie du descripteur
            }
        }

        private fun envoyer(quoi: Int, donnees: Bundle) {
            try {
                destinataire.send(Message.obtain(null, quoi).apply { data = donnees })
            } catch (_: RemoteException) {
                Handler(Looper.getMainLooper()).post { if (clientCourant == destinataire) partir() }
            }
        }
    }

    // ---------- Le premier plan ----------

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel(CANAL, "Montre", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Igor Connect garde la liaison avec la montre."
                setShowBadge(false)
            })
        }
        val ouvrir = PendingIntent.getActivity(
            this, 0, Intent(this, EssaiActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, CANAL) else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return b.setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Igor Connect")
            .setContentText("La montre est reliée à Igor.")
            .setContentIntent(ouvrir)
            .setOngoing(true)
            .setShowWhen(false)
            .build()
    }

    companion object {
        private const val NOTIFICATION = 1
        private const val CANAL = "montre"

        /** Démarre le service au premier plan (une montre est appairée) ; un refus d'Android est noté au journal. */
        fun tenir(context: Context, journal: Journal) {
            try {
                val i = Intent(context, ConnectService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i) else context.startService(i)
            } catch (_: Exception) {
                journal.note(Evenement.PremierPlanImpossible)
            }
        }
    }
}
