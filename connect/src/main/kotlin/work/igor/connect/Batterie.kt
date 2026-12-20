// Igor Connect (AGPL-3.0, voir LICENSE) : l'exemption d'économie de batterie (croquis 145, tâche 7).
package work.igor.connect

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/** Android laisse-t-il Connect tranquille ? Sinon, la demande d'exemption (le choix reste à la personne). */
object Batterie {
    fun exemptee(context: Context): Boolean =
        runCatching { context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(true)

    @SuppressLint("BatteryLife")
    fun demander(context: Context) {
        val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
        if (runCatching { context.startActivity(i) }.isFailure) runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
    }
}
