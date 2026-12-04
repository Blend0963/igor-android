package work.igor.voiture.android

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/**
 * L'économie de batterie d'Android (et les « limites » des autoradios) peut arrêter la lecture en arrière-plan :
 * l'application demande à en être dispensée. Porté de `BatteryOptimization` (ancienne application OBD).
 */
object Veille {
    private const val DEMANDE = "voiture.veille-demandee"

    fun dispensee(c: Context): Boolean = c.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(c.packageName) == true

    /** Montre la fenêtre du système « laisser tourner en arrière-plan », sinon la liste des réglages. */
    @SuppressLint("BatteryLife")  // une application installée à la main, faite pour tourner en arrière-plan
    fun demande(c: Context) {
        val directe = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).setData(Uri.parse("package:${c.packageName}"))
        val liste = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        for (i in listOf(directe, liste)) {
            try {
                c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: ActivityNotFoundException) {
                // Certains autoradios ont retiré ces écrans : on essaie le suivant
            } catch (_: SecurityException) {
            }
        }
    }

    /** Une seule fois, sur l'autoradio ; ensuite seulement depuis les réglages, pour ne pas insister après un refus. */
    fun demandeUneFois(c: Context) {
        val m = ReglagesVoiture(c)
        if (!m.reglages.autoradio || dispensee(c) || m.lit(DEMANDE) != null) return
        m.ecrit(DEMANDE, "1")
        demande(c)
    }
}
