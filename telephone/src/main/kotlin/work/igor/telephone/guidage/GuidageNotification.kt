package work.igor.telephone.guidage

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import work.igor.commun.guidage.GuidageEnCours
import work.igor.commun.guidage.ResumeGuidage
import work.igor.commun.guidage.VeilleVoiture
import work.igor.telephone.Connection
import work.igor.telephone.ConnectionListener
import work.igor.telephone.ConnectionService
import work.igor.telephone.Explorer
import work.igor.telephone.MainActivity
import work.igor.telephone.Notices
import work.igor.telephone.R
import work.igor.telephone.actions.CarLink
import java.lang.ref.WeakReference

/**
 * Le guidage d'Explorer quand il continue sans l'écran (décision du 6 décembre 2026), côté application : le moteur
 * (explorer-ecrans, SessionGuidage) publie le guidage actif dans `commun` ([GuidageEnCours]) ; ici :
 *
 * - la notification « Guidage en cours » (la prochaine manœuvre en texte court, « Ouvrir la carte », « Arrêter ») ;
 * - l'arrêt quand le téléphone n'est plus dans la voiture (Bluetooth de la voiture, [CarLink]) depuis 3 minutes, et
 *   le plafond du guidage à pied (20 minutes sans avancer, 4 heures au plus) ;
 * - le service permanent revu à chaque début et fin de guidage : il prend le type « position » pendant le guidage
 *   (ConnectionService.foregroundType), pour que la position arrive Explorer fermé. Le premier passage se fait
 *   pendant que l'écran d'Explorer est ouvert (on part depuis la carte ou l'autoradio) : Android l'accepte alors.
 *
 * Sans le service permanent (connexion éteinte), la notification et l'arrêt marchent tant qu'Android garde l'application.
 */
object GuidageNotification : ConnectionListener {
    const val PAS_MS = 15_000L
    private const val CANAL = "guidage"
    private const val NOTIF_ID = Notices.GUIDAGE_ID
    private const val EXPLORER = "work.igor.explorer.ExplorerActivity"

    private var service: WeakReference<Context>? = null
    private var branchee = false

    /** Une fois, au démarrage de l'application (IgorApp). */
    fun branche(ctx: Context) {
        if (branchee) return
        branchee = true
        val app = ctx.applicationContext
        Connection.register(this)
        val portee = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        portee.launch {
            GuidageEnCours.resume.map { it != null }.distinctUntilChanged().collect {
                (service?.get() as? ConnectionService)?.refreshForeground()
            }
        }
        portee.launch {
            // Au plus une mise à jour toutes les 2 s (la distance change à chaque seconde) : un StateFlow ne garde que la dernière.
            GuidageEnCours.resume.collect { r ->
                runCatching { if (r == null) efface(app) else montre(app, r) }
                if (r != null) delay(2_000)
            }
        }
        portee.launch { veille(GuidageEnCours.resume, CarLink.connected, System::currentTimeMillis, { GuidageEnCours.arreter() }) }
    }

    override fun onStarted(service: Context) {
        this.service = WeakReference(service)
        // Un guidage déjà en cours quand le service (re)démarre : le type « position » tout de suite.
        if (GuidageEnCours.actif) (service as? ConnectionService)?.refreshForeground()
    }

    override fun onStopped(service: Context) {
        if (this.service?.get() === service) this.service = null
    }

    /**
     * Pendant chaque guidage : regardé toutes les [PAS_MS], arrêté après 3 minutes hors de la voiture, ou, à pied,
     * après 20 minutes sans se rapprocher de la destination ou 4 heures au plus ([VeilleVoiture]).
     */
    internal suspend fun veille(resume: StateFlow<ResumeGuidage?>, enVoiture: StateFlow<Boolean>, horloge: () -> Long, arrete: () -> Unit) {
        resume.map { it != null }.distinctUntilChanged().collectLatest { actif ->
            if (!actif) return@collectLatest
            val v = VeilleVoiture()
            while (true) {
                if (v.regarde(enVoiture.value, horloge(), resume.value?.restantM)) { arrete(); return@collectLatest }
                delay(PAS_MS)
            }
        }
    }

    private fun canal(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CANAL, "Guidage en cours", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Le guidage d'Explorer qui continue quand la carte n'est pas à l'écran."
            })
    }

    private fun montre(c: Context, r: ResumeGuidage) {
        canal(c)
        val carte = PendingIntent.getActivity(c, 8, versLaCarte(c), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val arret = PendingIntent.getBroadcast(c, 9, Intent(c, ArretGuidage::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(c, CANAL)
            .setSmallIcon(R.drawable.ic_igor)
            .setContentTitle("Guidage en cours" + if (r.destination.isBlank()) "" else " · ${r.destination}")
            .setContentText(r.texte)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            // Écran verrouillé : « Guidage en cours » seulement, ni destination ni manœuvre.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(versionPublique(c))
            .setContentIntent(carte)
            .addAction(0, "Ouvrir la carte", carte)
            .addAction(0, "Arrêter", arret)
            .build()
        c.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, n)
    }

    /** Ce que montre l'écran verrouillé : le titre seul, sans destination, sans manœuvre, sans bouton. */
    private fun versionPublique(c: Context) = NotificationCompat.Builder(c, CANAL)
        .setSmallIcon(R.drawable.ic_igor)
        .setContentTitle("Guidage en cours")
        .setOngoing(true).setSilent(true)
        .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
        .build()

    private fun efface(c: Context) { c.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID) }

    /** Explorer (l'écran retrouve le guidage en cours), ou l'application si Explorer n'est pas dans l'APK. */
    private fun versLaCarte(c: Context): Intent =
        if (Explorer.present(c)) Intent().setComponent(ComponentName(c.packageName, EXPLORER))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        else Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

/** « Arrêter » de la notification : comme « Arrêter » sur la carte. Privé (non exporté) : seule la notification l'appelle. */
class ArretGuidage : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!GuidageEnCours.arreter()) runCatching { context.getSystemService(NotificationManager::class.java).cancel(Notices.GUIDAGE_ID) }
    }
}
