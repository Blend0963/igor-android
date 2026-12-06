package work.igor.telephone.actions

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import work.igor.commun.DeviceOrder
import work.igor.commun.DeviceRules
import work.igor.telephone.Notices
import work.igor.telephone.R

/**
 * Ce qu'Igor a fait sur le téléphone laisse une trace visible : « Igor a
 * envoyé un SMS à Paul », « Igor a appelé … », « Igor a répondu à … ». Et ce
 * qu'Android l'empêche d'ouvrir de l'arrière-plan est proposé d'un toucher.
 * Les ordres « lien » et « texte » : une notification avec « Ouvrir » ou « Copier ».
 */
object Traces {
    private const val CH_TRACES = "actions"
    private const val CH_SHARE = "liens"
    private const val TRACE_BASE = Notices.TRACES_ID
    private const val OFFER_ID = Notices.TRACES_OFFRE_ID

    private fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_TRACES, "Ce qu'Igor fait sur le téléphone", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Une trace de chaque appel passé, SMS envoyé ou réponse donnée par Igor."
        })
        nm.createNotificationChannel(NotificationChannel(CH_SHARE, "Liens et textes d'Igor", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Ce qu'Igor envoie sur le téléphone : un lien à ouvrir, un texte à copier."
        })
    }

    private const val SENT = "Igor vous a envoyé quelque chose"

    /** Écran verrouillé : rien de ce qu'Igor a fait ou envoyé, seulement une phrase neutre. */
    private fun NotificationCompat.Builder.hidden(ctx: Context, channel: String, neutral: String): NotificationCompat.Builder =
        setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(
            NotificationCompat.Builder(ctx, channel).setSmallIcon(R.drawable.ic_igor).setContentTitle("Igor").setContentText(neutral).build(),
        )

    private fun who(ctx: Context, number: String) = contactName(ctx, number)?.let { "$it ($number)" } ?: number

    fun called(ctx: Context, number: String) = trace(ctx, "Igor a appelé ${who(ctx, number)}")
    fun sms(ctx: Context, number: String) = trace(ctx, "Igor a envoyé un SMS à ${who(ctx, number)}")
    fun replied(ctx: Context, title: String, app: String) = trace(ctx, "Igor a répondu à $title ($app)")

    private var next = 0

    @Synchronized private fun trace(ctx: Context, text: String) {
        channels(ctx)
        val n = NotificationCompat.Builder(ctx, CH_TRACES)
            .setSmallIcon(R.drawable.ic_igor)
            .setContentTitle("Igor")
            .setContentText(text)
            .setAutoCancel(true)
            .hidden(ctx, CH_TRACES, "Igor : action faite")
            .build()
        next = (next + 1) % Notices.TRACES_NOMBRE
        post(ctx, TRACE_BASE + next, n)
    }

    /** Ce qu'Android bloque en arrière-plan (l'horloge, une application) : ouvert d'un toucher. */
    fun offer(ctx: Context, what: String, intent: Intent) {
        channels(ctx)
        val pi = PendingIntent.getActivity(ctx, OFFER_ID, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CH_SHARE)
            .setSmallIcon(R.drawable.ic_igor)
            .setContentTitle("Igor")
            .setContentText("$what : touchez pour le faire.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setTimeoutAfter(5 * 60_000)
            .setContentIntent(pi)
            .hidden(ctx, CH_SHARE, SENT)
            .build()
        post(ctx, OFFER_ID, n)
    }

    /** Les ordres « lien » et « texte » (déjà lus et bornés dans `commun`). */
    fun order(ctx: Context, o: DeviceOrder) {
        channels(ctx)
        val nid = DeviceRules.notificationId(o.toString())
        val b = NotificationCompat.Builder(ctx, CH_SHARE).setSmallIcon(R.drawable.ic_igor).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH)
            .hidden(ctx, CH_SHARE, SENT)
        when (o) {
            is DeviceOrder.Link -> {
                // Revu ici aussi : https seulement.
                val url = DeviceOrder.safeLink(o.url) ?: return
                val open = PendingIntent.getActivity(ctx, nid, Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                b.setContentTitle("Igor vous envoie un lien").setContentText(url).setStyle(NotificationCompat.BigTextStyle().bigText(url))
                    .setContentIntent(open).addAction(0, "Ouvrir", open).addAction(0, "Copier", copy(ctx, nid, url))
            }
            is DeviceOrder.Text -> b.setContentTitle("Igor vous envoie un texte").setContentText(o.text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(o.text)).addAction(0, "Copier", copy(ctx, nid, o.text))
            else -> return
        }
        post(ctx, nid, b.build())
    }

    private fun copy(ctx: Context, nid: Int, text: String): PendingIntent = PendingIntent.getBroadcast(
        ctx, nid, Intent(ctx, CopyReceiver::class.java).putExtra(CopyReceiver.EXTRA_TEXT, text).putExtra(CopyReceiver.EXTRA_ID, nid),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun post(ctx: Context, id: Int, n: android.app.Notification) {
        if (!Notices.allowed(ctx)) return
        try { NotificationManagerCompat.from(ctx).notify(id, n) } catch (_: SecurityException) {}
    }
}

/** « Copier » d'une notification d'Igor (récepteur non exporté : seule l'application l'appelle). */
class CopyReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val text = i.getStringExtra(EXTRA_TEXT)?.take(2_000) ?: return
        val clip = ClipData.newPlainText("Igor", text)
        // Un code, un mot de passe peut-être : Android 13 et plus ne le montrent pas dans l'aperçu du presse-papiers.
        if (android.os.Build.VERSION.SDK_INT >= 33) clip.description.extras = android.os.PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
        // Android 13 et plus montrent eux-mêmes ce qui est copié.
        if (android.os.Build.VERSION.SDK_INT < 33) Toast.makeText(ctx, "Copié.", Toast.LENGTH_SHORT).show()
        NotificationManagerCompat.from(ctx).cancel(i.getIntExtra(EXTRA_ID, 0))
    }

    companion object {
        const val EXTRA_TEXT = "igor.copier"
        const val EXTRA_ID = "igor.copier.id"
    }
}
