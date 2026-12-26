package work.igor.telephone.position

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.BatteryManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import work.igor.commun.Delivery
import work.igor.commun.DeviceState
import work.igor.commun.ModeSonnerie
import work.igor.commun.SiteClient
import work.igor.commun.StatePolicy
import work.igor.telephone.Site
import work.igor.telephone.Store

/**
 * Tells the site the battery, the charging and the screen (plan 5,
 * `POST /etat`, shown on the site's « Appareils » page): a notable change at
 * once, any other at most every 5 minutes ([StatePolicy]).
 *
 * Branché par [PositionLink] : démarré avec la connexion permanente, arrêté
 * avec elle (idempotents, fil principal). Aucune autorisation n'est demandée.
 */
class DeviceStateReporter(
    context: Context,
    private val clientOf: (Context) -> SiteClient? = { Site.client(it) },
) {
    private val app = context.applicationContext
    private val policy = StatePolicy()
    private var scope: CoroutineScope? = null
    private var sending = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = offer(read(i.takeIf { it.action == Intent.ACTION_BATTERY_CHANGED }))
    }

    fun start() {
        if (scope != null) return
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = s
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            // Le mode de sonnerie (normal, vibreur, silencieux) : dit dès qu'il change.
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
        }
        // System broadcasts only: nothing from other applications comes in.
        ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        s.launch { while (isActive) { offer(read(null)); delay(TICK_MS) } }
    }

    fun stop() {
        if (scope == null) return
        runCatching { app.unregisterReceiver(receiver) }
        scope?.cancel()
        scope = null
        sending = false
    }

    private fun read(battery: Intent?): DeviceState = etat(app, battery)

    /** The battery from its last broadcast (sticky: asked without registering anything). */
    companion object {
        private const val TICK_MS = 60_000L

        /** L'état de l'appareil à l'instant (aussi le signe de vie de l'autoradio, Connection.kt). */
        fun etat(app: Context, battery: Intent? = null): DeviceState {
        val b = battery ?: runCatching { app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        val level = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = b?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) (level * 100 / scale).coerceIn(0, 100) else null
        val plugged = b?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)?.takeIf { it >= 0 }
        val screen = runCatching { (app.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive }.getOrNull()
        // Le téléphone et l'IA : les capacités allumées et permises, les déclencheurs allumés (rien sur la tablette ni l'autoradio).
        val phone = work.igor.telephone.actions.Abilities.phone(app)
        return DeviceState(percent, plugged?.let { it != 0 }, screen,
            capacites = if (phone) work.igor.telephone.actions.Abilities.announced(app).sortedBy { it.ordinal } else null,
            declencheurs = if (phone) work.igor.telephone.actions.Abilities.triggersOn(app) else null,
            // « Retrouver mon téléphone » : le mode de sonnerie, sur le téléphone seulement.
            ringer = if (phone) ModeSonnerie.deAndroid(runCatching { (app.getSystemService(Context.AUDIO_SERVICE) as AudioManager).ringerMode }.getOrNull()) else null)
        }
    }

    private fun offer(state: DeviceState) {
        val s = scope ?: return
        if (sending) return
        val now = System.currentTimeMillis() + Store(app).clockOffset
        if (!policy.shouldSend(state, now)) return
        policy.attempted(now)
        sending = true
        s.launch {
            try {
                val client = clientOf(app) ?: return@launch
                val d = client.sendState(state)
                Site.keep(app, client)
                // Refused by the role: not asked again before the next change.
                if (d == Delivery.Done || d == Delivery.NotAllowed) policy.sent(state, now)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Tried again at the next change or turn.
            } finally {
                sending = false
            }
        }
    }

}
