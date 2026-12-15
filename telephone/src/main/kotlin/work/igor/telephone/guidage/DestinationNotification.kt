package work.igor.telephone.guidage

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import work.igor.commun.DeviceRules
import work.igor.commun.explorer.TrajetDemande
import work.igor.commun.explorer.TrajetsDemandes
import work.igor.telephone.Explorer
import work.igor.telephone.Notices
import work.igor.telephone.R

/**
 * L'ordre « destination » d'Igor (contrat L3 ↔ L6 du « mur complet ») : une notification « Itinéraire vers <nom> ».
 * La toucher ouvre Explorer sur ce lieu, le choix du trajet prêt, le mode reçu présélectionné ; rien ne part seul
 * (Explorer : EtatItineraires.demandeDeDehors). Le téléphone seulement : ni la tablette, ni l'autoradio. Le nom et la
 * position ne vont jamais au journal ; sur l'écran verrouillé, seulement une phrase neutre.
 */
object DestinationNotification {
    private const val CANAL = "destinations"
    private const val JOURNAL = "IgorDestination"
    /** Une seule à la fois : la dernière proposée remplace la précédente. */
    private val ID = DeviceRules.notificationId("ordre-destination")

    fun montre(ctx: Context, t: TrajetDemande) {
        val c = ctx.applicationContext
        if (!DeviceRules.destination(work.igor.telephone.Store(c).role)) return
        if (!Explorer.present(c)) { Log.i(JOURNAL, "destination reçue : Explorer n'est pas dans cette application"); return }
        if (!Notices.allowed(c)) { Log.i(JOURNAL, "destination reçue : notifications refusées"); return }
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANAL, "Itinéraires proposés par Igor", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "« Itinéraire vers … » : touchez pour voir le trajet dans Explorer. Rien ne part tout seul."
        })
        val ouvre = Intent().setComponent(ComponentName(c.packageName, Explorer.ACTIVITE))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(TrajetsDemandes.EXTRA_JETON, TrajetsDemandes.jeton)
            .putExtra(TrajetsDemandes.EXTRA_NOM, t.nom)
            .putExtra(TrajetsDemandes.EXTRA_LAT, t.point.lat)
            .putExtra(TrajetsDemandes.EXTRA_LON, t.point.lon)
            .putExtra(TrajetsDemandes.EXTRA_MODE, t.mode.cle)
        val pi = PendingIntent.getActivity(c, ID, ouvre, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val titre = TrajetsDemandes.titre(t)
        val n = NotificationCompat.Builder(c, CANAL)
            .setSmallIcon(R.drawable.ic_igor)
            .setContentTitle(titre)
            .setContentText("${t.mode.nom} · touchez pour voir le trajet dans Explorer")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pi)
            .addAction(0, "Voir le trajet", pi)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(NotificationCompat.Builder(c, CANAL).setSmallIcon(R.drawable.ic_igor).setContentTitle("Igor")
                .setContentText("Igor vous propose un itinéraire").build())
            .build()
        try { NotificationManagerCompat.from(c).notify(ID, n) } catch (_: SecurityException) {}
    }
}
