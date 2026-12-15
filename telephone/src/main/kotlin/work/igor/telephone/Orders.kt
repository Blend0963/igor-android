package work.igor.telephone

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import work.igor.commun.DeviceOrder
import work.igor.commun.DeviceRules
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicInteger

/**
 * Les ordres d'Igor, exécutés sur Android (lus, validés et dédoublonnés dans
 * `commun`). Un ordre qui ne peut pas se faire ici (administration non
 * accordée…) est ignoré sans bruit : il a déjà été acquitté.
 */
object Orders {
    /** Combien d'écrans d'Igor sont visibles : visible, l'application se met devant elle-même. */
    internal val visible = AtomicInteger(0)

    /**
     * Un jeton tiré à chaque lancement du processus, joint aux intentions que
     * les ordres envoient à l'écran principal : une autre application ne peut
     * pas se faire passer pour un ordre d'Igor (l'activité est exportée).
     */
    internal val nonce: String = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

    private val _brightness = MutableStateFlow<Int?>(null)
    /** La dernière luminosité demandée par Igor (0 à 100), ou null. */
    val brightness: StateFlow<Int?> = _brightness.asStateFlow()
    private val _follow = MutableStateFlow(true)
    val followBrightness: StateFlow<Boolean> = _follow.asStateFlow()

    private val _voile = MutableStateFlow(false)
    /** La tablette voilée par « maison éteinte » : noire, au plus bas ; un toucher ou l'ordre « allumé » la rallume. */
    val voile: StateFlow<Boolean> = _voile.asStateFlow()

    private val _sommeil = MutableStateFlow(false)
    /** « Maison éteinte » en cours : le cœur a dit « éteint », pas encore « allumé » (la re-veille de 30 s). */
    val sommeil: StateFlow<Boolean> = _sommeil.asStateFlow()

    /** Le dernier toucher sur l'écran (horloge `SystemClock.elapsedRealtime`), lu par la re-veille. */
    @Volatile var dernierToucher: Long = 0L
        private set

    fun toucher(maintenant: Long) { dernierToucher = maintenant }

    /** Le toucher sur le voile : l'écran se rallume, sur place (rien ne part au site). */
    fun leveVoile() { dernierToucher = android.os.SystemClock.elapsedRealtime(); _voile.value = false }

    /** Le bouton « Éteindre l'écran » de la tablette : le voile, sans dire que la maison dort. */
    fun voileManuel() { _voile.value = true }

    /** La re-veille : maison éteinte, 30 s sans toucher (VeilleEcran.revoiler). */
    internal fun revoile() { _voile.value = true }

    fun load(ctx: Context) {
        val s = Store(ctx.applicationContext)
        _brightness.value = s.brightness
        _follow.value = s.followBrightness
    }

    fun setFollowBrightness(ctx: Context, on: Boolean) {
        Store(ctx.applicationContext).followBrightness = on
        _follow.value = on
    }

    fun run(ctx: Context, o: DeviceOrder) {
        when (o) {
            // « Maison éteinte » (le cœur) : la tablette se voile, le téléphone se verrouille ; « allumé » rallume tout.
            is DeviceOrder.Screen -> {
                val s = Store(ctx.applicationContext)
                when (work.igor.commun.VeilleEcran.geste(o.on, s.role, s.vues)) {
                    work.igor.commun.GesteEcran.REVEILLER -> { _sommeil.value = false; _voile.value = false; wake(ctx); front(ctx, o.label) { putExtra(EXTRA_WAKE, true) } }
                    // « veille » (le bouton « Éteindre l'écran » du mur, lot 2) : le voile seul, sans dire que la maison dort.
                    work.igor.commun.GesteEcran.VOILER -> { if (!o.douce) _sommeil.value = true; _voile.value = true }
                    work.igor.commun.GesteEcran.VERROUILLER -> lock(ctx)
                }
            }
            is DeviceOrder.Brightness -> {
                Store(ctx.applicationContext).brightness = o.percent
                _brightness.value = o.percent
            }
            DeviceOrder.Home -> front(ctx, o.label) { putExtra(EXTRA_HOME, true) }
            DeviceOrder.Ring -> Ringer.start(ctx)
            is DeviceOrder.Open -> front(ctx, o.label) { putExtra(EXTRA_OPEN, o.target.text) }
            // « Ouvrir » (https seulement) ou « Copier », par une notification.
            is DeviceOrder.Link, is DeviceOrder.Text -> work.igor.telephone.actions.Traces.order(ctx, o)
            // La voiture : suivi par l'autoradio seulement ; ailleurs, l'ordre est acquitté et rien ne se passe.
            is DeviceOrder.Obd -> if (DeviceRules.car(Store(ctx.applicationContext).role)) work.igor.telephone.voiture.Autoradio.ordre(ctx, o)
            // « Rentrer » (la montre) : le site ne l'envoie qu'aux téléphones « tout » ; jamais suivi par l'autoradio.
            // L'essai de pilotage de Deezer : l'autoradio seul, réglage allumé (Autoradio.deezer le vérifie).
            is DeviceOrder.Deezer -> if (DeviceRules.car(Store(ctx.applicationContext).role)) work.igor.telephone.voiture.Autoradio.deezer(ctx, o)
            is DeviceOrder.Rentrer -> if (!DeviceRules.car(Store(ctx.applicationContext).role)) work.igor.telephone.montre.RentrerMontre.lance(ctx, o.mode)
            // « Itinéraire vers … » : une notification qui ouvre le choix du trajet dans Explorer (téléphone seulement).
            is DeviceOrder.Destination -> work.igor.telephone.guidage.DestinationNotification.montre(ctx, o.trajet)
        }
    }

    /** Allume l'écran quelques secondes (l'activité, devant, le garde ensuite si elle le veut). */
    @Suppress("DEPRECATION")
    private fun wake(ctx: Context) {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        runCatching {
            pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "igor:ecran").acquire(10_000)
        }
    }

    /** Éteint l'écran, si l'administration de l'appareil a été accordée ; sinon rien. */
    private fun lock(ctx: Context) {
        if (!IgorAdmin.active(ctx)) return
        runCatching { (ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager).lockNow() }
    }

    /**
     * Met Igor devant. Visible, il le fait lui-même ; en arrière-plan, Android 10
     * et plus ne laissent ouvrir une activité que par une notification plein écran.
     */
    private fun front(ctx: Context, label: String, extras: Intent.() -> Unit) {
        val intent = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            .putExtra(EXTRA_NONCE, nonce)
            .apply(extras)
        if (visible.get() > 0) {
            runCatching { ctx.startActivity(intent) }
            return
        }
        // Essayé tout de même (permis à l'écran d'accueil, par exemple) ; la notification couvre le reste, l'écran l'efface.
        runCatching { ctx.startActivity(intent) }
        Notices.front(ctx, label, intent)
    }

    const val EXTRA_NONCE = "igor.ordre"
    const val EXTRA_WAKE = "igor.ordre.reveil"
    const val EXTRA_HOME = "igor.ordre.accueil"
    const val EXTRA_OPEN = "igor.ordre.ouvrir"
}

/** « sonner » : 20 secondes de sonnerie sur le flux de l'alarme, même en silencieux ; un toucher sur la notification l'arrête. */
object Ringer {
    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var held = false

    fun start(ctx: Context) {
        val c = ctx.applicationContext
        stop(c)
        val uri = RingtoneManager.getActualDefaultRingtoneUri(c, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getActualDefaultRingtoneUri(c, RingtoneManager.TYPE_RINGTONE)
            ?: android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI
        try {
            VolumeAlarme.prends(c); held = true
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(c, uri)
                isLooping = true
                prepare()
                start()
            }
        } catch (_: Exception) {
            stop(c)
            return
        }
        Notices.ringing(c)
        main.postDelayed({ stop(c) }, 20_000)
    }

    fun stop(ctx: Context) {
        val c = ctx.applicationContext
        main.removeCallbacksAndMessages(null)
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        if (held) { held = false; VolumeAlarme.rends(c) }
        Notices.cancelRinging(c)
    }
}

/**
 * Le volume de l'alarme mis au maximum le temps de sonner, puis remis : partagé entre « sonner » (Igor) et « trouver
 * le téléphone » (la montre), qui peuvent se chevaucher. Le premier qui prend garde le volume d'avant ; le dernier
 * qui rend le remet.
 */
object VolumeAlarme {
    private const val PREFS = "igor-volume-alarme"
    private const val CLE = "avant"
    private var avant: Int? = null
    private var prises = 0

    private fun am(c: Context) = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized fun prends(c: Context) {
        val am = am(c)
        if (prises++ == 0) {
            avant = runCatching { am.getStreamVolume(AudioManager.STREAM_ALARM) }.getOrNull()
            // Écrit sur le disque : si Android tue le processus pendant la sonnerie, le volume est remis au démarrage.
            avant?.let { prefs(c).edit().putInt(CLE, it).commit() }
        }
        runCatching { am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0) }
    }

    @Synchronized fun rends(c: Context) {
        if (prises == 0) return
        if (--prises == 0) {
            avant?.let { v -> runCatching { am(c).setStreamVolume(AudioManager.STREAM_ALARM, v, 0) } }
            avant = null
            prefs(c).edit().remove(CLE).apply()
        }
    }

    /** Au démarrage du processus : un volume resté au maximum par une sonnerie interrompue est remis. */
    @Synchronized fun remetSiBesoin(c: Context) {
        if (prises > 0) return
        val p = prefs(c)
        if (!p.contains(CLE)) return
        val v = p.getInt(CLE, -1)
        if (v >= 0) runCatching { am(c).setStreamVolume(AudioManager.STREAM_ALARM, v, 0) }
        p.edit().remove(CLE).apply()
    }
}

/** L'administration de l'appareil, pour la seule chose qu'Igor en fait : éteindre l'écran (`lockNow`). */
class IgorAdminReceiver : DeviceAdminReceiver()

object IgorAdmin {
    private fun component(ctx: Context) = ComponentName(ctx.applicationContext, IgorAdminReceiver::class.java)
    private fun dpm(ctx: Context) = ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    fun active(ctx: Context): Boolean = runCatching { dpm(ctx).isAdminActive(component(ctx)) }.getOrDefault(false)

    /** L'écran d'Android qui l'accorde, avec l'explication. */
    fun ask(ctx: Context): Intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component(ctx))
        .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Igor s'en sert pour une seule chose : éteindre l'écran quand il le demande. Retirable à tout moment dans ses réglages.")

    fun remove(ctx: Context) { runCatching { dpm(ctx).removeActiveAdmin(component(ctx)) } }
}

/** La tablette : l'écran d'accueil d'Android (alias désactivé par défaut), seulement en rôle tablette et sur demande. */
object Kiosk {
    private fun alias(ctx: Context) = ComponentName(ctx.applicationContext, "work.igor.telephone.Accueil")

    fun homeEnabled(ctx: Context): Boolean =
        ctx.packageManager.getComponentEnabledSetting(alias(ctx)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    private fun setHome(ctx: Context, on: Boolean) {
        runCatching {
            ctx.packageManager.setComponentEnabledSetting(
                alias(ctx),
                if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
    }

    /** Met l'alias d'accord avec le rôle et le souhait (un rôle changé l'éteint). */
    fun apply(ctx: Context) {
        val s = Store(ctx.applicationContext)
        val want = DeviceRules.homeScreen(s.role, s.homeWanted, s.vues)
        if (want != homeEnabled(ctx)) setHome(ctx, want)
    }

    fun setWanted(ctx: Context, on: Boolean) {
        Store(ctx.applicationContext).homeWanted = on
        apply(ctx)
    }

    /** Oublié (désappairé) : plus d'écran d'accueil. */
    fun off(ctx: Context) = setHome(ctx, false)

    /** Android lance-t-il Igor au bouton Accueil ? (null : illisible) */
    fun parDefaut(ctx: Context): Boolean? = runCatching {
        val accueil = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        ctx.packageManager.resolveActivity(accueil, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == ctx.packageName
    }.getOrNull()

    /** Où en est l'écran d'accueil, pour la page de la tablette. */
    fun etat(ctx: Context): work.igor.commun.EtatAccueil = work.igor.commun.EcranAccueil.etat(homeEnabled(ctx), parDefaut(ctx))

    /**
     * Le réglage d'Android où se choisit l'application d'accueil : « Application d'accueil » (HOME_SETTINGS), sinon les
     * applications par défaut, sinon les réglages. Faux si aucun ne s'ouvre.
     */
    fun ouvreReglage(ctx: Context): Boolean {
        val essais = listOfNotNull(
            Intent(android.provider.Settings.ACTION_HOME_SETTINGS),
            if (android.os.Build.VERSION.SDK_INT >= 24) Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS) else null,
            Intent(android.provider.Settings.ACTION_SETTINGS),
        )
        return essais.any { i -> runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false) }
    }
}
