package work.igor.voiture.android

import android.app.Activity
import android.app.Service
import android.app.job.JobParameters
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.IBinder

/*
 * PROVISOIRE (socle A0) : les cinq composants que le manifeste nomme, inertes, pour qu'une application construite avant
 * le lot A3 ne tombe pas quand Android les appelle (au démarrage de l'appareil, par exemple). Le lot A3 possède ce
 * dossier : il supprime ce fichier et écrit les vrais (ServiceVoiture, DemarrageReceiver, OrdreReceiver, OrdreActivity,
 * AutoStartJobService), chacun dans son fichier.
 */

class ServiceVoiture : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int { stopSelf(startId); return START_NOT_STICKY }
}

class AutoStartJobService : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean = false
    override fun onStopJob(params: JobParameters?): Boolean = false
}

class DemarrageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {}
}

class OrdreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {}
}

class OrdreActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); finish() }
}
