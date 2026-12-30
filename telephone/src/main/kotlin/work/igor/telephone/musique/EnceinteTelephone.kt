package work.igor.telephone.musique

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import work.igor.telephone.Connection
import work.igor.telephone.ConnectionListener
import work.igor.telephone.ConnectionService
import work.igor.telephone.House
import work.igor.telephone.Notices
import work.igor.telephone.Orders
import work.igor.telephone.R
import work.igor.telephone.actions.Abilities
import work.igor.voiture.ecrans.CommandeMusique
import work.igor.voiture.musique.ClientPartout
import work.igor.voiture.musique.EnceintePartout
import work.igor.voiture.musique.ReponseMusique
import work.igor.voiture.musique.TenueMusique
import work.igor.voiture.musique.VeilleEnceinte
import java.lang.ref.WeakReference

/**
 * Le téléphone, enceinte de Music Assistant (la musique partout, croquis 239) : le même lecteur que l'autoradio
 * ([EnceinteAppareil]), allumé seulement quand il sert : la page Musique ouverte, l'ordre `enceinte` du site, ou une musique en
 * main ; il s'éteint seul ensuite ([VeilleEnceinte]). Sur un téléphone seulement, jamais la tablette ni l'autoradio.
 *
 * L'arrière-plan : tant qu'un morceau est en main, la connexion permanente ([ConnectionService], déjà au premier plan) prend en
 * plus le type `mediaPlayback` ; Android 12 et plus n'en laisserait pas démarrer un autre, l'application fermée. Sans elle
 * (réglage éteint), la musique n'est partie que de la page : [ServiceEnceinte] démarre alors, l'écran encore devant.
 * Tout s'appelle sur le fil principal, sauf [allume] et [pageFermee].
 */
@SuppressLint("StaticFieldLeak")
object EnceinteTelephone : ConnectionListener {
    /** Ce que joue le téléphone lui-même. [positionMs] vaut à [lueA] (`SystemClock.elapsedRealtime`) ; [avance] : le son sort. */
    data class Vue(
        val allumee: Boolean = false, val enMain: Boolean = false, val joue: Boolean = false,
        val titre: String? = null, val artiste: String? = null, val album: String? = null, val dureeMs: Long? = null,
        val positionMs: Long = 0, val lueA: Long = 0, val avance: Boolean = false,
        /** Son lecteur dans Music Assistant ; null : pas encore connu. */
        val lecteur: String? = null,
        /** Un autre téléphone est déjà l'enceinte : [allume] avec `prendre` la prend. */
        val occupee: Boolean = false,
    ) {
        fun position(maintenant: Long = SystemClock.elapsedRealtime()): Long =
            (if (avance) positionMs + (maintenant - lueA).coerceAtLeast(0) else positionMs).let { p -> dureeMs?.let { p.coerceAtMost(it) } ?: p }
    }

    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _vue = MutableStateFlow(Vue())
    val vue: StateFlow<Vue> = _vue.asStateFlow()

    private lateinit var app: Context
    private val veille = VeilleEnceinte()
    /** Les pages Musique à l'écran : celle d'Igor, l'application « Musique ». */
    private val pages = mutableSetOf<Any>()
    private var minuterie: Job? = null
    private var service: WeakReference<Context>? = null
    private var montree: List<Any?>? = null

    val partout = ClientPartout { House.client(app)?.porte() }

    /** Le téléphone cherche son titre parmi les quatre enceintes : le lecteur par défaut du site est celui de la maison. */
    private val titres = object : SourceTitre {
        private var ici: EnceintePartout? = null
        override suspend fun titre(): TitreEnceinte? {
            val e = (partout.vue() as? ReponseMusique.Ok)?.valeur?.ici ?: return null
            ici = e
            return TitreEnceinte(e.titre, e.artiste, e.album, e.dureeS, e.positionS, e.pochette, e.lecteur)
        }
        override suspend fun pochette(t: TitreEnceinte) = ici?.takeIf { it.pochette == t.cle }?.let { partout.pochette(it) }
    }
    private val enceinteParesseuse = lazy { EnceinteAppareil(app, { House.client(app) }, portee, ecouteurs = true, titres = titres, ouvre = { MusiqueActivity.ouvre(app) }) { change() } }
    private val enceinte by enceinteParesseuse

    /** Un morceau est là, en lecture ou en pause. */
    val enMain: Boolean get() = _vue.value.enMain
    private val tenueMusique = TenueMusique(portee) { tient() }
    /** Le service au premier plan tient la musique : tant qu'elle est en main, et quelques secondes après. */
    val tenue: Boolean get() = tenueMusique.tenue
    /** Sa session de lecture, pour la montre ; null : jamais allumée. */
    val session: android.media.session.MediaSession.Token? get() = if (enceinteParesseuse.isInitialized()) enceinte.session?.sessionToken else null

    /** Une fois, au démarrage de l'application : rien n'est ouvert ici. */
    fun branche(ctx: Context) {
        app = ctx.applicationContext
        // Restée d'un arrêt brutal : ses boutons ne commanderaient plus rien.
        runCatching { app.getSystemService(NotificationManager::class.java)?.cancel(Notices.MUSIQUE_ID) }
        Connection.register(this)
    }

    /** Seulement un téléphone appairé. */
    val possible: Boolean get() = ::app.isInitialized && Abilities.phone(app) && House.client(app) != null

    /**
     * La page Musique s'ouvre : l'enceinte écoute les ordres du site. À refaire sans crainte ; [pageFermee] quand elle se ferme.
     * [prendre] : un geste de l'utilisateur veut la musique ICI ; l'enceinte est prise à un autre téléphone qui la tiendrait.
     */
    fun allume(page: Any, prendre: Boolean = false) { portee.launch { pages += page; demarre(prendre) } }

    /** La page Musique est fermée : l'enceinte s'éteindra seule, plus tard. */
    fun pageFermee(page: Any) { portee.launch { pages -= page } }

    /** L'ordre `enceinte` du site, envoyé à tous les téléphones : celui qui tient déjà la place la garde. */
    internal fun ordre() { portee.launch { demarre(false) } }

    fun lecture() { if (enceinteParesseuse.isInitialized()) enceinte.lecture() }
    fun pause() { if (enceinteParesseuse.isInitialized()) enceinte.pause() }
    internal fun commande(c: CommandeMusique) { if (enceinteParesseuse.isInitialized()) enceinte.commande(c) }

    /** L'appareil est oublié, ou n'est plus un téléphone. */
    fun eteint() {
        minuterie?.cancel(); minuterie = null
        if (enceinteParesseuse.isInitialized()) { enceinte.arrete(); change() }
    }

    private fun demarre(prendre: Boolean) {
        if (!possible) return
        canal(app)
        veille.reveille(SystemClock.elapsedRealtime())
        enceinte.demarre(prendre)
        change()
        if (minuterie?.isActive != true) minuterie = portee.launch {
            while (true) {
                delay(TOUR_MS)
                val v = _vue.value
                // Une page restée ouverte derrière un écran éteint ne compte pas.
                if (!possible || veille.eteint(pages.isNotEmpty() && Orders.visible.get() > 0, v.enMain, v.joue, SystemClock.elapsedRealtime())) { minuterie = null; eteint(); return@launch }
            }
        }
    }

    private fun change() {
        val e = enceinte
        val v = e.vue()
        val t = e.titre
        val avant = _vue.value
        _vue.value = Vue(e.allumee, v != null, v?.joue == true, v?.titre, v?.artiste, t?.album.takeIf { v?.titre != null }, t?.dureeS?.takeIf { v != null && it > 0 }?.let { it * 1_000L },
            if (v != null) e.position else 0, SystemClock.elapsedRealtime(), e.sonne, t?.lecteur ?: avant.lecteur, e.occupee)
        notifie(e)
        if (avant.enMain != enMain) tenueMusique.enMain(enMain)
    }

    // ── Le premier plan ──
    override fun onStarted(service: Context) { this.service = WeakReference(service); if (tenue) tient() }
    override fun onStopped(service: Context) { this.service = null; if (tenue) tient() }

    private fun tient() {
        val s = service?.get() as? ConnectionService
        s?.refreshForeground()
        // Refusé (l'application derrière, sans la connexion permanente) : le son dure tant qu'Android garde l'application.
        if (!tenue) ServiceEnceinte.arrete() else if (s == null) runCatching { ContextCompat.startForegroundService(app, Intent(app, ServiceEnceinte::class.java)) }
    }

    // ── La notification : écran verrouillé, écouteurs, réglages rapides ──
    private fun notifie(e: EnceinteAppareil) {
        val v = _vue.value
        val nm = app.getSystemService(NotificationManager::class.java) ?: return
        if (!v.enMain) { if (montree != null) { montree = null; nm.cancel(Notices.MUSIQUE_ID) }; return }
        val cle = listOf(v.joue, v.titre, v.artiste, e.pochette)
        if (cle == montree) return
        montree = cle
        runCatching { nm.notify(Notices.MUSIQUE_ID, notification()) }
    }

    internal fun notification(): Notification {
        val v = _vue.value
        fun geste(icone: Int, nom: String, action: String, n: Int) = Notification.Action.Builder(Icon.createWithResource(app, icone), nom,
            PendingIntent.getBroadcast(app, n, Intent(app, GestesMusique::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build()
        return Notification.Builder(app, CANAL)
            .setSmallIcon(R.drawable.ic_igor)
            .setContentTitle(v.titre ?: "Musique")
            .setContentText(v.artiste)
            .setLargeIcon(enceinte.pochette)
            .setContentIntent(MusiqueActivity.ouvre(app))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            // Toujours « en cours », en pause aussi, et pour ce téléphone seul : une montre la relaierait à chaque pause.
            .setOngoing(true).setLocalOnly(true).setShowWhen(false).setOnlyAlertOnce(true)
            .addAction(geste(R.drawable.ic_musique_precedent, "Précédent", GestesMusique.PRECEDENT, 22))
            .addAction(if (v.joue) geste(R.drawable.ic_musique_pause, "Pause", GestesMusique.PAUSE, 23) else geste(R.drawable.ic_musique_lecture, "Lecture", GestesMusique.LECTURE, 24))
            .addAction(geste(R.drawable.ic_musique_suivant, "Suivant", GestesMusique.SUIVANT, 25))
            .setStyle(Notification.MediaStyle().setMediaSession(enceinte.session?.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    internal fun canal(c: Context) {
        c.getSystemService(NotificationManager::class.java)?.createNotificationChannel(NotificationChannel(CANAL, "Musique sur ce téléphone", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Ce qui joue, et ses boutons, sur l'écran verrouillé."
            setShowBadge(false); enableVibration(false); setSound(null, null)
        })
    }

    private const val CANAL = "musique"
    private const val TOUR_MS = 30_000L
}

/** Les boutons de la notification de lecture, et « Continuer » de « Voiture à proximité » ([SuiteVoiture]) ; privé. */
class GestesMusique : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            PRECEDENT -> EnceinteTelephone.commande(CommandeMusique.Precedent)
            SUIVANT -> EnceinteTelephone.commande(CommandeMusique.Suivant)
            LECTURE -> EnceinteTelephone.lecture()
            PAUSE -> EnceinteTelephone.pause()
            CONTINUER -> SuiteVoiture.continuer()
        }
    }

    companion object {
        const val PRECEDENT = "work.igor.telephone.MUSIQUE_PRECEDENT"
        const val SUIVANT = "work.igor.telephone.MUSIQUE_SUIVANT"
        const val LECTURE = "work.igor.telephone.MUSIQUE_LECTURE"
        const val PAUSE = "work.igor.telephone.MUSIQUE_PAUSE"
        const val CONTINUER = "work.igor.telephone.MUSIQUE_CONTINUER"
    }
}

/** La musique du téléphone sans la connexion permanente : un service au premier plan, le temps qu'un morceau soit en main. */
class ServiceEnceinte : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onCreate() { super.onCreate(); ici = this }
    override fun onDestroy() { if (ici === this) ici = null; super.onDestroy() }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        EnceinteTelephone.canal(this)
        val tenu = runCatching {
            val n = EnceinteTelephone.notification()
            if (Build.VERSION.SDK_INT >= 29) startForeground(Notices.MUSIQUE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(Notices.MUSIQUE_ID, n)
        }.isSuccess
        pose = true
        if (!tenu || !EnceinteTelephone.tenue) stopSelf()
        return START_NOT_STICKY
    }

    private var pose = false

    companion object {
        private var ici: ServiceEnceinte? = null
        /** Jamais avant `startForeground`, qu'Android attend : pas encore passé, le service s'arrêtera de lui-même. */
        fun arrete() { ici?.takeIf { it.pose }?.stopSelf() }
    }
}
