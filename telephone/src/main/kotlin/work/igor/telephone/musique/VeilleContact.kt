package work.igor.telephone.musique

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import android.provider.Settings

/**
 * Le contact coupé, tel que l'autoradio le laisse voir : l'écran éteint, l'arrêt d'Android, ou un temps passé endormi (certains
 * s'endorment sans rien annoncer). Un autoradio qui redémarre, ou qui relance Igor longtemps après, revient lui aussi d'une coupure.
 * Tout s'appelle sur le fil principal.
 */
internal class VeilleContact(private val ctx: Context, private val coupe: () -> Unit, private val revient: () -> Unit) {
    private val prefs = ctx.getSharedPreferences("musique-contact", Context.MODE_PRIVATE)
    private var branche = false
    private var ecrit = 0L
    private var sommeil = endormi()

    fun branche() {
        if (branche) return
        branche = true
        if (!recent(prefs.getString(CLE, null), demarrages(), SystemClock.elapsedRealtime())) coupe()
        runCatching {
            ctx.registerReceiver(object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) = if (i.action == Intent.ACTION_SCREEN_ON) retour() else arret()
            }, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SHUTDOWN) })
        }
    }

    /** Toutes les quelques secondes ; [joue] : le son sort, ou va sortir. */
    fun tic(joue: Boolean) {
        val s = endormi()
        if (s - sommeil > SOMMEIL_MS) { arret(); retour() }
        val a = SystemClock.elapsedRealtime()
        if (joue && a - ecrit >= ECRIT_MS) { ecrit = a; prefs.edit().putString(CLE, "${demarrages()};$a").apply() }
    }

    private fun arret() {
        ecrit = 0
        prefs.edit().remove(CLE).apply()
        coupe()
    }

    private fun retour() { sommeil = endormi(); revient() }

    /** Le temps passé endormi depuis le démarrage. */
    private fun endormi() = SystemClock.elapsedRealtime() - SystemClock.uptimeMillis()
    private fun demarrages(): String = runCatching { Settings.Global.getInt(ctx.contentResolver, Settings.Global.BOOT_COUNT) }.getOrDefault(0).toString()

    companion object {
        private const val CLE = "joue"
        private const val ECRIT_MS = 15_000L
        const val SOMMEIL_MS = 5_000L
        const val RECENT_MS = 60_000L

        /** Igor relancé en pleine lecture (mise à jour, incident) : la musique continue. Sinon, le contact a été coupé. */
        fun recent(garde: String?, demarrage: String, maintenant: Long): Boolean {
            val (d, t) = garde?.split(';')?.takeIf { it.size == 2 } ?: return false
            return d == demarrage && maintenant - (t.toLongOrNull() ?: return false) in 0 until RECENT_MS
        }
    }
}
