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
import java.lang.ref.WeakReference
import java.text.Normalizer

/** Une notification gardée en mémoire vive seulement (perdue au redémarrage), avec sa réponse rapide si elle en a une. */
internal class Kept(val entry: NotificationEntry, val pkg: String, val reply: Pair<PendingIntent, RemoteInput>?)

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
        // Celles déjà là (le processus a pu renaître, l'application être mise à jour) : relues, pas seulement les suivantes.
        relit()
    }
    override fun onListenerDisconnected() { instance = null }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!retient()) { forgetAll(); return }
        garde(sbn)
    }

    /** L'accès sert aussi à la musique : rien n'est retenu tant que la capacité « notifications » n'est pas allumée. */
    private fun retient(): Boolean = Abilities.phone(this) && Abilities.wanted(this, Capability.Notifications)

    /** Relit les notifications présentes dans Android (à la connexion et à chaque lecture demandée par Igor). */
    fun relit() {
        if (!retient()) { forgetAll(); return }
        val presentes = runCatching { activeNotifications?.toList() }.getOrNull() ?: return
        presentes.sortedBy { it.postTime }.forEach { runCatching { garde(it) } }
    }

    private fun garde(sbn: StatusBarNotification) {
        val n = sbn.notification
        val x = n.extras
        val title = x.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = (x.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: x.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: ""
        val posted = PostedNotification(
            pkg = sbn.packageName, ongoing = sbn.isOngoing, clearable = sbn.isClearable,
            groupSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0,
            foregroundService = n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0,
            category = n.category, title = title, text = text,
        )
        // Vue, gardée ou non : proposée dans le choix des applications ignorées.
        if (!sbn.isOngoing) seen(sbn.packageName)
        if (!NotificationFilter.keeps(posted, packageName, Abilities.ignoredApps(this).packages)) return
        val reply = n.actions?.firstNotNullOfOrNull { a ->
            a.remoteInputs?.firstOrNull { it.allowFreeFormInput }?.let { a.actionIntent to it }
        }
        val app = label(this, sbn.packageName)
        remember(Kept(NotificationEntry(sbn.key, app, Privacy.shown(title), Privacy.shown(text), sbn.postTime, reply != null), sbn.packageName, reply))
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
            kept.addFirst(k)
            while (kept.size > 50) kept.removeLast()
        }

        @Synchronized internal fun list(app: String?): List<Kept> = kept.filter { app == null || matches(it, app) }

        /** Ce qu'Igor montre : la liste réglable est relue à chaque fois (une application ajoutée disparaît aussitôt). */
        internal fun visible(ctx: Context, app: String?): List<Kept> =
            NotificationFilter.visible(list(app), ctx.packageName, Abilities.ignoredApps(ctx).packages) { it.pkg }

        @Synchronized internal fun find(key: String): Kept? = kept.firstOrNull { it.entry.key == key }

        @Synchronized internal fun forget(keys: Set<String>) { kept.removeAll { it.entry.key in keys } }

        /** La capacité éteinte : tout ce qui était retenu s'oublie. */
        @Synchronized fun forgetAll() { kept.clear() }

        internal fun matches(k: Kept, app: String): Boolean {
            val a = fold(app)
            return fold(k.entry.app).contains(a) || k.pkg.lowercase().contains(a)
        }

        internal fun fold(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase().trim()

        internal fun label(ctx: Context, pkg: String): String = runCatching {
            ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)

        fun component(ctx: Context) = ComponentName(ctx, IgorNotificationListener::class.java)

        /**
         * Demande à Android de rebrancher l'écouteur (au démarrage, après une mise à jour, ou quand il n'est pas branché
         * alors que l'accès est accordé : Android l'oublie parfois après une mise à jour).
         */
        fun rebranche(ctx: Context) {
            if (instance?.get() != null || !Abilities.listenerGranted(ctx)) return
            runCatching { NotificationListenerService.requestRebind(component(ctx)) }
        }
    }
}

/** Notifications : lire les dernières, répondre par la réponse rapide, effacer. */
object NotificationsAbility {
    fun run(ctx: Context, a: PhoneAction): ActionOutcome = when (a) {
        is PhoneAction.ReadNotifications -> {
            // Relues dans Android à chaque demande : celles d'avant le démarrage de l'écouteur comptent aussi.
            val l = IgorNotificationListener.instance?.get()
            if (l == null) {
                IgorNotificationListener.rebranche(ctx)
                err(ActionError.Refused, "L'écouteur de notifications d'Igor n'est pas branché : rouvrez Igor, ou retirez puis redonnez l'accès aux notifications.")
            } else {
                runCatching { l.relit() }
                ok(Results.notifications(IgorNotificationListener.visible(ctx, a.app).take(a.limit).map { it.entry }))
            }
        }
        is PhoneAction.ReplyNotification -> reply(ctx, a)
        is PhoneAction.ClearNotifications -> clear(ctx, a.app)
        else -> err(ActionError.Invalid)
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
