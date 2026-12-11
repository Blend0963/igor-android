package work.igor.telephone.resume

import android.app.Notification
import android.content.Context
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.meteo.ResumeMessages
import work.igor.commun.meteo.ResumeTelephone
import work.igor.commun.meteo.SuiteResume
import work.igor.commun.meteo.TableResumeMessages
import work.igor.telephone.ConnectionListener
import work.igor.telephone.Site
import work.igor.telephone.Store
import work.igor.telephone.actions.Abilities
import work.igor.telephone.actions.IgorNotificationListener
import work.igor.telephone.meteo.ConsentementIci
import work.igor.telephone.meteo.DernierePosition
import work.igor.telephone.widgets.EtatTelephone

/*
 * Le résumé du téléphone pour le widget vivant (conception « widget vivant v2 ») : la batterie, la charge, le casque,
 * un widget Agenda posé ou non, les messages résumés (« 2 messages de Léa », jamais le texte) et, avec l'accord « Ici »,
 * la position au centième. Envoyé au site (`POST /site/app/resume`) par la connexion permanente, au changement ou toutes
 * les 5 minutes (jamais deux fois dans la même minute) ; le téléphone seulement (ni la tablette, ni l'autoradio).
 */

/** « Résumé des messages pour Igor » : éteint au départ ; l'accès aux notifications se donne en plus dans Android. */
object ResumePrefs {
    const val PREFS = "igor-resume"
    private const val CLE = "messages"

    fun messages(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(CLE, false)
    fun setMessages(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(CLE, on).apply()
        if (!on) ResumeNotifs.oublie() else IgorNotificationListener.instance?.get()?.let { l -> runCatching { ResumeNotifs.relit(l, l.activeNotifications) } }
        ResumeLink.pousse()
    }

    /** Le résumé des messages sert-il ? L'interrupteur, le rôle téléphone, l'accès accordé dans Android. */
    fun actif(ctx: Context): Boolean = messages(ctx) && permis(ctx) && Abilities.listenerGranted(ctx)

    /** Le téléphone seulement, jamais en mode mur (vues imposées par le site). */
    fun permis(ctx: Context): Boolean = ResumeTelephone.permis(Store(ctx).role, work.igor.telephone.House.me.value?.views != null)
}

/**
 * Ce que l'écouteur de notifications (déjà là pour Igor et la musique) retient pour le résumé : pour les messageries
 * seulement, l'application, le prénom de l'expéditeur et le nombre. Jamais le texte ; en mémoire seulement.
 */
object ResumeNotifs {
    val table = TableResumeMessages()

    fun oublie() = table.oublie()

    fun postee(ctx: Context, sbn: StatusBarNotification) {
        if (!ResumePrefs.actif(ctx)) { table.oublie(); return }
        val n = sbn.notification
        if (!ResumeMessages.messagerie(sbn.packageName) || sbn.isOngoing || n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        // Le style « conversation » donne l'expéditeur du dernier message et leur nombre ; sinon le titre, un message.
        val style = runCatching { NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n) }.getOrNull()
        val dernier = style?.messages?.lastOrNull()
        val de = dernier?.person?.name?.toString() ?: n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val nombre = style?.messages?.size?.takeIf { it > 0 } ?: 1
        table.poste(sbn.key, IgorNotificationListener.label(ctx, sbn.packageName, n), ResumeMessages.prenom(de), nombre, sbn.postTime)
        ResumeLink.pousse()
    }

    fun retiree(key: String) { table.retire(key); ResumeLink.pousse() }

    /** Celles déjà là (l'écouteur vient de se brancher, ou l'interrupteur de s'allumer). */
    fun relit(ctx: Context, presentes: Array<StatusBarNotification>?) {
        table.oublie()
        presentes?.forEach { runCatching { postee(ctx, it) } }
    }
}

object ResumeLink : ConnectionListener {
    private var scope: CoroutineScope? = null
    private var job: Job? = null
    private val signal = Channel<Unit>(Channel.CONFLATED)
    private var precedent: ResumeTelephone? = null
    private var dernierEnvoi: Long? = null
    /** Le site a répondu 404 (plus ancien) : plus rien jusqu'au prochain démarrage de l'application. */
    @Volatile private var arrete = false

    /** Quelque chose a changé (messages, interrupteur) : un tour plus tôt (toujours une minute au moins entre deux envois). */
    fun pousse() { signal.trySend(Unit) }

    override fun onStarted(service: Context) {
        if (job?.isActive == true) return
        val s = scope ?: CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scope = it }
        val ctx = service.applicationContext
        job = s.launch {
            while (isActive && !arrete) {
                try { tour(ctx) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) {}
                withTimeoutOrNull(ResumeTelephone.MIN_MS) { signal.receive() }
            }
        }
    }

    override fun onStopped(service: Context) { job?.cancel(); job = null }

    private suspend fun tour(ctx: Context) {
        val st = Store(ctx)
        if (st.saved == null || !ResumePrefs.permis(ctx)) return
        val tel = EtatTelephone.lis(ctx)
        val position = if (ConsentementIci.permis(ctx)) DernierePosition.lis(ctx)?.let { it.lat to it.lon } else null
        val messages = if (ResumePrefs.actif(ctx)) ResumeNotifs.table.liste() else emptyList()
        val r = ResumeTelephone(tel.batterie, tel.enCharge, tel.casque, EtatTelephone.agendaPose(ctx), messages, position)
        val depuis = dernierEnvoi?.let { SystemClock.elapsedRealtime() - it }
        if (!ResumeTelephone.aEnvoyer(precedent, r, depuis)) return
        val c = Site.client(ctx) ?: return
        val status = try { c.porte().appel("POST", ResumeTelephone.CHEMIN, ResumeTelephone.corps(r).toByteArray()).status } finally { Site.keep(ctx, c) }
        when (ResumeTelephone.suite(status)) {
            SuiteResume.ENVOYE -> { precedent = r; dernierEnvoi = SystemClock.elapsedRealtime() }
            // 404 (site plus ancien), 401 ou 403 (plus le droit) : plus rien jusqu'au prochain démarrage.
            SuiteResume.ARRETER -> arrete = true
            // Refus, trop de demandes, panne : on attend au moins la minute suivante.
            SuiteResume.REESSAYER -> dernierEnvoi = SystemClock.elapsedRealtime()
        }
    }
}
