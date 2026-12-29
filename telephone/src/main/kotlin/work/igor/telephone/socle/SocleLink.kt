package work.igor.telephone.socle

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.LinkStatus
import work.igor.commun.explorer.DetecteurSocle
import work.igor.commun.explorer.Enregistreur
import work.igor.commun.explorer.EvenementSocle
import work.igor.commun.explorer.PoseSocle
import work.igor.commun.explorer.FileTrajets
import work.igor.commun.explorer.PointTrajet
import work.igor.commun.explorer.Socle
import work.igor.commun.explorer.SocleTrajets
import work.igor.commun.explorer.TrajetEnCoursInfo
import work.igor.commun.explorer.TrajetFerme
import work.igor.telephone.ConnectionListener
import work.igor.telephone.ConnectionService
import work.igor.telephone.MainActivity
import work.igor.telephone.Store
import work.igor.commun.DeviceRules
import work.igor.commun.voiture.LienVoiture
import work.igor.telephone.voiture.TrajetsTelephone
import work.igor.telephone.Notices
import work.igor.telephone.R
import work.igor.telephone.Site
import work.igor.telephone.actions.Abilities
import work.igor.telephone.actions.Abilities.carAddress
import work.igor.telephone.actions.CarLink
import work.igor.telephone.position.LocationAccess
import java.io.File
import java.lang.ref.WeakReference

/**
 * Le trajet en voiture (conception « socle et mode trajet », § 4 ; croquis 64 ; croquis 153), sur la connexion permanente :
 * le téléphone dans la voiture = connecté à son Bluetooth (l'appareil choisi pour le déclencheur « voiture »), qu'il
 * charge ou non ; réglage « Enregistrer mes trajets en voiture » allumé (par défaut), sur un téléphone seulement.
 * Le socle (le chargeur sans fil pendant que le Bluetooth tient) ne fait que basculer l'écran vers Explorer en mode trajet
 * ([PoseSocle]). Sans le socle, la carte ne s'ouvre jamais d'elle-même : la notification « Afficher le GPS » la propose.
 *
 * - le trajet s'enregistre : une position par seconde en roulant, 5 m d'écart au moins (Enregistreur, commun),
 *   écrite au fil de l'eau dans un fichier (FileTrajets) ; simplifiée à la fermeture ;
 * - la notification permanente « Trajet en cours · 12 km · 18 min » ; la toucher ouvre Explorer en mode trajet ;
 *   posé sur le socle (et là seulement), Explorer s'ouvre de lui-même si « Afficher par-dessus les autres applications » est accordé ;
 * - fermé après 3 min sans Bluetooth (repris s'il revient avant) ou par « Terminer » ;
 * - envoyé à Igor (POST trips d'igor-geo), gardé jusqu'au « reçu », 30 jours au plus.
 * La logique est dans commun (Socle.kt) et y est essayée ; ici, seulement Android. Fil principal.
 */
@SuppressLint("StaticFieldLeak")
object SocleLink : ConnectionListener {
    private var service: WeakReference<Context>? = null
    private var app: Context? = null
    private var scope: CoroutineScope? = null
    private var file: FileTrajets? = null
    private val detecteur = DetecteurSocle()
    private val pose = PoseSocle()
    private var enregistreur: Enregistreur? = null
    private var ecoute = false
    /** Le flux du site est ouvert ; le dernier envoi a manqué le réseau. « hors ligne » : l'un ou l'autre. */
    private var lien = true
    private var envoiManque = false
    private val horsLigne get() = !lien || envoiManque
    private var envoi: Job? = null
    /** Sur le chargeur sans fil. */
    private var surSocle = false
    /** Connecté au Bluetooth de la voiture. */
    private var voiture = false
    private val lienVoiture = LienVoiture()

    /** Un trajet s'enregistre : le service demande aussi le type « location » (Android 14 et plus). */
    @Volatile var enregistre = false
        private set

    fun voulu(c: Context): Boolean = Abilities.phone(c) && Abilities.dockTrips(c) && c.carAddress != null

    override fun onStarted(service: Context) {
        this.service = WeakReference(service)
        app = service.applicationContext
        refresh()
    }

    override fun onStopped(service: Context) {
        arrete(fermer = true)
        this.service = null
    }

    override fun onStatus(status: LinkStatus) {
        val avant = horsLigne
        lien = status == LinkStatus.Connected
        if (avant != horsLigne) { publie(); notifie() }
        // Le réseau revient : ce qui attend part.
        if (status == LinkStatus.Connected) envoie()
    }

    /** Les réglages relus (l'écran des capacités l'appelle) ; rien si la connexion ne tourne pas. */
    fun refresh() {
        val c = app ?: return
        if (voulu(c)) demarre(c) else arrete(fermer = true)
    }

    private fun demarre(c: Context) {
        if (scope != null) return
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = s
        val f = FileTrajets(File(c.filesDir, "trajets"))
        file = f
        canal(c)
        SocleTrajets.enAttente = { f.enAttente() }
        SocleTrajets.termine = { s.launch { evenement(detecteur.termine(System.currentTimeMillis())) } }
        val filtre = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED); addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        // EXPORTED voulu : ces quatre actions sont des diffusions protégées (seul le système peut les envoyer, une autre
        // application ne peut pas les imiter). NOT_EXPORTED les perdrait : sous Android 13, ContextCompat le remplace par
        // une permission de signature que le Bluetooth (uid 1002) n'a pas, et les autoradios sont en Android 10 ou 11.
        ContextCompat.registerReceiver(c, recepteur, filtre, ContextCompat.RECEIVER_EXPORTED)
        branchement(c)
        voiture = lienVoiture.commence(CarLink.lecture(c))
        // Un trajet resté ouvert (l'application tuée en route) : repris s'il est encore sur le socle, sinon fermé.
        f.enCours()?.let { e ->
            if (dansLaVoiture() && System.currentTimeMillis() - (e.points.lastOrNull()?.t ?: e.debut) < DetecteurSocle.GRACE_MS) {
                detecteur.etat(true, e.debut)
                ouvre(c, e.debut, e.points)
            } else s.launch(Dispatchers.IO) { f.ferme(e.points.lastOrNull()?.t ?: e.debut) }
        }
        change()
        s.launch {
            while (isActive) {
                delay(10_000)
                // Le chargeur sans fil n'a pas d'annonce à lui : relu ici (et au branchement). Le Bluetooth aussi : une annonce
                // manquée ou en retard fermait le trajet, et l'écran déporté avec lui.
                val avant = voiture; voiture = lienVoiture.relit(CarLink.lecture(c))
                if (branchement(c) || voiture != avant) change()
                evenement(detecteur.tic(System.currentTimeMillis())); notifie()
            }
        }
        s.launch { while (isActive) { envoie(); delay(if (enregistre) 120_000 else 15 * 60_000L); withContext(Dispatchers.IO) { f.purge() } } }
    }

    private fun arrete(fermer: Boolean) {
        val c = app
        if (fermer && detecteur.enTrajet) evenement(detecteur.termine(System.currentTimeMillis()))
        scope?.cancel(); scope = null
        c?.let { runCatching { it.unregisterReceiver(recepteur) } }
        coupePosition()
        SocleTrajets.termine = null
        SocleTrajets.enCours.value = null
    }

    private val recepteur = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_POWER_CONNECTED -> branchement(c)
                Intent.ACTION_POWER_DISCONNECTED -> surSocle = false
                BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    @Suppress("DEPRECATION") val d = i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                    val voulu = c.carAddress
                    if (d == null || voulu == null || !d.address.equals(voulu, ignoreCase = true)) return
                    voiture = lienVoiture.annonce(i.action == BluetoothDevice.ACTION_ACL_CONNECTED, CarLink.lecture(c))
                }
                else -> return
            }
            change()
        }
    }

    private fun change() {
        val c = app ?: return
        evenement(detecteur.etat(dansLaVoiture(), System.currentTimeMillis()))
        // Le moteur coupé (Bluetooth perdu) ou revenu : « Fin de trajet » paraît ou part (croquis 154).
        notifie()
        // Croquis 153 : le socle ne fait que montrer la carte, une fois par pose.
        if (pose.etat(surSocle, dansLaVoiture())) ouvreExplorer(c)
        if (!dansLaVoiture()) retireCarte(c)
    }

    private fun dansLaVoiture() = Socle.dansLaVoiture(voiture)

    private fun evenement(e: EvenementSocle?) {
        val c = app ?: return
        val f = file ?: return
        when (e) {
            null -> {}
            is EvenementSocle.Commence -> {
                val id = TrajetFerme.nouvelId(e.t)
                f.ouvre(id, e.t)
                ouvre(c, e.t, emptyList())
                // Sur le socle, la carte s'ouvre ; sinon elle est proposée, une fois par trajet.
                if (!surSocle) proposeCarte(c)
            }
            is EvenementSocle.Reprend -> notifie()
            is EvenementSocle.Termine -> {
                coupePosition()
                enregistreur = null
                enregistre = false
                (service?.get() as? ConnectionService)?.refreshForeground()
                SocleTrajets.enCours.value = null
                c.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
                // Hors de la portée du socle (qui peut s'arrêter à l'instant) : la fermeture va jusqu'au bout.
                CoroutineScope(Dispatchers.IO).launch { f.ferme(e.fin); withContext(Dispatchers.Main) { envoie() } }
            }
        }
    }

    private fun ouvre(c: Context, debut: Long, deja: List<PointTrajet>) {
        enregistreur = Enregistreur(debut, deja)
        enregistre = true
        (service?.get() as? ConnectionService)?.refreshForeground()
        publie()
        ecoutePosition(c)
        notifie()
    }

    // --- la position, une par seconde ---
    private val auditeur = object : LocationListener {
        override fun onLocationChanged(l: Location) {
            val e = enregistreur ?: return
            val p = PointTrajet(l.time.takeIf { it > 0 } ?: System.currentTimeMillis(), l.latitude, l.longitude,
                if (l.hasSpeed()) l.speed.toDouble() else null, if (l.hasAccuracy()) l.accuracy.toDouble() else null)
            if (e.ajoute(p)) { file?.ajoute(p); publie() }
        }
        @Deprecated("Android < 10") override fun onStatusChanged(p: String?, s: Int, b: Bundle?) {}
        override fun onProviderEnabled(p: String) {}
        override fun onProviderDisabled(p: String) {}
    }

    @SuppressLint("MissingPermission")
    private fun ecoutePosition(c: Context) {
        if (ecoute || !LocationAccess.any(c)) return
        val lm = c.getSystemService(LocationManager::class.java) ?: return
        val fournisseur = if (LocationAccess.fine(c) && lm.allProviders.contains(LocationManager.GPS_PROVIDER)) LocationManager.GPS_PROVIDER
            else LocationManager.NETWORK_PROVIDER
        ecoute = runCatching { lm.requestLocationUpdates(fournisseur, 1_000L, 0f, auditeur, Looper.getMainLooper()) }.isSuccess
    }

    private fun coupePosition() {
        if (!ecoute) return
        app?.getSystemService(LocationManager::class.java)?.let { runCatching { it.removeUpdates(auditeur) } }
        ecoute = false
    }

    /** Pour Explorer (mode trajet) : la trace, la distance, « hors ligne ». */
    private fun publie() {
        val e = enregistreur ?: return
        val pts = e.points
        val pas = maxOf(1, pts.size / 1500)
        val trace = pts.filterIndexed { i, _ -> i % pas == 0 || i == pts.lastIndex }.map { it.point }
        SocleTrajets.enCours.value = TrajetEnCoursInfo(e.debut, e.distanceM, trace, horsLigne)
    }

    // --- la notification « Trajet en cours » ---
    private fun canal(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CANAL, "Trajet en cours", NotificationManager.IMPORTANCE_LOW).apply { description = "Le trajet enregistré en voiture (Bluetooth de la voiture)." })
    }

    private fun notifie() {
        val c = app ?: return
        val e = enregistreur ?: return
        if (!enregistre) return
        val texte = Socle.notification(e.distanceM, System.currentTimeMillis() - e.debut)
        val b = NotificationCompat.Builder(c, CANAL)
            .setSmallIcon(R.drawable.ic_igor)
            .setContentTitle(texte)
            .setContentText(if (horsLigne) "Hors ligne : il partira vers Igor au retour du réseau." else "Touchez pour voir la carte.")
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(PendingIntent.getActivity(c, 7, versExplorer(c), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        // Le moteur coupé (Bluetooth de la voiture perdu) : « Fin de trajet » ferme le trajet et montre ses chiffres (croquis 154).
        // Un téléphone seulement (le carnet des trajets est le sien).
        if (detecteur.horsVoiture && DeviceRules.phoneActions(runCatching { Store(c).role }.getOrNull())) {
            val fin = Intent(c, MainActivity::class.java).putExtra(TrajetsTelephone.EXTRA, "fin")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            b.addAction(0, "Fin de trajet", PendingIntent.getActivity(c, 4706, fin, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
        val n = b.build()
        runCatching { c.getSystemService(NotificationManager::class.java).notify(NOTIF_ID, n) }
    }

    /** Explorer en mode trajet, ou l'application si Explorer n'est pas dans l'APK. */
    private fun versExplorer(c: Context): Intent =
        if (work.igor.telephone.Explorer.present(c)) Intent().setComponent(ComponentName(c.packageName, EXPLORER)).putExtra(EXTRA_MODE, MODE_TRAJET)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        else Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Posé sur le socle, « Afficher par-dessus les autres applications » accordé : Explorer s'ouvre seul ; sinon, la notification suffit. */
    private fun ouvreExplorer(c: Context) {
        if (!work.igor.telephone.Explorer.present(c)) return
        if (Settings.canDrawOverlays(c) && runCatching { c.startActivity(versExplorer(c)) }.isSuccess) retireCarte(c) else proposeCarte(c)
    }

    /**
     * Le guidage reprend tout seul de retour dans la voiture : sur le socle, la carte s'ouvre ; ailleurs, elle est seulement
     * proposée. Appelé d'un autre fil que le principal.
     */
    fun montreCarte(c: Context) {
        val app = c.applicationContext
        android.os.Handler(Looper.getMainLooper()).post { if (MonteeLink.sansFil(app)) ouvreExplorer(app) else proposeCarte(app) }
    }

    /** « Afficher le GPS » : la toucher ouvre la carte ; elle part avec le Bluetooth de la voiture, ou la carte ouverte par le socle. */
    private fun proposeCarte(c: Context) {
        if (!work.igor.telephone.Explorer.present(c)) return
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANAL_CARTE, "Afficher le GPS en voiture", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "À la connexion au Bluetooth de la voiture, quand le téléphone n'est pas sur le socle."
            setSound(null, null) // un bandeau, sans son
        })
        val n = NotificationCompat.Builder(c, CANAL_CARTE)
            .setSmallIcon(R.drawable.ic_igor)
            .setContentTitle(Socle.CARTE_TITRE)
            .setContentText(Socle.CARTE_TEXTE)
            .setStyle(NotificationCompat.BigTextStyle().bigText(Socle.CARTE_TEXTE))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setAutoCancel(true).setOnlyAlertOnce(true)
            .setContentIntent(PendingIntent.getActivity(c, Notices.CARTE_VOITURE_ID, versExplorer(c), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .build()
        runCatching { nm.notify(Notices.CARTE_VOITURE_ID, n) }
    }

    private fun retireCarte(c: Context) { runCatching { c.getSystemService(NotificationManager::class.java).cancel(Notices.CARTE_VOITURE_ID) } }

    // --- l'envoi à Igor ---
    private fun envoie() {
        val s = scope ?: return
        val f = file ?: return
        val c = app ?: return
        if (envoi?.isActive == true) return
        envoi = s.launch {
            val bilan = withContext(Dispatchers.IO) {
                if (f.enAttente().isEmpty()) return@withContext null
                val client = Site.client(c) ?: return@withContext null
                val b = f.envoie { corps -> client.geo().post("trips", corps) }
                Site.keep(c, client)
                b
            } ?: return@launch
            if (bilan.horsLigne != envoiManque) { envoiManque = bilan.horsLigne; publie(); notifie() }
        }
    }

    /** Le chargeur sans fil relu ; vrai s'il a changé. */
    private fun branchement(c: Context): Boolean {
        val avant = surSocle
        surSocle = MonteeLink.sansFil(c)
        return avant != surSocle
    }

    private const val CANAL = "trajet"
    private const val CANAL_CARTE = "carte-voiture"
    private const val NOTIF_ID = Notices.SOCLE_ID
    private const val EXPLORER = "work.igor.explorer.ExplorerActivity"
    /** Les mêmes que work.igor.explorer.ecrans.ui.HoteTrajets (le module telephone ne dépend pas d'Explorer). */
    const val EXTRA_MODE = "work.igor.explorer.MODE"
    const val MODE_TRAJET = "trajet"
}
