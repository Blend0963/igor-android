package work.igor.telephone

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import work.igor.commun.CauseSonnerie
import work.igor.commun.Delivery
import work.igor.commun.FiltreDnd
import work.igor.commun.NePasDerangerRegles
import work.igor.commun.SonnerieRegles

/**
 * La sonnerie qui fait retrouver l'appareil : une seule, pour l'ordre « sonner » d'Igor et pour « Trouver le
 * téléphone » de la montre, donc jamais deux lecteurs à la fois. Le flux de l'alarme, son volume au maximum le temps
 * de sonner puis remis ([VolumeAlarme]) : elle s'entend en silencieux et en vibreur. « Ne pas déranger » en silence
 * total est levé le temps de sonner si la personne l'a voulu ([NePasDeranger]).
 *
 * Elle s'arrête toujours : sur l'ordre « silence », sur l'arrêt de la montre, sur le bouton de la notification ou de
 * l'écran, ou au bout de sa durée ([SonnerieRegles.dureeMs] : deux minutes sur le téléphone, 20 secondes sur la
 * tablette et l'autoradio).
 */
object Sonnerie {
    private val main = Handler(Looper.getMainLooper())
    private var lecteur: MediaPlayer? = null
    private var volumePris = false
    private var appli: Context? = null
    private val fin = Runnable { appli?.let(::finit) }
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _cause = MutableStateFlow<CauseSonnerie?>(null)
    /** Qui fait sonner en ce moment ; null : rien ne sonne (l'écran plein se ferme). */
    val cause: StateFlow<CauseSonnerie?> = _cause.asStateFlow()

    /** Fait sonner (une sonnerie en cours est remplacée, jamais doublée). De n'importe quel fil. */
    fun sonne(ctx: Context, cause: CauseSonnerie) {
        val c = ctx.applicationContext
        surLeFil { sonneIci(c, cause) }
    }

    /** Arrête tout ; sans effet si rien ne sonne. De n'importe quel fil. */
    fun arrete(ctx: Context) {
        val c = ctx.applicationContext
        surLeFil { finit(c) }
    }

    /** Arrête seulement si c'est [cause] qui fait sonner (la connexion d'Igor qui s'arrête ne coupe pas la montre). */
    fun arreteSi(ctx: Context, cause: CauseSonnerie) {
        val c = ctx.applicationContext
        surLeFil { if (_cause.value == cause) finit(c) }
    }

    private fun surLeFil(geste: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) geste() else main.post(geste)
    }

    /** L'arrêt pour de bon (pas le remplacement par une autre sonnerie) : le site qui l'avait demandée est prévenu. */
    private fun finit(c: Context) {
        val dire = SonnerieRegles.ditLaFin(_cause.value)
        arreteIci(c)
        if (dire) portee.launch {
            // Le réseau peut manquer un instant ; au-delà, la durée de la sonnerie suffit au site.
            repeat(3) {
                // Une nouvelle sonnerie a commencé entre-temps : cette fin-là ne la concerne pas.
                if (_cause.value != null) return@launch
                val client = runCatching { Site.client(c) }.getOrNull() ?: return@launch
                val dit = runCatching { client.sendSonnerieFinie() }.getOrNull()
                runCatching { Site.keep(c, client) }
                if (dit == Delivery.Done || dit == Delivery.NotAllowed) return@launch
                delay(2_000)
            }
        }
    }

    private fun sonneIci(c: Context, cause: CauseSonnerie) {
        arreteIci(c)
        val store = Store(c)
        val duree = SonnerieRegles.dureeMs(cause, store.role, store.vues)
        val plein = SonnerieRegles.pleinEcran(cause, store.role, store.vues)
        appli = c
        _cause.value = cause
        // La minuterie d'abord : quoi qu'il arrive ensuite, l'arrêt est prévu.
        main.postDelayed(fin, duree)
        val uri = RingtoneManager.getActualDefaultRingtoneUri(c, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getActualDefaultRingtoneUri(c, RingtoneManager.TYPE_RINGTONE)
            ?: android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI
        try {
            NePasDeranger.leve(c)
            VolumeAlarme.prends(c); volumePris = true
            lecteur = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(c, uri)
                isLooping = true
                prepare()
                start()
            }
        } catch (_: Exception) {
            finit(c)
            return
        }
        Notices.sonnerie(c, cause, plein, duree)
    }

    private fun arreteIci(c: Context) {
        main.removeCallbacks(fin)
        lecteur?.let { runCatching { it.stop() }; runCatching { it.release() } }
        lecteur = null
        if (volumePris) { volumePris = false; VolumeAlarme.rends(c) }
        NePasDeranger.remets(c)
        Notices.cancelRinging(c)
        _cause.value = null
    }
}

/**
 * « Ne pas déranger » levé le temps de la sonnerie, puis remis ([NePasDerangerRegles]) : seulement si la personne
 * l'a voulu dans les réglages (« Retrouver ce téléphone ») et a déjà donné l'accès dans Android ; rien n'est demandé
 * ici. Igor pose « alarmes seulement », jamais « tout ». Le filtre d'avant est écrit sur le disque, comme le volume
 * ([VolumeAlarme]) : si Android tue le processus pendant la sonnerie, il est remis au démarrage.
 */
object NePasDeranger {
    private const val PREFS = "igor-ne-pas-deranger"
    private const val CLE = "avant"
    private var leve = false

    private fun nm(c: Context) = c.getSystemService(NotificationManager::class.java)
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** L'accès est-il déjà donné dans Android ? */
    fun acces(c: Context): Boolean = runCatching { nm(c).isNotificationPolicyAccessGranted }.getOrDefault(false)

    @Synchronized fun leve(c: Context) {
        if (leve) return
        runCatching {
            val nm = nm(c)
            val acces = nm.isNotificationPolicyAccessGranted
            val filtre = FiltreDnd.deAndroid(nm.currentInterruptionFilter)
            // En mode « priorité », les alarmes passent-elles ? (lisible seulement avec l'accès ; avant Android 9, toujours)
            val alarmes = !acces || Build.VERSION.SDK_INT < 28 ||
                nm.notificationPolicy.priorityCategories and NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS != 0
            if (filtre == null || !NePasDerangerRegles.aLever(Build.VERSION.SDK_INT, Store(c.applicationContext).leverNePasDeranger, acces, filtre, alarmes)) return
            // Écrit avant de toucher au filtre : rien n'est changé sans de quoi le remettre.
            if (!prefs(c).edit().putInt(CLE, filtre.android).commit()) return
            nm.setInterruptionFilter(NePasDerangerRegles.POSE.android)
            leve = true
        }
    }

    @Synchronized fun remets(c: Context) {
        if (!leve) return
        leve = false
        remetDuDisque(c)
    }

    /** Au démarrage du processus : un filtre resté levé par une sonnerie interrompue est remis. */
    @Synchronized fun remetSiBesoin(c: Context) {
        if (leve) return
        remetDuDisque(c)
    }

    private fun remetDuDisque(c: Context) {
        val p = prefs(c)
        if (!p.contains(CLE)) return
        runCatching {
            val nm = nm(c)
            if (nm.isNotificationPolicyAccessGranted) {
                NePasDerangerRegles.aRemettre(p.getInt(CLE, -1), FiltreDnd.deAndroid(nm.currentInterruptionFilter))?.let { nm.setInterruptionFilter(it.android) }
            }
        }
        p.edit().remove(CLE).apply()
    }
}
