package work.igor.telephone.voiture

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import work.igor.commun.explorer.GarePeage
import work.igor.commun.explorer.Maisons
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.LectureGuidage
import work.igor.commun.explorer.guidage.SourceGuidage
import work.igor.commun.explorer.guidage.SuiviGuidage
import work.igor.commun.voiture.FinTrajet
import work.igor.commun.voiture.LienVoiture
import work.igor.commun.voiture.PleinPropose
import work.igor.telephone.ConnectionListener
import work.igor.telephone.ConnectionService
import work.igor.telephone.House
import work.igor.telephone.Site
import work.igor.telephone.actions.Abilities
import work.igor.telephone.actions.Abilities.carAddress
import work.igor.telephone.actions.CarLink
import work.igor.telephone.position.LocationAccess
import java.lang.ref.WeakReference

/**
 * La fin de trajet décidée par le téléphone (croquis 147, B), sur la connexion permanente : dans la voiture (connecté
 * à son Bluetooth, l'appareil choisi pour le déclencheur « voiture »), le téléphone suit le trajet, guidé ou non ; à
 * la sortie, [FinTrajet] (commun, essayé sans Android) décide : enregistré, « Trajet terminé ? », en pause…
 * Ici seulement Android : le Bluetooth, le GPS (dans la voiture et 3 min après), la station la plus proche (igor-geo
 * `car_fuel`), la maison (`zone.home`), les notifications ([TrajetsTelephone]).
 *
 * Un téléphone seulement, avec une voiture choisie. La part finie part au carnet des trajets de la
 * personne (jamais Home Assistant, le mur ni la mémoire) ; sur voie rapide, le chemin roulé, sans son premier kilomètre,
 * passe par igor-geo vers HERE pour le prix des péages. Le trajet en cours n'est
 * pas gardé si Android arrête l'application (le service au premier plan l'évite d'ordinaire).
 */
@SuppressLint("StaticFieldLeak")
object FinTrajetLink : ConnectionListener, SuiviGuidage {
    private var app: Context? = null
    private var service: WeakReference<Context>? = null
    private var scope: CoroutineScope? = null
    private var fin: FinTrajet? = null
    private var ecoute = false
    /** La maison (`zone.home`), pour la fin de trajet et le nom « Maison ». */
    @Volatile var maison: PointGeo? = null
        private set
    private var maisonA = 0L

    /** Le GPS sert (le service demande alors le type « location », Android 14 et plus). */
    @Volatile var enregistre = false
        private set

    fun voulu(c: Context): Boolean = Abilities.phone(c) && c.carAddress != null

    override fun onStarted(service: Context) {
        this.service = WeakReference(service)
        app = service.applicationContext
        refresh()
    }

    override fun onStopped(service: Context) {
        arrete()
        this.service = null
    }

    /** Les réglages relus (la voiture choisie) ; rien si la connexion ne tourne pas. */
    fun refresh() {
        val c = app ?: return
        if (voulu(c)) demarre(c) else arrete()
    }

    @Synchronized private fun demarre(c: Context) {
        if (scope != null) return
        val s = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = s
        fin = FinTrajet { maison }
        SourceGuidage.suivi = this
        val filtre = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED); addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        // EXPORTED voulu, comme pour le socle : des diffusions protégées (le système seul les envoie) ; NOT_EXPORTED les
        // perdrait sous Android 13 (permission de signature que le Bluetooth n'a pas).
        ContextCompat.registerReceiver(c, recepteur, filtre, ContextCompat.RECEIVER_EXPORTED)
        val lien = LienVoiture(); this.lien = lien
        if (lien.commence(CarLink.lecture(c))) fais { it.voiture(true, maintenant()) }
        s.launch {
            while (isActive) {
                val avant = lien.dans; val dans = lien.relit(CarLink.lecture(c))
                if (dans != avant) fais { it.voiture(dans, maintenant()) }
                fais { it.tic(maintenant()) }
                cherche(c)
                launch(Dispatchers.IO) { peages(c) }
                launch(Dispatchers.IO) { runCatching { PleinStation.veille(c) } }
                delay(10_000)
            }
        }
        s.launch(Dispatchers.IO) { while (isActive) { litMaison(c); delay(MAISON_MS) } }
    }

    @Synchronized private fun arrete() {
        if (SourceGuidage.suivi === this) SourceGuidage.suivi = null
        scope?.cancel(); scope = null
        app?.let { c -> runCatching { c.unregisterReceiver(recepteur) } }
        fin = null
        gps(false)
    }

    private fun maintenant() = System.currentTimeMillis()

    /** Un pas de la décision, sous le verrou ; sa suite part aux notifications, le GPS suit. */
    private fun fais(pas: (FinTrajet) -> FinTrajet.Suite?) {
        val c = app ?: return
        val s = synchronized(this) { val f = fin ?: return; pas(f) }
        s?.let { TrajetsTelephone.suite(c, it) }
        ContextCompat.getMainExecutor(c).execute { gps(synchronized(this) { fin?.ecoute(maintenant()) == true }) }
    }

    private var lien = LienVoiture()

    private val recepteur = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            @Suppress("DEPRECATION") val d = i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
            val voulu = c.carAddress
            if (d == null || voulu == null || !d.address.equals(voulu, ignoreCase = true)) return
            val dans = lien.annonce(i.action == BluetoothDevice.ACTION_ACL_CONNECTED, CarLink.lecture(c))
            fais { it.voiture(dans, maintenant()) }
        }
    }

    // --- les gestes de la notification ---
    fun terminer() = fais { it.terminer(maintenant()) }

    /**
     * « Fin de trajet » (la notification « Trajet en cours », le moteur coupé) ou « Terminer » (croquis 154) : le trajet
     * est fini partout. Le trajet du Bluetooth se ferme, la part du téléphone part au carnet, le guidage d'Explorer
     * s'arrête et l'itinéraire gardé est oublié (il ne reviendra pas en remontant dans la voiture).
     */
    fun finDeTrajet(c: Context) {
        runCatching { work.igor.commun.explorer.SocleTrajets.termine?.invoke() }
        terminer()
        runCatching {
            c.getSharedPreferences(work.igor.commun.guidage.ItineraireGarde.PREFS, Context.MODE_PRIVATE).edit()
                .putString(work.igor.commun.guidage.ItineraireGarde.CLE, "").apply()
        }
        runCatching { SourceGuidage.arreteGuidage?.invoke() }
    }
    fun jeRepars() = fais { it.jeRepars(maintenant()) }
    fun reprendre() = fais { it.reprendre(); null }

    // --- le guidage d'Explorer (SuiviGuidage) ---
    override fun guidage(destination: String?, peagesEur: Double?, gares: List<GarePeage>): Boolean {
        var tient = false
        fais { f -> f.guidage(destination, peagesEur, gares, maintenant()).also { tient = it.tient }.suite }
        return tient
    }

    override fun arrivee() = fais { it.arrivee(); null }

    override fun fini(arrive: Boolean) = fais { it.guidageFini(arrive, maintenant()) }

    // --- la position ---
    private val auditeur = object : LocationListener {
        override fun onLocationChanged(l: Location) {
            if (l.hasAccuracy() && l.accuracy > PRECISION_MAX_M) return
            val t = l.time.takeIf { it > 0 } ?: maintenant()
            fais { it.position(PointGeo(l.latitude, l.longitude), if (l.hasSpeed()) l.speed.toDouble() else null, t) }
        }
        @Deprecated("Android < 10") override fun onStatusChanged(p: String?, s: Int, b: Bundle?) {}
        override fun onProviderEnabled(p: String) {}
        override fun onProviderDisabled(p: String) {}
    }

    /** Le GPS allumé ou coupé (fil principal). */
    @SuppressLint("MissingPermission")
    private fun gps(voulu: Boolean) {
        val c = app ?: return
        val lm = c.getSystemService(LocationManager::class.java) ?: return
        if (voulu && !ecoute && LocationAccess.fine(c) && lm.allProviders.contains(LocationManager.GPS_PROVIDER)) {
            ecoute = runCatching { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 0f, auditeur, Looper.getMainLooper()) }.isSuccess
        } else if (!voulu && ecoute) {
            runCatching { lm.removeUpdates(auditeur) }
            ecoute = false
        }
        if (enregistre != ecoute) {
            enregistre = ecoute
            (service?.get() as? ConnectionService)?.refreshForeground()
        }
    }

    // --- les péages (croquis 244) ---
    private val tourPeages = kotlinx.coroutines.sync.Mutex()
    private var coutDonne: Pair<Long, List<work.igor.commun.voiture.Peage>>? = null
    private var coutA = 0L
    private val essaiCout = work.igor.commun.voiture.Reessai()

    /** Le prix du chemin roulé, demandé à igor-geo quand il le faut ; puis le coût du trajet, donné au site pour l'autoradio. */
    private suspend fun peages(c: Context) {
        if (!tourPeages.tryLock()) return
        try {
            val t = maintenant()
            val (suivi, d) = synchronized(this) { fin?.suiviPeages?.let { it to it.demande(t) } } ?: return
            if (d != null) {
                val r = runCatching { Site.client(c)?.geo() }.getOrNull()?.let { work.igor.commun.voiture.Peages.demande(it, d.points) }
                synchronized(this) { suivi.recoit(d, r) }
            }
            val cout = synchronized(this) { fin?.cout } ?: return
            if (t - coutA < (if (cout == coutDonne) COUT_MS else ESSAI_MS) || !essaiCout.prete(t)) return
            // La voiture quittée : l'autoradio ne montre plus rien, seul un changement part encore.
            if (cout == coutDonne && synchronized(this) { fin?.dansLaVoiture } != true) return
            coutA = t
            val porte = runCatching { Site.client(c)?.porte() }.getOrNull() ?: return
            val r = work.igor.commun.voiture.ClientDepenses(porte).donne(cout.first, cout.second)
            if (r == 200) { coutDonne = cout; essaiCout.reussi() } else essaiCout.echec(t, r)
        } finally { tourPeages.unlock() }
    }

    /** Une somme payée au badge, pour le trajet en cours. */
    fun paye(p: work.igor.commun.voiture.PaiementAuBadge) = synchronized(this) { fin?.takeIf { it.enTrajet }?.suiviPeages?.paye(p.eur, p.a); Unit }

    // --- la station-service et la maison ---
    /** La voiture quittée : une station connue à 50 m ? (igor-geo `car_fuel`, 1 km autour). Sans réponse : rien. */
    private fun cherche(c: Context) {
        val ou = synchronized(this) { fin?.stationACherche() } ?: return
        scope?.launch(Dispatchers.IO) {
            suspend fun lit() = runCatching {
                val geo = Site.client(c)?.geo() ?: return@runCatching null
                LectureGuidage.stationsPrix(geo.appel("car_fuel", buildJsonObject { put("latitude", ou.lat); put("longitude", ou.lon); put("radius_km", 1) }))
            }.getOrNull()
            // Un second essai : le réseau passe souvent mal juste après avoir quitté la voiture.
            val r = lit() ?: run { delay(20_000); lit() } ?: return@launch
            val pres = PleinPropose.laPlusProche(r, ou) { it.position }
            synchronized(this@FinTrajetLink) { fin?.station(pres != null) }
            // Le plein, proposé (croquis 242).
            if (pres != null) runCatching { PleinStation.arret(c, pres) }
        }
    }

    /** La maison : la zone `zone.home` que l'application connaît, sinon relue au site (au plus toutes les 30 min). */
    private suspend fun litMaison(c: Context) {
        Maisons.lis(House.store.states.value.values.toList()).maison?.centre?.let { maison = it; return }
        if (maisonA != 0L && maintenant() - maisonA < MAISON_MS) return
        maisonA = maintenant()
        val client = Site.client(c) ?: return
        runCatching { Maisons.lis(client.states()).maison?.centre }.getOrNull()?.let { maison = it }
    }

    /** Un intent pour un geste de la notification (explicite, vers ce récepteur non exporté). */
    fun intent(c: Context, action: String): Intent = Intent(c, GestesTrajet::class.java).setAction(action)

    const val TERMINER = "work.igor.telephone.trajet.TERMINER"
    const val REPARS = "work.igor.telephone.trajet.REPARS"
    const val REPRENDRE = "work.igor.telephone.trajet.REPRENDRE"
    private const val PRECISION_MAX_M = 50f
    /** Le site garde le coût en cours 15 min ; un changement part au tour suivant. */
    private const val COUT_MS = 10 * 60_000L
    private const val ESSAI_MS = 9_000L
    private const val MAISON_MS = 30 * 60_000L
}

/** Les boutons des notifications de fin de trajet : « Terminer », « Je repars », « Reprendre ». Non exporté. */
class GestesTrajet : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            FinTrajetLink.TERMINER -> FinTrajetLink.finDeTrajet(c)
            FinTrajetLink.REPARS -> FinTrajetLink.jeRepars()
            FinTrajetLink.REPRENDRE -> { FinTrajetLink.reprendre(); TrajetsTelephone.retireReprise(c) }
        }
    }
}
