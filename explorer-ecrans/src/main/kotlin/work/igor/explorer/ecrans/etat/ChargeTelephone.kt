package work.igor.explorer.ecrans.etat

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlinx.coroutines.delay
import work.igor.commun.explorer.MesureCharge
import work.igor.commun.explorer.ReglageCharge
import work.igor.commun.explorer.SuiviCharge

/** La batterie lue pendant que le téléphone sert d'écran à l'autoradio (commun, ChargeVoiture.kt). */
object ChargeTelephone {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(ReglageCharge.PREFS, Context.MODE_PRIVATE)

    fun mesure(c: Context, t: Long = System.currentTimeMillis()): MesureCharge? {
        val i = runCatching { c.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull() ?: return null
        val n = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val e = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (n < 0 || e <= 0) return null
        val brut = runCatching { c.getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) }.getOrNull()
        return MesureCharge(t, 100 * n / e, i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0).takeIf { it > 0 }?.let { it / 10.0 },
            brut?.let(SuiviCharge::milliamperes), i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
    }

    /** Mesure tant qu'on l'attend ; [change] : la carte devient sobre, ou reprend son allure. */
    suspend fun suis(c: Context, lis: () -> MesureCharge? = { mesure(c) }, change: (Boolean) -> Unit) {
        val s = SuiviCharge()
        var avant = false
        try {
            while (true) {
                lis()?.let(s::ajoute)
                if (s.sobre != avant) { avant = s.sobre; change(avant) }
                s.resume()?.let { prefs(c).edit().putString(ReglageCharge.DERNIER, it).apply() }
                delay(SuiviCharge.PAS_MS)
            }
        } finally { if (avant) change(false) }
    }

    /** « Baisser la luminosité… » : éteint au départ, la pleine luminosité étant une demande de l'utilisateur. */
    fun baisse(c: Context): Boolean = prefs(c).getBoolean(ReglageCharge.BAISSER, false)
}
