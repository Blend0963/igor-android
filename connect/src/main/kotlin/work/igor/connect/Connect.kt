// Igor Connect (AGPL-3.0, voir LICENSE) : les pièces de l'application, une seule fois par processus.
package work.igor.connect

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * Le dépôt, le journal, l'appairage et le pilote, partagés par le service (qu'Igor lie) et l'écran « Essai ». Tant
 * qu'une montre est appairée, Connect se tient au premier plan (ConnectService) pour garder la liaison.
 */
class Connect private constructor(context: Context) {
    private val app = context.applicationContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val journal = Journal(File(app.filesDir, "journal.txt"), System::currentTimeMillis)
    val depot = Depot(File(app.filesDir, "depot"), System::currentTimeMillis)
    val appairage = Appairage(app, journal)
    val lien = LienAndroid(app, appairage, journal)
    val pilote = Pilote(depot, lien, journal, System::currentTimeMillis, scope)

    init {
        // L'ordre Appairer d'Igor : l'écran de Connect montre le choix d'Android (il faut une activité pour cela).
        lien.surAppairer = {
            runCatching {
                app.startActivity(Intent(app, EssaiActivity::class.java)
                    .setAction(EssaiActivity.ACTION_APPAIRER)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        pilote.demarrer()
        SecoursSynchro.planifier(app)
        scope.launch { appairage.appairee.collect { if (it) ConnectService.tenir(app, journal) } }
    }

    companion object {
        @Volatile private var instance: Connect? = null

        fun de(context: Context): Connect = instance ?: synchronized(this) {
            instance ?: Connect(context).also { instance = it }
        }
    }
}
