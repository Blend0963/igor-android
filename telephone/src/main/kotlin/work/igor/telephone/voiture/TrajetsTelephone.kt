package work.igor.telephone.voiture

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import work.igor.commun.DeviceRules
import work.igor.commun.explorer.guidage.SourceGuidage
import work.igor.commun.voiture.FileTrajets
import work.igor.commun.voiture.PartTelephone
import work.igor.commun.voiture.ResumeTrajet
import work.igor.telephone.MainActivity
import work.igor.telephone.Notices
import work.igor.telephone.R
import work.igor.telephone.Site
import work.igor.telephone.Store

/*
 * La fin d'un trajet guidé en voiture, côté téléphone (croquis 147, B) : la part du téléphone (tracé, distance,
 * arrivée, péages estimés) part au carnet des trajets par une file gardée (sans réseau, rien n'est perdu), et une
 * notification « Trajet enregistré » la résume, avec « Plein fait » et « Voir les trajets ». Le téléphone seulement :
 * ni la tablette, ni l'autoradio (qui envoie sa propre part). Jamais Home Assistant, le mur ni la mémoire.
 */
object TrajetsTelephone {
    private const val PREFS = "igor-trajets-telephone"
    private const val CLE = "file"
    private const val CANAL = "trajets"
    private const val NOTIF_ID = 47
    /** L'écran demandé par la notification : « plein » ou « liste ». */
    const val EXTRA = "igor.trajets"

    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val verrou = Mutex()

    private fun file(ctx: Context): FileTrajets {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return FileTrajets({ p.getString(CLE, null) }, { v -> p.edit().apply { if (v == null) remove(CLE) else putString(CLE, v) }.apply() })
    }

    /** Au démarrage de l'application : le guidage rend ses parts ici, et ce qui attendait repart. */
    fun branche(ctx: Context) {
        val app = ctx.applicationContext
        SourceGuidage.finDeTrajet = { part -> recoit(app, part) }
        envoie(app)
    }

    private fun telephone(ctx: Context) = DeviceRules.phoneActions(runCatching { Store(ctx).role }.getOrNull())

    private fun recoit(ctx: Context, part: PartTelephone) {
        if (!telephone(ctx)) return
        portee.launch {
            val gardee = verrou.withLock { file(ctx).ajoute(part) }
            if (gardee) notifie(ctx, part)
            envoie(ctx)
        }
    }

    /** Envoie ce qui attend (au démarrage, à chaque fin de trajet). */
    fun envoie(ctx: Context) {
        if (!telephone(ctx)) return
        portee.launch {
            verrou.withLock {
                val porte = runCatching { Site.client(ctx)?.porte() }.getOrNull() ?: return@withLock
                runCatching { file(ctx).envoie(porte) }
            }
        }
    }

    /** L'appareil est oublié : la file (avec ses tracés) est effacée, la notification retirée. */
    fun oublie(ctx: Context) {
        runCatching { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply() }
        runCatching { NotificationManagerCompat.from(ctx).cancel(NOTIF_ID) }
    }

    private fun notifie(ctx: Context, part: PartTelephone) {
        if (!Notices.allowed(ctx)) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANAL, "Trajets", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "La fin d'un trajet guidé en voiture : distance, durée, péages."
            setSound(null, null)
        })
        fun ouvre(quoi: String, code: Int) = PendingIntent.getActivity(
            ctx, code, Intent(ctx, MainActivity::class.java).putExtra(EXTRA, quoi).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val texte = listOfNotNull(ResumeTrajet.ligne(part), ResumeTrajet.argent(part)).joinToString("\n")
        val n = NotificationCompat.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.ic_igor)
            .setContentTitle("Trajet enregistré")
            .setContentText(ResumeTrajet.ligne(part))
            .setStyle(NotificationCompat.BigTextStyle().bigText(texte))
            .setContentIntent(ouvre("liste", 4701))
            .addAction(0, "Plein fait", ouvre("plein", 4702))
            .setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(ctx).notify(NOTIF_ID, n) } catch (_: SecurityException) {}
    }
}
