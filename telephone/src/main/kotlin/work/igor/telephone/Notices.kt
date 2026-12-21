package work.igor.telephone

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import work.igor.commun.DeviceMessage
import work.igor.commun.DeviceRules
import work.igor.commun.LinkStatus
import work.igor.commun.text

/**
 * Les notifications d'Igor : le canal « Igor » (ses messages), la petite
 * notification permanente de la connexion, l'ouverture demandée par un ordre,
 * la sonnerie. Les textes sont toujours posés en texte brut.
 */
object Notices {
    /*
     * Tous les identifiants de notification de l'application, ici et nulle part ailleurs (essai : NoticesIdsTest).
     * Un identifiant partagé ferait qu'une notification en remplace ou en efface une autre. Les messages d'Igor
     * prennent 1000 et plus (DeviceRules.notificationId) ; tout ce qui est ici reste en dessous.
     */
    const val CONNECTION_ID = 1
    const val FRONT_ID = 2
    const val RING_ID = 3
    /** Le rappel « choisir Igor comme assistant » (AssistantRappel). */
    const val ASSISTANT_RAPPEL_ID = 30
    /** Le trajet proposé quand le téléphone est posé sur le socle (SocleLink). */
    const val SOCLE_ID = 40
    /** « Guidage en cours » (GuidageNotification). */
    const val GUIDAGE_ID = 41
    /** La montée en voiture : « Allumer le Bluetooth » et « Téléphone non connecté » (MonteeLink). */
    const val MONTEE_CONNEXION_ID = 42
    const val MONTEE_ALLUMER_ID = 43
    /** « La maison répond de nouveau » (lot 2, point 8) : discrète, effacée d'elle-même. */
    const val MAISON_REVENUE_ID = 44
    /** La maison qui écoute (maison/) : Igor en sourdine, le mode invité, l'alarme de la maison. */
    const val SOURDINE_ID = 45
    const val INVITE_ID = 46
    const val ALARME_ID = 47
    /** Les traces de ce qu'Igor fait (Traces) : une plage de [TRACES_NOMBRE] identifiants à partir de celui-ci. */
    const val TRACES_ID = 500
    const val TRACES_NOMBRE = 10
    /** Le lien ou le texte proposé (Traces). */
    const val TRACES_OFFRE_ID = 520
    /** Les alertes de la montre (montre/AlertesMontre.kt) : [MONTRE_ALERTES_ID] + la sorte d'alerte (0 à 3). */
    const val MONTRE_ALERTES_ID = 600

    private const val CH_IGOR = "igor"
    private const val CH_CONNECTION = "connexion"
    private const val CH_ORDERS = "ordres"
    private const val CH_RING = "sonnerie"

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_IGOR, "Igor", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Les messages d'Igor : rappels, veille de la maison."
        })
        nm.createNotificationChannel(NotificationChannel(CH_CONNECTION, "Connexion permanente", NotificationManager.IMPORTANCE_MIN).apply {
            description = "Discrète : dit qu'Igor est joignable."
            setShowBadge(false)
        })
        nm.createNotificationChannel(NotificationChannel(CH_ORDERS, "Ordres d'Igor", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Pour remettre Igor devant quand il le demande (écran, accueil, page)."
            setSound(null, null)
        })
        nm.createNotificationChannel(NotificationChannel(CH_RING, "Sonnerie", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Quand Igor fait sonner l'appareil pour le retrouver."
            setSound(null, null)
        })
    }

    /** Android 13 et plus demandent la permission ; avant, il suffit que l'utilisateur ne les ait pas coupées. */
    fun allowed(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    /** Android 14 et plus : l'ouverture plein écran s'accorde dans les réglages. Null : rien à demander. */
    fun fullScreenAllowed(ctx: Context): Boolean? =
        if (Build.VERSION.SDK_INT >= 34) ctx.getSystemService(NotificationManager::class.java).canUseFullScreenIntent() else null

    private fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun connection(ctx: Context, status: LinkStatus) = NotificationCompat.Builder(ctx, CH_CONNECTION)
        .setSmallIcon(R.drawable.ic_igor)
        .setContentTitle(if (status == LinkStatus.Off) "Igor connecté" else status.text)
        .setOngoing(true)
        .setSilent(true)
        .setShowWhen(false)
        .setPriority(NotificationCompat.PRIORITY_MIN)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setContentIntent(openApp(ctx))
        .build()

    fun updateConnection(ctx: Context, status: LinkStatus) = post(ctx, CONNECTION_ID, connection(ctx, status))

    /** Au retour de la maison après une coupure : une ligne discrète (canal silencieux), retirée au bout d'une minute. */
    fun maisonRevenue(ctx: Context) = post(ctx, MAISON_REVENUE_ID, NotificationCompat.Builder(ctx, CH_CONNECTION)
        .setSmallIcon(R.drawable.ic_igor)
        .setContentTitle("La maison répond de nouveau")
        .setSilent(true)
        .setAutoCancel(true)
        .setTimeoutAfter(60_000)
        .setPriority(NotificationCompat.PRIORITY_MIN)
        .setContentIntent(openApp(ctx))
        .build())

    /**
     * Ce qu'ouvre le toucher d'un message : l'application, et la note ou l'événement de [DeviceMessage.ouvre] s'il y en a
     * un (relu par MainActivity). Un numéro de demande par message : sinon le dernier remplacerait la destination des autres.
     */
    private fun ouvre(ctx: Context, m: DeviceMessage, numero: Int): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        m.ouvre?.let { i.putExtra(Ouverture.EXTRA_OUVRE, it.texte) }
        return PendingIntent.getActivity(ctx, numero, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** Un message d'Igor : titre et texte en texte brut (jamais lus comme du HTML). */
    fun message(ctx: Context, m: DeviceMessage) {
        val numero = DeviceRules.notificationId(m.id)
        val n = NotificationCompat.Builder(ctx, CH_IGOR)
            .setSmallIcon(R.drawable.ic_igor)
            .setContentTitle(m.title)
            .setContentText(m.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(m.text))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(if (m.ouvre != null) ouvre(ctx, m, numero) else openApp(ctx))
            .apply { if (m.at > 0) setWhen(m.at) }
            .build()
        post(ctx, numero, n)
    }

    /**
     * Remettre Igor devant depuis l'arrière-plan : Android 10 et plus ne le
     * permettent qu'à une notification plein écran (qui ouvre l'application
     * écran éteint ou verrouillé, et s'affiche en bandeau sinon).
     */
    fun front(ctx: Context, label: String, intent: Intent) {
        val pi = PendingIntent.getActivity(ctx, 1, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CH_ORDERS)
            .setSmallIcon(R.drawable.ic_igor)
            .setContentTitle("Igor")
            .setContentText(label)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setTimeoutAfter(60_000)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .build()
        post(ctx, FRONT_ID, n)
    }

    fun cancelFront(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(FRONT_ID)

    fun ringing(ctx: Context) {
        val stop = PendingIntent.getService(
            ctx, 2, Intent(ctx, ConnectionService::class.java).setAction(ConnectionService.ACTION_STOP_RING),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, CH_RING)
            .setSmallIcon(R.drawable.ic_igor)
            .setContentTitle("Igor fait sonner cet appareil")
            .setContentText("Touchez pour arrêter.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setContentIntent(stop)
            .setDeleteIntent(stop)
            .addAction(0, "Arrêter", stop)
            .build()
        post(ctx, RING_ID, n)
    }

    fun cancelRinging(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(RING_ID)

    private fun post(ctx: Context, id: Int, n: android.app.Notification) {
        if (!allowed(ctx) && id != CONNECTION_ID) return
        try { NotificationManagerCompat.from(ctx).notify(id, n) } catch (_: SecurityException) {}
    }
}
