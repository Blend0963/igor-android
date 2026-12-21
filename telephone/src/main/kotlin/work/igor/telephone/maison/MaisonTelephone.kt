package work.igor.telephone.maison

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import work.igor.commun.maison.ClientMaison
import work.igor.commun.maison.DureeSourdine
import work.igor.commun.maison.EtatMaison
import work.igor.commun.maison.MessageMaison
import work.igor.commun.maison.Phrases
import work.igor.telephone.MainActivity
import work.igor.telephone.Notices
import work.igor.telephone.R
import work.igor.telephone.Site

/*
 * La sourdine et le mode invité sur le téléphone (croquis 167 S5, croquis 170 G4) : l'état tenu par le cœur, relu à
 * l'ouverture du flux et à chaque message « sourdine » ou « invite » ; une notification discrète tant qu'Igor dort
 * (« Réveiller »), une notification permanente tant que le mode invité dure (« Désactiver », qui demande l'empreinte),
 * la tuile rapide « Igor · Sourdine ». Rien n'est décidé ici : le cœur dit l'état, le téléphone le montre.
 */
object MaisonTelephone {
    private const val CANAL = "maison"
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO + kotlinx.coroutines.CoroutineExceptionHandler { _, _ -> })

    private val _etat = MutableStateFlow<EtatMaison?>(null)
    /** Null : pas encore lu, ou ce téléphone n'y a pas droit (seul le propriétaire le lit). */
    val etat: StateFlow<EtatMaison?> = _etat.asStateFlow()

    /** Le dernier refus, en mots (montré sur la carte de l'accueil). */
    private val _refus = MutableStateFlow<String?>(null)
    val refus: StateFlow<String?> = _refus.asStateFlow()

    private fun client(ctx: Context) = Site.client(ctx)?.let { c -> c to ClientMaison(c.porte()) }

    private suspend fun appel(ctx: Context, bloc: suspend (ClientMaison) -> EtatMaison): Boolean {
        // Pas appairé, clé de l'appareil illisible : rien n'est dit, rien ne s'affiche.
        val (c, m) = try { client(ctx) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } ?: return false
        return try {
            montre(ctx, bloc(m)); _refus.value = null; true
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            _refus.value = e.message; false
        } finally { runCatching { Site.keep(ctx, c) } }
    }

    @Volatile private var luA = 0L

    /** Relit l'état s'il a plus d'une minute (la tuile). */
    fun relisSiVieux(ctx: Context) { if (android.os.SystemClock.elapsedRealtime() - luA > 60_000) relis(ctx) }

    /** Relit l'état (ouverture du flux, de l'accueil). */
    fun relis(ctx: Context) { val c = ctx.applicationContext; portee.launch { appel(c) { it.etat() } } }

    fun sourdine(ctx: Context, active: Boolean, duree: DureeSourdine? = DureeSourdine.Toujours, fini: (Boolean) -> Unit = {}) {
        val c = ctx.applicationContext
        portee.launch { fini(appel(c) { it.sourdine(active, if (active) duree else null) }) }
    }

    /** Activer : un toucher. Désactiver : seulement par [DesactiverInviteActivity], après l'empreinte. */
    internal fun invite(ctx: Context, actif: Boolean, fini: (Boolean) -> Unit = {}) {
        val c = ctx.applicationContext
        portee.launch { fini(appel(c) { it.invite(actif) }) }
    }

    /** Un message de la maison arrivé par le flux. */
    fun recoit(ctx: Context, m: MessageMaison) {
        val c = ctx.applicationContext
        when (m) {
            is MessageMaison.Alarme -> AlarmeMaison.recoit(c, m)
            is MessageMaison.Sourdine -> montre(c, (_etat.value ?: EtatMaison(null, false)).copy(sourdine = m.etat))
            is MessageMaison.Invite -> montre(c, (_etat.value ?: EtatMaison(null, false)).copy(invite = m.actif))
        }
    }

    private fun montre(ctx: Context, e: EtatMaison) {
        _etat.value = e
        luA = android.os.SystemClock.elapsedRealtime()
        val p = ReglesMaison.plan(e)
        val nm = NotificationManagerCompat.from(ctx)
        canal(ctx)
        val s = e.sourdine
        if (p.sourdine && s != null) poste(ctx, Notices.SOURDINE_ID, NotificationCompat.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.ic_igor)
            .setContentTitle(Phrases.titreSourdine)
            .setContentText(Phrases.detailSourdine(s, ReglesMaison.heure(s.jusquA)))
            .setStyle(NotificationCompat.BigTextStyle().bigText(Phrases.detailSourdine(s, ReglesMaison.heure(s.jusquA)) + ". Il n'entend rien et ne parle pas dans la maison ; les messages écrits marchent."))
            .setOngoing(true).setSilent(true).setShowWhen(false)
            .setColor(0xFFE2A94A.toInt())
            .setContentIntent(ouvrir(ctx))
            // « Réveiller » depuis l'écran verrouillé demande d'abord de déverrouiller (Android 12 et plus), comme la tuile.
            .addAction(NotificationCompat.Action.Builder(0, Phrases.REVEILLER, PendingIntent.getBroadcast(ctx, 31, Intent(ctx, ReveillerIgor::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                .setAuthenticationRequired(true).build())
            .build())
        else runCatching { nm.cancel(Notices.SOURDINE_ID) }
        if (p.invite) {
            val desactiver = PendingIntent.getActivity(ctx, 32, Intent(ctx, DesactiverInviteActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            poste(ctx, Notices.INVITE_ID, NotificationCompat.Builder(ctx, CANAL)
                .setSmallIcon(R.drawable.ic_igor)
                .setContentTitle(Phrases.titreInvite)
                .setContentText(Phrases.detailInvite)
                .setStyle(NotificationCompat.BigTextStyle().bigText(Phrases.detailInvite))
                .setOngoing(true).setSilent(true).setShowWhen(false)
                .setColor(0xFFB48CE0.toInt())
                .setContentIntent(ouvrir(ctx))
                .addAction(0, Phrases.DESACTIVER, desactiver)
                .build())
        } else runCatching { nm.cancel(Notices.INVITE_ID) }
        TuileSourdine.rafraichit(ctx)
    }

    private fun ouvrir(ctx: Context) = PendingIntent.getActivity(
        ctx, 30, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun canal(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CANAL, "Sourdine et mode invité", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Tant qu'Igor est en sourdine ou que le mode invité dure : discrètes, sans son."
                setShowBadge(false)
            })
    }

    private fun poste(ctx: Context, id: Int, n: android.app.Notification) {
        if (!Notices.allowed(ctx)) return
        try { NotificationManagerCompat.from(ctx).notify(id, n) } catch (_: SecurityException) {}
    }
}

/** « Réveiller » de la notification de sourdine. Privé (non exporté). */
class ReveillerIgor : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val fin = goAsync()
        MaisonTelephone.sourdine(context, false) { fin.finish() }
    }
}
