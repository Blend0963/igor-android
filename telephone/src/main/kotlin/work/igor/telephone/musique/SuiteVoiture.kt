package work.igor.telephone.musique

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import work.igor.telephone.Notices
import work.igor.telephone.R
import work.igor.telephone.actions.CarLink
import work.igor.telephone.socle.MonteeLink
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.GenreEnceinte
import work.igor.voiture.musique.GesteArrivee
import work.igor.voiture.musique.PassageVoiture
import work.igor.voiture.musique.ReponseMusique
import work.igor.voiture.musique.VuePartout
import work.igor.voiture.musique.aDire

/**
 * Le téléphone entre dans la voiture (son Bluetooth, ou le socle voiture démarrée) et de la musique joue ailleurs : la
 * notification « Voiture à proximité », ou le déplacement tout seul, selon le réglage. Les décisions sont dans
 * [PassageVoiture] ; le site est lu seulement pendant ce moment-là. Fil principal.
 */
@SuppressLint("StaticFieldLeak")
object SuiteVoiture {
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val passage = PassageVoiture()
    private lateinit var app: Context
    private var suivi: Job? = null
    private var geste: Job? = null

    fun branche(ctx: Context) {
        app = ctx.applicationContext
        portee.launch {
            combine(CarLink.connected, MonteeLink.enVoiture) { a, b -> a || b }.distinctUntilChanged().collect { dedans ->
                val suivre = passage.voiture(dedans, maintenant())
                suivi?.cancel()
                if (!dedans) applique(passage.lu(null, false, maintenant()))
                else if (suivre) suivi = portee.launch { suit() }
            }
        }
    }

    private suspend fun suit() {
        while (passage.suit(maintenant()) && EnceinteTelephone.possible) {
            applique(passage.lu(lit(), EnceinteTelephone.enMain, maintenant()))
            delay(TOUR_MS)
        }
    }

    private suspend fun lit(): VuePartout? = (EnceinteTelephone.partout.vue() as? ReponseMusique.Ok)?.valeur

    private suspend fun applique(g: GesteArrivee) {
        when (g) {
            is GesteArrivee.Propose -> notifie("Continuer sur l'autoradio", bouton = true)
            is GesteArrivee.Prend -> deplace()
            GesteArrivee.Retire -> efface()
            GesteArrivee.Attend -> Unit
        }
    }

    /** « Continuer » de la notification. */
    internal fun continuer() {
        if (!::app.isInitialized || geste?.isActive == true) return
        passage.repondu()
        notifie("Déplacement en cours", bouton = false)
        geste = portee.launch { deplace() }
    }

    private suspend fun deplace() {
        // Relu juste avant : l'autoradio a pu la prendre entre-temps, elle ne se déplace pas deux fois.
        val v = lit()
        if (v?.joue?.let { it.genre == GenreEnceinte.Voiture && it.etat == EtatLecture.Lecture } == true) { efface(); return }
        when (val r = EnceinteTelephone.partout.deplace(GenreEnceinte.Voiture.mot, v?.joue?.takeIf { it.genre != GenreEnceinte.Voiture }?.cle, lecture = true)) {
            is ReponseMusique.Refus -> r.aDire?.let { notifie(it, bouton = false) } ?: efface()
            is ReponseMusique.Ok -> efface()
        }
    }

    private fun maintenant() = SystemClock.elapsedRealtime()

    private fun notifie(texte: String, bouton: Boolean) {
        val nm = app.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CANAL, "Musique en voiture", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "En arrivant à la voiture, continuer la musique sur l'autoradio."
            setSound(null, null)
        })
        val b = NotificationCompat.Builder(app, CANAL)
            .setSmallIcon(R.drawable.ic_igor).setContentTitle("Voiture à proximité").setContentText(texte)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setLocalOnly(true).setContentIntent(MusiqueActivity.ouvre(app)).setAutoCancel(true).setOnlyAlertOnce(true).setTimeoutAfter(if (bouton) PassageVoiture.MONTREE_MS else 20_000L)
        if (bouton) {
            val i = PendingIntent.getBroadcast(app, 26, Intent(app, GestesMusique::class.java).setAction(GestesMusique.CONTINUER), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            b.setContentIntent(i).addAction(0, "Continuer", i)
        }
        runCatching { nm.notify(Notices.MUSIQUE_VOITURE_ID, b.build()) }
    }

    private fun efface() { runCatching { app.getSystemService(NotificationManager::class.java)?.cancel(Notices.MUSIQUE_VOITURE_ID) } }

    private const val CANAL = "musique-voiture"
    private const val TOUR_MS = 5_000L
}
