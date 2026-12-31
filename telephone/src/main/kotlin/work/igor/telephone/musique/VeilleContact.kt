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
internal class VeilleContact(private val ctx: Context, private val roule: () -> Boolean, private val coupe: () -> Unit, private val revient: () -> Unit) {
    // Lisible avant le premier déverrouillage : l'autoradio démarre Igor avant. Rien de privé ici, seulement une heure.
    private val prefs by lazy { ctx.createDeviceProtectedStorageContext().getSharedPreferences("musique-contact", Context.MODE_PRIVATE) }
    private var branche = false
    private var ecrit = 0L
    private var sommeil = endormi()

    fun branche() {
        if (branche) return
        branche = true
        if (!recent(runCatching { prefs.getString(CLE, null) }.getOrNull(), demarrages(), SystemClock.elapsedRealtime())) coupe()
        runCatching {
            ctx.registerReceiver(object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) = when {
                    i.action == Intent.ACTION_SCREEN_ON -> retour()
                    // Un écran éteint en roulant (veille, bouton de l'autoradio) n'est pas le contact.
                    i.action == Intent.ACTION_SCREEN_OFF && roule() -> Unit
                    else -> arret()
                }
            }, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SHUTDOWN) })
        }
    }

    /** Toutes les quelques secondes ; [joue] : le son sort, ou va sortir. */
    fun tic(joue: Boolean) {
        verifie()
        val a = SystemClock.elapsedRealtime()
        if (joue && a - ecrit >= ECRIT_MS) { ecrit = a; runCatching { prefs.edit().putString(CLE, "${demarrages()};$a").apply() } }
    }

    /** Un sommeil sans annonce, vu avant tout geste : sinon il couperait juste après la musique que ce geste relance. */
    fun verifie() { if (endormi() - sommeil > SOMMEIL_MS) { arret(); retour() } }

    private fun arret() {
        ecrit = 0
        runCatching { prefs.edit().remove(CLE).apply() }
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
