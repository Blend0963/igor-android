package work.igor.voiture.android

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/**
 * Le filet de démarrage, pour les autoradios qui ne livrent pas les annonces de démarrage aux applications (ou très
 * tard) : une tâche périodique gardée par Android survit aux redémarrages et relance la lecture si elle ne tourne pas.
 */
object Filet {
    private const val TACHE = 4071
    private const val PERIODE_MS = 15 * 60_000L  // le minimum du planificateur

    fun pose(c: Context) {
        if (!Demarrage.filet(ReglagesVoiture(c).reglages.autoradio)) return
        val planificateur = c.getSystemService(JobScheduler::class.java) ?: return
        runCatching {
            if (planificateur.getPendingJob(TACHE) != null) return
            planificateur.schedule(
                JobInfo.Builder(TACHE, ComponentName(c, AutoStartJobService::class.java)).setPeriodic(PERIODE_MS).setPersisted(true).build(),
            )
        }
    }

    fun retire(c: Context) {
        runCatching { c.getSystemService(JobScheduler::class.java)?.cancel(TACHE) }
    }
}

class AutoStartJobService : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        if (ReglagesVoiture(this).reglages.autoradio) Voiture.lance(applicationContext, Cause.Filet) else Filet.retire(this)
        return false
    }

    override fun onStopJob(params: JobParameters?): Boolean = false
}
