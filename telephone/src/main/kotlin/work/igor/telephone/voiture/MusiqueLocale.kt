package work.igor.telephone.voiture

import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import work.igor.telephone.actions.IgorNotificationListener
import work.igor.voiture.ecrans.CommandeMusique
import work.igor.voiture.ecrans.MusiqueVue

/**
 * La musique qui joue sur l'autoradio même (Deezer, la radio…) : ses sessions multimédias, lues avec l'accès aux
 * notifications d'Igor (comme la musique du téléphone, `MediaAbility`). Suivie en direct (sessions qui changent, lecture,
 * morceau) ; la session qui joue est préférée, sinon la première. Sans l'accès, [suit] rend false et rien n'est lu.
 */
class MusiqueLocale(private val ctx: Context, private val interne: Interne? = null, private val change: (MusiqueVue?) -> Unit) {
    /** Le lecteur d'Igor lui-même (l'enceinte de Music Assistant) : ses sessions ne passent pas par les notifications. */
    interface Interne {
        fun vue(): MusiqueVue?
        /** Après « Parler » ou un message ; sans effet si le contact a été coupé entre-temps. */
        fun relance()
        fun commande(c: CommandeMusique)
    }

    private val main = Handler(Looper.getMainLooper())
    private var gestionnaire: MediaSessionManager? = null
    private var sessions: List<MediaController> = emptyList()
    @Volatile var suivie = false
        private set

    private val rappel = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publie()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publie()
        override fun onSessionDestroyed() = publie()
    }

    private val sessionsChangees = MediaSessionManager.OnActiveSessionsChangedListener { l -> prend(l.orEmpty()) }

    /** Commence à suivre (une fois) ; false : l'accès aux notifications manque (à redemander au retour devant). */
    fun suit(): Boolean {
        if (suivie) return true
        val m = ctx.getSystemService(MediaSessionManager::class.java) ?: return false
        val composant = IgorNotificationListener.component(ctx)
        return try {
            m.addOnActiveSessionsChangedListener(sessionsChangees, composant, main)
            gestionnaire = m
            suivie = true
            prend(m.getActiveSessions(composant))
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private fun prend(l: List<MediaController>) {
        sessions.forEach { runCatching { it.unregisterCallback(rappel) } }
        sessions = l.filter { it.packageName != ctx.packageName }
        sessions.forEach { runCatching { it.registerCallback(rappel, main) } }
        publie()
    }

    private fun choisie(): MediaController? =
        sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: sessions.firstOrNull()

    /** L'enceinte d'Igor passe d'abord, sauf en pause pendant qu'une autre application joue. */
    private fun chezIgor(): Interne? = interne?.takeIf { i ->
        i.vue()?.let { v -> v.joue || choisie()?.playbackState?.state != PlaybackState.STATE_PLAYING } == true
    }

    /** Ce que joue l'enceinte d'Igor a changé. */
    fun relit() = publie()

    private fun publie() {
        chezIgor()?.let { change(it.vue()); return }
        val c = choisie()
        change(c?.let { vue(it) })
    }

    private fun vue(c: MediaController): MusiqueVue {
        val m = c.metadata
        return MusiqueVue(
            IgorNotificationListener.label(ctx, c.packageName),
            m?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() },
            (m?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: m?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST))?.takeIf { it.isNotBlank() },
            c.playbackState?.state == PlaybackState.STATE_PLAYING,
        )
    }

    /**
     * Remet en lecture la session montrée (la relance après « Parler », RepriseMusique) : `play()`, jamais la bascule
     * lecture/pause de [commande], qui pourrait remettre en pause. False : aucune session.
     */
    fun lecture(): Boolean {
        chezIgor()?.let { it.relance(); return true }
        val c = choisie() ?: return false
        c.transportControls.play()
        return true
    }

    /** Une commande à la session montrée ; false : aucune session. */
    fun commande(cmd: CommandeMusique): Boolean {
        chezIgor()?.let { it.commande(cmd); return true }
        val c = choisie() ?: return false
        val t = c.transportControls
        when (cmd) {
            CommandeMusique.Precedent -> t.skipToPrevious()
            CommandeMusique.Suivant -> t.skipToNext()
            CommandeMusique.LecturePause -> if (c.playbackState?.state == PlaybackState.STATE_PLAYING) t.pause() else t.play()
        }
        return true
    }
}
