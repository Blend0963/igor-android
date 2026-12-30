package work.igor.telephone.montre

import android.content.Context
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import work.igor.commun.montre.CommandeLecteur
import work.igor.commun.montre.MusiqueRegles
import work.igor.connect.contrat.Musique
import work.igor.telephone.actions.IgorNotificationListener
import work.igor.telephone.musique.EnceinteTelephone

/**
 * La musique du téléphone sur la montre : les sessions multimédias, lues avec l'accès aux notifications d'Igor (son
 * écouteur, [IgorNotificationListener]), suivies tant que la montre est connectée et le réglage allumé. Ce qui joue
 * part à Connect à chaque changement, au plus une fois par seconde ; les commandes de la montre vont au lecteur actif
 * (celui qui joue, sinon le premier) et le volume au flux musique d'Android. Sans l'accès, rien ne se passe.
 */
object MusiqueMontre {
    private val main = Handler(Looper.getMainLooper())
    private var appli: Context? = null
    private var gestionnaire: MediaSessionManager? = null
    private var sessions: List<MediaController> = emptyList()
    @Volatile private var voulue = false
    private var suivie = false
    private val courante = MutableStateFlow<Musique?>(null)

    private val rappel = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publie()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publie()
        override fun onAudioInfoChanged(info: MediaController.PlaybackInfo) = publie()
        override fun onSessionDestroyed() = publie()
    }

    private val sessionsChangees = MediaSessionManager.OnActiveSessionsChangedListener { l -> prend(l.orEmpty()) }

    fun branche(ctx: Context, p: CoroutineScope) {
        appli = ctx
        p.launch {
            combine(Montre.etat.map { it.connectee }, Montre.reglagesFlux.map { it.musique }) { c, v -> c && v }
                .distinctUntilChanged()
                .collect { actif -> voulue = actif; main.post { if (actif) suit() else lache() } }
        }
        // Au plus un envoi par seconde : le StateFlow ne garde que le dernier état pendant l'attente.
        p.launch { courante.filterNotNull().collect { m -> if (voulue) Montre.ordre(m); delay(MusiqueRegles.INTERVALLE_MS) } }
    }

    /** L'écouteur de notifications vient de (re)naître : l'accès est peut-être là maintenant. */
    fun reessaie() { if (voulue) main.post { suit() } }

    private fun suit() {
        if (suivie) return
        val c = appli ?: return
        val m = c.getSystemService(MediaSessionManager::class.java) ?: return
        val composant = IgorNotificationListener.component(c)
        try {
            m.addOnActiveSessionsChangedListener(sessionsChangees, composant, main)
            gestionnaire = m
            suivie = true
            prend(m.getActiveSessions(composant))
        } catch (_: SecurityException) {
            // L'accès aux notifications n'est pas accordé : rien.
        }
    }

    private fun lache() {
        if (!suivie) return
        runCatching { gestionnaire?.removeOnActiveSessionsChangedListener(sessionsChangees) }
        sessions.forEach { runCatching { it.unregisterCallback(rappel) } }
        sessions = emptyList(); gestionnaire = null; suivie = false
        courante.value = null
    }

    private fun prend(l: List<MediaController>) {
        val c = appli ?: return
        sessions.forEach { runCatching { it.unregisterCallback(rappel) } }
        sessions = l.filter { utile(it, c) }
        sessions.forEach { runCatching { it.registerCallback(rappel, main) } }
        publie()
    }

    /** Les autres applications, et la musique d'Igor jouée sur ce téléphone ([EnceinteTelephone]). */
    private fun utile(m: MediaController, c: Context) = m.packageName != c.packageName || m.sessionToken == EnceinteTelephone.session

    private fun choisie(): MediaController? =
        sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: sessions.firstOrNull()

    private fun publie() {
        val c = appli ?: return
        if (!suivie) return
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val volume = runCatching { am.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrNull()
        val max = runCatching { am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }.getOrNull()
        val s = choisie()
        val md = s?.metadata
        courante.value = MusiqueRegles.musique(
            lecture = s?.playbackState?.state == PlaybackState.STATE_PLAYING,
            titre = md?.getString(MediaMetadata.METADATA_KEY_TITLE),
            artiste = md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
            album = md?.getString(MediaMetadata.METADATA_KEY_ALBUM),
            dureeMs = md?.getLong(MediaMetadata.METADATA_KEY_DURATION),
            positionMs = s?.playbackState?.position,
            volume = volume, volumeMax = max,
        )
    }

    /** Une commande de la montre ; ignorée si le réglage est éteint ou si elle est inconnue. */
    fun commande(ctx: Context, action: String?) {
        val c = ctx.applicationContext
        if (!Montre.reglages(c).musique) return
        val cmd = MusiqueRegles.commande(action) ?: return
        main.post {
            runCatching {
                when (cmd) {
                    CommandeLecteur.VolumePlus, CommandeLecteur.VolumeMoins -> {
                        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (cmd == CommandeLecteur.VolumePlus) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
                    }
                    else -> {
                        val s = choisie() ?: controleur(c) ?: return@runCatching
                        val t = s.transportControls
                        when (cmd) {
                            CommandeLecteur.Lecture -> t.play()
                            CommandeLecteur.Pause -> t.pause()
                            CommandeLecteur.Bascule -> if (s.playbackState?.state == PlaybackState.STATE_PLAYING) t.pause() else t.play()
                            CommandeLecteur.Suivant -> t.skipToNext()
                            CommandeLecteur.Precedent -> t.skipToPrevious()
                            else -> {}
                        }
                    }
                }
            }
            publie()
        }
    }

    /** Sans suivi (la montre vient de se connecter), la session lue tout de suite. */
    private fun controleur(c: Context): MediaController? = runCatching {
        val l = c.getSystemService(MediaSessionManager::class.java).getActiveSessions(IgorNotificationListener.component(c)).filter { utile(it, c) }
        l.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: l.firstOrNull()
    }.getOrNull()
}
