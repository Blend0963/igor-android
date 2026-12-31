package work.igor.telephone.actions

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import work.igor.commun.ActionError
import work.igor.commun.ActionOutcome
import work.igor.commun.Capability
import work.igor.commun.MediaCommand
import work.igor.commun.MediaInfo
import work.igor.commun.NotificationEntry
import work.igor.commun.NotificationFilter
import work.igor.commun.PostedNotification
import work.igor.commun.PhoneAction
import work.igor.commun.Privacy
import work.igor.commun.Results
import work.igor.commun.TableMessages
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import java.text.Normalizer

/** Une notification gardée en mémoire vive seulement (perdue au redémarrage), avec sa réponse rapide si elle en a une. */
internal class Kept(val entry: NotificationEntry, val pkg: String, val reply: Pair<PendingIntent, RemoteInput>?, val group: String? = null, val summary: Boolean = false)

/**
 * L'écouteur de notifications (accès accordé dans les réglages d'Android) :
 * les 50 dernières, en mémoire seulement ; sert aussi aux sessions
 * multimédias (musique). Ni ses propres notifications, ni celles des
 * applications ignorées (Home Assistant au départ), ni les permanentes du
 * système (services, chargement, VPN, musique) : voir [NotificationFilter].
 */
class IgorNotificationListener : NotificationListenerService() {
    override fun onListenerConnected() {
        instance = WeakReference(this)
        // La musique de la montre attendait peut-être l'accès.
        runCatching { work.igor.telephone.montre.MusiqueMontre.reessaie() }
        // Celles déjà là (le processus a pu renaître, l'application être mise à jour) : relues, pas seulement les suivantes.
        relit()
        if (retient()) runCatching { activeNotifications.orEmpty().forEach { work.igor.telephone.voiture.PeageBadge.notification(applicationContext, it) } }
        // Le résumé des messages du widget vivant (facultatif, éteint au départ) : application, prénom, nombre.
        runCatching { work.igor.telephone.resume.ResumeNotifs.relit(this, activeNotifications) }
    }
    override fun onListenerDisconnected() { instance = null }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // La montre (Igor Connect) : ses propres réglages et filtres décident (NotifsMontre).
        runCatching { work.igor.telephone.montre.NotifsMontre.postee(this, sbn) }
        // Le résumé des messages du widget vivant : ses propres règles (ResumePrefs), jamais le texte.
        runCatching { work.igor.telephone.resume.ResumeNotifs.postee(this, sbn) }
        if (!retient()) { forgetAll(); return }
        // Le montant d'un paiement, seulement quand un plein est attendu (croquis 242, C).
        runCatching { work.igor.telephone.voiture.PleinStation.notification(applicationContext, sbn) }
        // La somme d'un péage payé au badge (croquis 244).
        runCatching { work.igor.telephone.voiture.PeageBadge.notification(applicationContext, sbn) }
        // Un résumé de groupe n'est gardé que seul de son groupe : il faut voir les autres, tout est relu.
        if (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) { relit(); return }
        garde(sbn)
    }

    /** Retirée d'Android (lue ou effacée sur le téléphone) : l'autoradio ne la compte plus parmi les non lus. */
    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        runCatching { work.igor.telephone.montre.NotifsMontre.retiree(this, sbn) }
        work.igor.telephone.resume.ResumeNotifs.retiree(sbn.key)
        MessagesVoiture.table.retire(sbn.key, System.currentTimeMillis())
        MessagesVoiture.change()
    }

    /** L'accès sert aussi à la musique : rien n'est retenu tant que la capacité « notifications » n'est pas allumée. */
    private fun retient(): Boolean = Abilities.phone(this) && Abilities.wanted(this, Capability.Notifications)

    /**
     * Relit les notifications présentes dans Android (à la connexion et à chaque lecture demandée par Igor). Faux quand
     * Android ne les donne pas : l'écouteur n'est pas (ou plus) branché de son côté, même si l'objet existe encore
     * (retour de route n° 7 : c'était lu comme « aucune notification »).
     */
    fun relit(): Boolean {
        if (!retient()) { forgetAll(); return true }
        val presentes = runCatching { activeNotifications?.toList() }.getOrNull() ?: return false
        val postees = presentes.associateWith(::posted)
        presentes.sortedBy { it.postTime }.forEach { sbn ->
            runCatching { garde(sbn, NotificationFilter.seulDeSonGroupe(postees.getValue(sbn), postees.values.toList())) }
        }
        return true
    }

    private fun posted(sbn: StatusBarNotification): PostedNotification {
        val n = sbn.notification
        val x = n.extras
        return PostedNotification(
            pkg = sbn.packageName, ongoing = sbn.isOngoing, clearable = sbn.isClearable,
            groupSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0,
            foregroundService = n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0,
            category = n.category,
            title = x.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "",
            text = (x.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: x.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: "",
            group = n.group,
        )
    }

    private fun garde(sbn: StatusBarNotification, seulDeSonGroupe: Boolean = false) {
        val n = sbn.notification
        val posted = posted(sbn)
        // Vue, gardée ou non : proposée dans le choix des applications ignorées.
        if (!sbn.isOngoing) seen(sbn.packageName)
        if (!NotificationFilter.keeps(posted, packageName, Abilities.ignoredApps(this).packages, seulDeSonGroupe)) return
        val reply = n.actions?.firstNotNullOfOrNull { a ->
            a.remoteInputs?.firstOrNull { it.allowFreeFormInput }?.let { a.actionIntent to it }
        }
        val app = label(this, sbn.packageName, n)
        // Le mot dans le titre (« Code de vérification »), le code dans le texte : décidé sur les deux, masqués ensemble.
        val (titre, texte) = Privacy.masque(posted.title, posted.text)
        val entry = NotificationEntry(sbn.key, app, titre, texte, sbn.postTime, reply != null)
        remember(Kept(entry, sbn.packageName, reply, posted.group, posted.groupSummary))
    }

    companion object {
        @Volatile internal var instance: WeakReference<IgorNotificationListener>? = null
        private val kept = ArrayDeque<Kept>()
        /** Les applications vues dans les notifications depuis le lancement (mémoire vive seulement), pour le choix des ignorées. */
        private val seenPackages = LinkedHashSet<String>()

        @Synchronized internal fun seen(pkg: String) {
            seenPackages.remove(pkg); seenPackages.add(pkg)
            while (seenPackages.size > 40) seenPackages.remove(seenPackages.first())
        }

        @Synchronized fun seenPackages(): List<String> = seenPackages.toList().asReversed()

        @Synchronized internal fun remember(k: Kept) {
            kept.removeAll { it.entry.key == k.entry.key }
            // Un enfant arrive : le résumé gardé seul de ce groupe n'est plus qu'un doublon.
            if (!k.summary && k.group != null) kept.removeAll { it.summary && it.pkg == k.pkg && it.group == k.group }
            kept.addFirst(k)
            while (kept.size > 50) kept.removeLast()
            MessagesVoiture.change()
        }

        @Synchronized internal fun list(app: String?): List<Kept> = kept.filter { app == null || matches(it, app) }

        /** Ce qu'Igor montre : la liste réglable est relue à chaque fois (une application ajoutée disparaît aussitôt). */
        internal fun visible(ctx: Context, app: String?): List<Kept> =
            NotificationFilter.visible(list(app), ctx.packageName, Abilities.ignoredApps(ctx).packages) { it.pkg }

        @Synchronized internal fun find(key: String): Kept? = kept.firstOrNull { it.entry.key == key }

        @Synchronized internal fun forget(keys: Set<String>) { kept.removeAll { it.entry.key in keys }; MessagesVoiture.change() }

        /** La capacité éteinte : tout ce qui était retenu s'oublie. */
        @Synchronized fun forgetAll() { kept.clear(); MessagesVoiture.table.oublie(); MessagesVoiture.change() }

        /** Combien Igor en voit (l'écran des capacités le dit). */
        @Synchronized fun count(): Int = kept.size

        /** L'écouteur est-il branché (Android l'a connecté) ? */
        fun connected(): Boolean = instance?.get() != null

        internal fun matches(k: Kept, app: String): Boolean {
            val a = fold(app)
            return fold(k.entry.app).contains(a) || k.pkg.lowercase().contains(a)
        }

        internal fun fold(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase().trim()

        /**
         * Le nom de l'application, tel qu'on le voit (« Snapchat »), jamais son identifiant (« com.snapchat.android ») :
         * Android, sinon les informations jointes à la notification ([n] : `android.appInfo`, lisibles même quand
         * l'application est invisible pour Igor), sinon un nom tiré de l'identifiant (NomApplication).
         */
        internal fun label(ctx: Context, pkg: String, n: Notification? = null): String {
            val pm = ctx.packageManager
            val android = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrNull()
            val jointe = runCatching {
                @Suppress("DEPRECATION")
                (n?.extras?.get("android.appInfo") as? android.content.pm.ApplicationInfo)?.loadLabel(pm)?.toString()
            }.getOrNull()
            return work.igor.commun.NomApplication.choisit(pkg, android, jointe)
        }

        fun component(ctx: Context) = ComponentName(ctx, IgorNotificationListener::class.java)

        /**
         * Demande à Android de rebrancher l'écouteur (au démarrage, après une mise à jour, ou quand il n'est pas branché
         * alors que l'accès est accordé : Android l'oublie parfois après une mise à jour).
         */
        fun rebranche(ctx: Context) {
            if (instance?.get() != null || !Abilities.listenerGranted(ctx)) return
            runCatching { NotificationListenerService.requestRebind(component(ctx)) }
        }

        /** Un plein vient d'être attendu : le paiement est peut-être déjà affiché. Rien n'est gardé que sa somme. */
        fun paiements(ctx: Context) {
            val l = instance?.get()?.takeIf { it.retient() } ?: return
            runCatching { l.activeNotifications.orEmpty().sortedByDescending { it.postTime }.forEach { work.igor.telephone.voiture.PleinStation.notification(ctx.applicationContext, it) } }
        }
    }
}

/**
 * Les messages pour l'autoradio (« Lire mes messages dans la voiture ») : la table des identifiants, en mémoire
 * seulement, et un compteur qui change avec les notifications gardées (l'état du téléphone est alors relu).
 */
object MessagesVoiture {
    val table = TableMessages()
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()
    fun change() { _version.value = _version.value + 1 }
}

/** Notifications : lire les dernières, répondre par la réponse rapide, effacer. */
object NotificationsAbility {
    fun run(ctx: Context, a: PhoneAction): ActionOutcome = when (a) {
        is PhoneAction.ReadNotifications -> {
            // Relues dans Android à chaque demande : celles d'avant le démarrage de l'écouteur comptent aussi.
            val l = IgorNotificationListener.instance?.get()
            // Android ne donne pas les notifications (écouteur débranché de son côté) : le dire, pas « aucune notification ».
            if (l == null || runCatching { l.relit() }.getOrDefault(false) == false) {
                IgorNotificationListener.rebranche(ctx)
                err(ActionError.Refused, PAS_BRANCHE)
            } else {
                ok(Results.notifications(IgorNotificationListener.visible(ctx, a.app).take(a.limit).map { it.entry }))
            }
        }
        is PhoneAction.ReplyNotification -> reply(ctx, a)
        is PhoneAction.ClearNotifications -> clear(ctx, a.app)
        is PhoneAction.MessageReply -> replyFromCar(ctx, a)
        is PhoneAction.MessageRead -> garde(Abilities.carMessages(ctx), CarLink.connected.value) ?: when {
            MessagesVoiture.table.lu(a.id) -> { MessagesVoiture.change(); ok() }
            else -> err(ActionError.NotFound, PARTI)
        }
        else -> err(ActionError.Invalid)
    }

    private const val PAS_BRANCHE = "L'écouteur de notifications d'Igor n'est pas branché : rouvrez Igor, ou retirez puis redonnez l'accès aux notifications."
    private const val CAR_OFF = "« Lire mes messages dans la voiture » est éteint sur le téléphone."
    private const val HORS_VOITURE = "Le téléphone n'est pas dans la voiture."
    private const val PARTI = "Ce message n'est plus sur le téléphone."

    /**
     * Ce qui vient de l'autoradio (`message_repondre`, `message_lu`) : « Lire mes messages dans la voiture » allumé, et
     * le téléphone dans la voiture ([CarLink]) ; sinon le refus (`refuse`), ou null si ça passe.
     */
    internal fun garde(messagesVoiture: Boolean, enVoiture: Boolean): ActionOutcome? = when {
        !messagesVoiture -> err(ActionError.Refused, CAR_OFF)
        !enVoiture -> err(ActionError.Refused, HORS_VOITURE)
        else -> null
    }

    /** La notification actuelle est-elle encore le message donné à l'autoradio (même heure) ? */
    internal fun memeMessage(donne: Long, actuel: Long): Boolean = donne == actuel

    /**
     * La réponse dictée sur l'autoradio : la notification retrouvée par l'identifiant donné à l'autoradio (jamais sa clé),
     * puis sa réponse rapide. Erreurs fermées : `introuvable`, `pas_de_reponse`, `refuse`. Rien du texte n'est noté.
     */
    private fun replyFromCar(ctx: Context, a: PhoneAction.MessageReply): ActionOutcome {
        garde(Abilities.carMessages(ctx), CarLink.connected.value)?.let { return it }
        val (key, at) = MessagesVoiture.table.cle(a.id) ?: return err(ActionError.NotFound, PARTI)
        val k = IgorNotificationListener.find(key) ?: return err(ActionError.NotFound, PARTI)
        // Le même fil a reçu un autre message depuis : la réponse n'irait pas à ce que l'autoradio a lu.
        if (!memeMessage(at, k.entry.at)) return err(ActionError.NotFound, PARTI)
        val (pi, input) = k.reply ?: return err(ActionError.NoReply, "Cette application ne permet pas de répondre.")
        val intent = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        RemoteInput.addResultsToIntent(arrayOf(input), intent, Bundle().apply { putCharSequence(input.resultKey, a.text) })
        return try {
            pi.send(ctx, 0, intent)
            MessagesVoiture.table.lu(a.id)
            MessagesVoiture.change()
            Traces.replied(ctx, k.entry.title, k.entry.app)
            ok()
        } catch (_: PendingIntent.CanceledException) {
            err(ActionError.NoReply, "L'application a retiré sa réponse rapide.")
        }
    }

    private fun reply(ctx: Context, a: PhoneAction.ReplyNotification): ActionOutcome {
        val k = IgorNotificationListener.find(a.key) ?: return err(ActionError.NotFound, "Cette notification n'est plus là.")
        val (pi, input) = k.reply ?: return err(ActionError.NotFound, "Cette notification ne propose pas de réponse.")
        val intent = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        RemoteInput.addResultsToIntent(arrayOf(input), intent, Bundle().apply { putCharSequence(input.resultKey, a.text) })
        return try {
            pi.send(ctx, 0, intent)
            Traces.replied(ctx, k.entry.title, k.entry.app)
            ok()
        } catch (_: PendingIntent.CanceledException) {
            err(ActionError.NotFound, "L'application a retiré sa réponse rapide.")
        }
    }

    private fun clear(ctx: Context, app: String?): ActionOutcome {
        val l = IgorNotificationListener.instance?.get() ?: return err(ActionError.Refused, "Accès aux notifications non accordé.")
        val active = runCatching { l.activeNotifications.toList() }.getOrDefault(emptyList())
        val gone = mutableSetOf<String>()
        // Les applications ignorées, Igor ne les voit pas : il ne les efface pas non plus.
        val ignored = Abilities.ignoredApps(ctx).packages
        for (sbn in active) {
            if (!sbn.isClearable || sbn.packageName == l.packageName || sbn.packageName in ignored) continue
            if (app != null) {
                val name = IgorNotificationListener.label(l, sbn.packageName)
                val a = IgorNotificationListener.fold(app)
                if (!IgorNotificationListener.fold(name).contains(a) && !sbn.packageName.lowercase().contains(a)) continue
            }
            runCatching { l.cancelNotification(sbn.key) }
            gone += sbn.key
        }
        IgorNotificationListener.forget(gone + IgorNotificationListener.visible(ctx, app).map { it.entry.key })
        return ok()
    }
}

/** Musique : les sessions multimédias (par l'écouteur de notifications). */
object MediaAbility {
    fun run(ctx: Context, a: PhoneAction): ActionOutcome = when (a) {
        is PhoneAction.Media -> {
            val c = controller(ctx) ?: return err(ActionError.NotFound, "Aucune musique en cours sur le téléphone.")
            val t = c.transportControls
            when (a.command) {
                MediaCommand.Play -> t.play()
                MediaCommand.Pause -> t.pause()
                MediaCommand.Toggle -> if (c.playbackState?.state == PlaybackState.STATE_PLAYING) t.pause() else t.play()
                MediaCommand.Next -> t.skipToNext()
                MediaCommand.Previous -> t.skipToPrevious()
            }
            ok()
        }
        PhoneAction.MediaState -> ok(Results.media(state(ctx)))
        else -> err(ActionError.Invalid)
    }

    /** La session qui joue, sinon la première ; null sans accès ou sans musique. */
    private fun controller(ctx: Context): MediaController? {
        val sessions = runCatching {
            ctx.getSystemService(MediaSessionManager::class.java).getActiveSessions(IgorNotificationListener.component(ctx))
        }.getOrNull() ?: return null
        return sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: sessions.firstOrNull()
    }

    fun state(ctx: Context): MediaInfo {
        val c = controller(ctx) ?: return MediaInfo(null, null, null, false)
        val m = c.metadata
        return MediaInfo(
            IgorNotificationListener.label(ctx, c.packageName),
            m?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() },
            (m?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: m?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST))?.takeIf { it.isNotBlank() },
            c.playbackState?.state == PlaybackState.STATE_PLAYING,
        )
    }

}
