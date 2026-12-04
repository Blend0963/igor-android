package work.igor.voiture.android

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Les démarrages de l'appareil (dont le « démarrage rapide » des autoradios) et la mise à jour de l'application. */
class DemarrageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val cause = Demarrage.annonce(intent.action) ?: return
        val c = context.applicationContext
        // Les réglages de la voiture sont lisibles avant le déverrouillage : rien à attendre
        Filet.pose(c)
        Voiture.lance(c, cause)
    }
}
