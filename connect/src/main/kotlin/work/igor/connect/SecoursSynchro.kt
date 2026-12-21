// Igor Connect (AGPL-3.0, voir LICENSE) : le secours de la synchronisation (croquis 145, tâche 7).
package work.igor.connect

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import work.igor.connect.contrat.Synchroniser

/**
 * Une tâche d'Android, persistante (elle survit au redémarrage), toutes les 15 min : si la montre est appairée, Connect
 * se remet au premier plan ; si la dernière synchronisation date de plus de synchroMin + 5 min, une synchronisation
 * est demandée au pilote. Le filet sous la boucle du pilote, quand Android a arrêté Connect pour économiser.
 */
class SecoursSynchro : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        runCatching {
            val c = Connect.de(this)
            if (c.appairage.appairee.value) {
                ConnectService.tenir(this, c.journal)
                if (doitSynchroniser(System.currentTimeMillis(), c.depot.derniereSynchro, c.depot.synchroMin)) c.pilote.recevoir(Synchroniser)
            }
        }
        return false
    }

    override fun onStopJob(params: JobParameters?): Boolean = false

    companion object {
        private const val ID = 4511
        private const val PERIODE_MS = 15 * 60_000L

        /** Vrai si la dernière synchronisation date de plus de [synchroMin] + 5 minutes (ou jamais, ou dans le futur). */
        fun doitSynchroniser(maintenant: Long, derniere: Long?, synchroMin: Int): Boolean =
            derniere == null || derniere > maintenant || maintenant - derniere > (synchroMin + 5) * 60_000L

        /** Planifie la tâche (une seule : la replanifier ne change rien). */
        fun planifier(context: Context) {
            runCatching {
                val js = context.getSystemService(JobScheduler::class.java) ?: return
                if (js.getPendingJob(ID) != null) return
                js.schedule(JobInfo.Builder(ID, ComponentName(context, SecoursSynchro::class.java))
                    .setPeriodic(PERIODE_MS)
                    .setPersisted(true)
                    .build())
            }
        }
    }
}
