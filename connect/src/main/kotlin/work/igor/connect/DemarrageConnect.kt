// Igor Connect (AGPL-3.0, voir LICENSE) : au démarrage du téléphone et après une mise à jour (croquis 145, tâche 7).
package work.igor.connect

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Le téléphone redémarre, ou Connect vient d'être mise à jour : Connect se reprend seule (le pilote démarre, le service
 * revient au premier plan si une montre est appairée) et le secours de la synchronisation est planifié. Rien d'autre.
 */
class DemarrageConnect : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        runCatching { Connect.de(context) }
        SecoursSynchro.planifier(context)
    }
}
