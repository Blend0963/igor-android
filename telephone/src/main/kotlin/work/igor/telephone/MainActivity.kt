package work.igor.telephone

import androidx.compose.ui.graphics.graphicsLayer
import work.igor.theme.fondIgor
import work.igor.theme.verre
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.glance.appwidget.updateAll
import work.igor.commun.BoardRef
import work.igor.commun.ButtonAction
import work.igor.commun.Go
import work.igor.commun.Place
import work.igor.commun.Trail
import work.igor.commun.ButtonSpec
import work.igor.commun.LockMode
import work.igor.commun.Outcome
import work.igor.commun.Pairing
import work.igor.commun.ServiceCall
import work.igor.commun.Tap
import work.igor.commun.TileSpec
import work.igor.commun.controlled
import work.igor.commun.tapOf
import work.igor.commun.DeviceRules
import work.igor.commun.OpenTarget
import work.igor.commun.text
import kotlinx.coroutines.flow.combine
import work.igor.telephone.cards.CardEnv
import work.igor.telephone.position.GpsRelay
import work.igor.telephone.position.PositionLink
import work.igor.telephone.musique.HoteReconnues
import work.igor.telephone.position.PositionSender
import work.igor.telephone.position.PositionSettings
import work.igor.telephone.position.RelaySettings
import work.igor.telephone.voiture.Autoradio
import work.igor.telephone.voiture.Tuiles
import work.igor.telephone.coeur.CoeurPage
import work.igor.telephone.coeur.LectureVoix
import work.igor.telephone.coeur.OngletCoeur
import work.igor.telephone.coeur.PiecesConversation
import work.igor.telephone.coeur.ReglagesCoeurPage
import work.igor.telephone.coeur.ReveilPage
import work.igor.telephone.page205.FicheLampe
import work.igor.telephone.coeur.rememberExtrasConversation
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.statusBars
import work.igor.commun.horsligne.SuiviMaison
import work.igor.telephone.page205.fondSocle

private enum class Screen { Board, Talk, Settings, NewCode, Boards, Devices, Reglages, Maj, Coeur, Reveil, ReglagesCoeur, ModelesIa, Montre, Meteo, Reconnues, Bourse, Trajets, Apis }

/** À quelle profondeur est une page : le tableau (0), ce qu'on ouvre depuis lui (1), ce qu'on ouvre depuis les réglages (2). */
private fun profondeur(s: Screen): Int = when (s) {
    Screen.Board -> 0
    Screen.Talk, Screen.Settings, Screen.Coeur, Screen.Reveil, Screen.Meteo, Screen.Reconnues, Screen.Bourse -> 1
    else -> 2
}

class MainActivity : FragmentActivity() {
    /** Chaque toucher, pour la re-veille de 30 s de « maison éteinte » (Orders.dernierToucher). */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) Orders.toucher(android.os.SystemClock.elapsedRealtime())
        return super.dispatchTouchEvent(ev)
    }

    private var locked by mutableStateOf(false)
    private val recorder by lazy { Recorder(applicationContext) }
    private var recording by mutableStateOf(false)
    private var screen by mutableStateOf(Screen.Board)
    private var silenceWatch: kotlinx.coroutines.Job? = null

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) startRecording() }
    /** Android 13 and later: Igor's messages need the permission (asked from the settings). */
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Refused twice, Android no longer asks: its own page then.
        if (!granted && android.os.Build.VERSION.SDK_INT >= 33 && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) openNotificationSettings()
        settingsTick++
    }
    /** L'autoradio demande des permissions (Bluetooth, recherche) depuis ses écrans : la réponse revient à qui a demandé. */
    private var permissionsSuite: ((Boolean) -> Unit)? = null
    private val permissionsVoiture = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        val suite = permissionsSuite
        permissionsSuite = null
        suite?.invoke(r.isNotEmpty() && r.values.all { it })
    }
    /** « Oublier cet appareil », posé par l'écran appairé (les écrans de l'autoradio le demandent aussi). */
    private var forget: (() -> Unit)? = null
    /** Ce que les écrans de l'autoradio demandent à l'activité. */
    private val ecranAutoradio = object : Autoradio.Ecran {
        override fun demande(permissions: List<String>, suite: (Boolean) -> Unit) {
            // Une demande à la fois : la précédente est comptée refusée.
            permissionsSuite?.invoke(false)
            permissionsSuite = suite
            runCatching { permissionsVoiture.launch(permissions.toTypedArray()) }.onFailure { permissionsSuite = null; suite(false) }
        }
        // Derrière le verrou de l'application, s'il y en a un (comme la sortie de la tablette).
        override fun reglages() { if (AppLock.mode(this@MainActivity) == LockMode.None) screen = Screen.Settings else exitAsked = true }
        override fun notifications() = askNotifications()
        override fun oublie() { forget?.invoke() }
        override fun fichierTunnel(suite: (String?) -> Unit) {
            fichierSuite = suite
            // Un « .conf » n'a pas de type connu d'Android : tout est montré.
            runCatching { fichierTunnel.launch(arrayOf("*/*")) }.onFailure { fichierSuite = null; suite(null) }
        }
        override fun accordTunnel(question: android.content.Intent, suite: (Boolean) -> Unit) {
            accordSuite = suite
            runCatching { accordTunnel.launch(question) }.onFailure { accordSuite = null; suite(false) }
        }
    }
    /** Le fichier du tunnel (une clé privée) : lu en mémoire, jamais recopié ; annulé, rien ne se passe. */
    private var fichierSuite: ((String?) -> Unit)? = null
    private val fichierTunnel = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val suite = fichierSuite
        fichierSuite = null
        if (uri != null && suite != null) lifecycleScope.launch { suite(work.igor.telephone.voiture.FichierTunnel.lit(this@MainActivity, uri)) }
    }
    private var accordSuite: ((Boolean) -> Unit)? = null
    private val accordTunnel = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        accordSuite?.invoke(r.resultCode == RESULT_OK)
        accordSuite = null
    }
    /** Une note ou un événement à ouvrir (une notification d'Igor, le widget de l'agenda), dans les pages du cœur. */
    private val demandesCoeur = work.igor.telephone.coeur.DemandesCoeur()
    /** Le lieu de l'écran Météo (un widget Météo, le widget vivant, la carte météo du tableau) ; null : la maison. */
    private var meteoLieu by mutableStateOf<String?>(null)
    /** « Trajets en voiture » ouvert sur la saisie du plein (la notification « Trajet enregistré »). */
    private var trajetsPlein by mutableStateOf(false)
    /** « Fin de trajet » (croquis 154) : quand il a été touché ; le carnet ouvre la fiche du trajet fini à ce moment. */
    private var trajetsFin by mutableStateOf<Long?>(null)
    /** An order of Igor « accueil »: back to the landing board. */
    private var homeTick by mutableStateOf(0)
    /** An order of Igor « ouvrir tableau/… », opened once the board is read. */
    private var pendingGo by mutableStateOf<Go?>(null)
    /** The tablet's way out: the eye held 5 s, then the lock. */
    private var exitAsked by mutableStateOf(false)
    /** Read the settings again (back from Android's own pages). */
    private var settingsTick by mutableStateOf(0)
    /** Le plein écran est voulu (tablette, autoradio) : les barres d'Android sont recachées dès qu'elles reviennent. */
    private var pleinEcranVoulu = false
    /** Le même, pour les marges des pages ([LocalPleinEcran]) : les barres cachées par Igor ne gardent pas leur place. */
    private var pleinEcranEtat by mutableStateOf(false)
    private val recache = Runnable { if (pleinEcranVoulu) cacheBarres() }

    /** Cache les barres d'Android ; un glissement depuis le bord les montre un instant, puis elles repartent. */
    private fun cacheBarres() {
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }

    /** Le plein écran suit l'écran montré ; voulu, il est tenu (focus, retour devant, barres revenues). */
    private fun pleinEcran(voulu: Boolean) {
        pleinEcranVoulu = voulu
        pleinEcranEtat = voulu
        window.decorView.removeCallbacks(recache)
        if (voulu) cacheBarres()
        else androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Un dialogue d'Android, le volet des notifications ou une autre fenêtre a fait revenir les barres.
        if (hasFocus && pleinEcranVoulu) cacheBarres()
    }

    override fun onStart() {
        super.onStart()
        Orders.visible.incrementAndGet()
        AppLock.back(this)
        locked = AppLock.mustAsk(this)
        // Counted once per start, paired or not: pairing then only asks the house to follow (ensure).
        House.shown(this)
        Autoradio.ecran = ecranAutoradio
    }

    override fun onStop() {
        AppLock.away()
        if (Autoradio.ecran === ecranAutoradio) Autoradio.ecran = null
        Orders.visible.decrementAndGet()
        House.hidden()
        if (recorder.recording) { recorder.stopQuietly(); recording = false }
        super.onStop()
    }

    /** Le volet d'Igor est par-dessus : la barre du téléphone lui laisse sa place (croquis 205) ; elle revient avec l'application. */
    private var voletOuvert by mutableStateOf(false)

    override fun onResume() {
        super.onResume()
        voletOuvert = false
        if (pleinEcranVoulu) cacheBarres()
        settingsTick++
        Autoradio.revient()
        // The widgets read again each time the application is opened.
        if (Store(applicationContext).saved != null && !locked) lifecycleScope.launch { WidgetData.refreshAll(applicationContext) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_TALK, false)) screen = Screen.Talk
        recoitImages(intent)
        handleOrder(intent)
        recoitOuverture(intent)
        recoitDiscussions(intent)
    }

    /**
     * Une notification d'Igor ou le widget de l'agenda demandent une note ou un événement : relu ici (une intention peut
     * venir d'ailleurs), ouvert dans les pages du cœur. Ni la tablette ni l'autoradio.
     */
    private fun recoitOuverture(i: Intent?) {
        if (i == null) return
        recoitWidget(i)
        // La notification « Trajet enregistré » : la liste des trajets, ou la saisie du plein. Le téléphone seulement.
        i.getStringExtra(work.igor.telephone.voiture.TrajetsTelephone.EXTRA)?.let { quoi ->
            i.removeExtra(work.igor.telephone.voiture.TrajetsTelephone.EXTRA)
            if (DeviceRules.phoneActions(Store(applicationContext).role) && (quoi == "plein" || quoi == "liste" || quoi == "fin")) {
                // « Fin de trajet » : le trajet est fini partout, puis ses chiffres.
                if (quoi == "fin") { work.igor.telephone.voiture.FinTrajetLink.finDeTrajet(applicationContext); trajetsFin = System.currentTimeMillis() } else trajetsFin = null
                trajetsPlein = quoi == "plein"; screen = Screen.Trajets
            }
        }
        val o = Ouverture.de(i.getStringExtra(Ouverture.EXTRA_OUVRE), i.getBooleanExtra(Ouverture.EXTRA_AGENDA, false), i.getBooleanExtra(Ouverture.EXTRA_NOUVEAU, false))
        i.removeExtra(Ouverture.EXTRA_OUVRE); i.removeExtra(Ouverture.EXTRA_AGENDA); i.removeExtra(Ouverture.EXTRA_NOUVEAU)
        val role = Store(applicationContext).role
        val panneau = o?.ouvre as? work.igor.commun.Ouvre.Panneau
        if (panneau != null) {
            // Un panneau (site 0.95.0) : « mise à jour en cours » ouvre les mises à jour. Ni la tablette, ni l'autoradio.
            if (DeviceRules.kiosk(role) || DeviceRules.car(role)) return
            screen = when (panneau.nom) {
                "maj" -> Screen.Maj
                "appareils" -> Screen.Devices
                "meteo" -> { meteoLieu = null; Screen.Meteo }
                "reveil" -> Screen.Reveil
                "bourse" -> Screen.Bourse
                else -> return
            }
            return
        }
        if (o == null || DeviceRules.kiosk(role) || !DeviceRules.healthTab(role, false)) return
        // Une note ou l'agenda : les onglets Notes et Agenda du tableau (l'effet de l'écran principal y va).
        demandesCoeur.demander(OuvertureDemandee(o))
    }

    /** L'icône « Discussions » (alias de lancement) ouvre l'écran d'Igor sur les fils. */
    private fun recoitDiscussions(i: Intent?) {
        if (i?.component?.className?.endsWith(".Discussions") != true || i.action != Intent.ACTION_MAIN) return
        demandesCoeur.ouvrirFils()
        screen = Screen.Coeur
    }

    /**
     * Les widgets d'Igor demandent l'écran Météo (`igor.meteo` : un lieu) ou un tableau (`igor.tableau` : son nom),
     * relus ici, seulement avec le jeton des widgets (JetonWidget). Ni la tablette ni l'autoradio.
     */
    private fun recoitWidget(i: Intent) {
        val lieu = i.getStringExtra(work.igor.telephone.widgets.OuvreWidget.EXTRA_METEO)
        val tableau = i.getStringExtra(work.igor.telephone.widgets.OuvreWidget.EXTRA_TABLEAU)
        i.removeExtra(work.igor.telephone.widgets.OuvreWidget.EXTRA_METEO); i.removeExtra(work.igor.telephone.widgets.OuvreWidget.EXTRA_TABLEAU)
        // Exportée : sans le jeton des widgets, une autre application ne choisit pas l'écran. Ni la tablette, ni l'autoradio.
        if (!work.igor.telephone.widgets.JetonWidget.egal(i.getStringExtra(work.igor.telephone.widgets.JetonWidget.EXTRA), work.igor.telephone.widgets.JetonWidget.de(this))) return
        i.removeExtra(work.igor.telephone.widgets.JetonWidget.EXTRA)
        val role = Store(applicationContext).role
        if (DeviceRules.kiosk(role) || DeviceRules.car(role)) return
        if (lieu != null && work.igor.commun.meteo.LieuMeteo.idValide(lieu)) { meteoLieu = lieu; screen = Screen.Meteo }
        if (tableau != null && Regex("^[a-z0-9-]{1,60}$").matches(tableau)) { screen = Screen.Board; pendingGo = Go.Board(tableau, null) }
    }

    /** Les images partagées vers Igor (« Partager vers Igor ») attendent la prochaine question de la conversation. */
    private fun recoitImages(i: Intent?) {
        if (i?.hasExtra(PiecesConversation.EXTRA_IMAGES) != true) return
        lifecycleScope.launch { PiecesConversation.depuis(this@MainActivity, i)?.let(::dire) }
    }

    /** Une phrase courte par-dessus la conversation (son bandeau n'est pas dessiné là) : un refus d'image, une voix muette. */
    private fun dire(t: String) { android.widget.Toast.makeText(this, t, android.widget.Toast.LENGTH_LONG).show() }

    /** An order of Igor brought here by the connection (checked: only those carrying this process's token). */
    private fun handleOrder(i: Intent?) {
        if (i == null || i.getStringExtra(Orders.EXTRA_NONCE) != Orders.nonce) return
        i.removeExtra(Orders.EXTRA_NONCE)
        Notices.cancelFront(this)
        if (i.getBooleanExtra(Orders.EXTRA_WAKE, false)) wakeWindow()
        if (i.getBooleanExtra(Orders.EXTRA_HOME, false)) { screen = Screen.Board; homeTick++ }
        when (val t = OpenTarget.parse(i.getStringExtra(Orders.EXTRA_OPEN))) {
            OpenTarget.Conversation -> screen = Screen.Talk
            is OpenTarget.Board -> { screen = Screen.Board; pendingGo = Go.Board(t.name, t.view) }
            null -> {}
        }
    }

    /**
     * « écran allumé »: the screen turns on with Igor in front. Over the lock
     * screen only for the tablet (a phone shows its own lock first).
     */
    @Suppress("DEPRECATION")
    private fun wakeWindow() {
        val tabletRole = DeviceRules.kiosk(Store(applicationContext).role)
        if (android.os.Build.VERSION.SDK_INT >= 27) {
            setTurnScreenOn(true)
            if (tabletRole) setShowWhenLocked(true)
        } else {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                (if (tabletRole) android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED else 0))
        }
    }

    private fun openNotificationSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)) }
    }

    private fun askNotifications() {
        val granted = android.os.Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) else openNotificationSettings()
    }

    private fun open(intent: Intent) { runCatching { startActivity(intent) } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // L'écran de démarrage d'Android s'efface en fondu au lieu de disparaître d'un coup (FonduDemarrage.kt).
        installeFonduDemarrage(this)
        val store = Store(applicationContext)
        // Another application could lay a window over Igor (the pairing print, the code): hidden while Igor is shown.
        if (android.os.Build.VERSION.SDK_INT >= 31) window.setHideOverlayWindows(true)
        if (intent?.getBooleanExtra(EXTRA_TALK, false) == true) screen = Screen.Talk
        recoitImages(intent)
        handleOrder(intent)
        recoitOuverture(intent)
        recoitDiscussions(intent)
        Orders.load(this)
        // Igor's brightness, on this window only, when followed.
        lifecycleScope.launch {
            combine(Orders.brightness, Orders.followBrightness, Orders.voile) { p, f, voile -> work.igor.commun.VeilleEcran.luminosite(voile, DeviceRules.windowBrightness(p, f)) }.collect { v ->
                window.attributes = window.attributes.apply { screenBrightness = v }
            }
        }
        // Android 11 et moins (les autoradios qui se disent « Android 13 ») : les barres revenues sans geste (le système
        // de l'autoradio les rappelle) sont recachées après 2 s.
        if (android.os.Build.VERSION.SDK_INT <= 30) {
            @Suppress("DEPRECATION")
            window.decorView.setOnSystemUiVisibilityChangeListener { v ->
                if (pleinEcranVoulu && (v and android.view.View.SYSTEM_UI_FLAG_FULLSCREEN) == 0) {
                    window.decorView.removeCallbacks(recache)
                    window.decorView.postDelayed(recache, 2_000)
                }
            }
        }
        // Turned on in the settings: the connection runs again (the process may have been closed).
        Connection.start(this)
        Kiosk.apply(this)
        // Le rôle gardé : l'autoradio pose (ou retire) ses démarrages dès l'ouverture, sans attendre le site.
        if (store.saved != null) Autoradio.role(this, store.role)
        poseIgor { androidx.compose.runtime.CompositionLocalProvider(LocalPleinEcran provides pleinEcranEtat) {
            var paired by remember { mutableStateOf(store.saved != null) }
            // L'autoradio non appairé (oublié, ou son appairage perdu) : ses écrans marchent sans le site ; l'appairage se demande.
            var appairer by remember { mutableStateOf(false) }
            when {
                !paired && !appairer && Autoradio.etaitAutoradio(applicationContext) -> NonAppaire { appairer = true }
                !paired -> {
                    val pairing = remember { Pairing(DeviceKey.signer(), { HttpTransport() }, save = { store.save(it); store.pending = null }, pause = { delay(it) }) }
                    PairingScreen(pairing, store) { paired = true; House.ensure(this); House.reload(this) }
                }
                locked -> Unlock { locked = false }
                exitAsked -> {
                    BackHandler { exitAsked = false }
                    Unlock { exitAsked = false; screen = Screen.Settings }
                }
                else -> {
                    val oublie = {
                        Connection.stop(this); Kiosk.off(this); IgorAdmin.remove(this)
                        House.forget(this); store.forget(); DeviceKey.forget(); AppLock.setNone(this); Autoradio.oublie(); work.igor.telephone.musique.EnceinteTelephone.eteint()
                        work.igor.telephone.montre.Montre.oublieAppareil(this)
                        // Les trajets qui attendaient de partir au carnet (avec leur tracé) s'en vont aussi.
                        work.igor.telephone.voiture.TrajetsTelephone.oublie(this)
                        // Les musiques reconnues : la copie hors ligne et tout ce que l'écran en gardait.
                        work.igor.telephone.musique.ReconnuesTel.oublie(this)
                        // Le widget de l'agenda : sa dernière lecture s'efface, il dit « Ouvrez Igor ».
                        getSharedPreferences(DonneesAgendaWidget.PREFS, MODE_PRIVATE).edit().clear().apply()
                        // Les autres widgets (vivant, météo, maison) et la position gardée pour la météo aussi.
                        WidgetData.oublie(applicationContext)
                        work.igor.telephone.maquette.PlanMaquette.oublie(applicationContext)
                        // Sans la maison : le coffre des clés (le jeton de la carte) et la copie de l'agenda.
                        // Le mode dégradé : sa clé et la file de ses échanges (avant le coffre, qui s'efface ensuite tout entier).
                        work.igor.telephone.horsligne.ModeDegrade.oublie(applicationContext)
                        work.igor.telephone.horsligne.CoffreAppareil.oublie(applicationContext)
                        work.igor.telephone.coeur.CopieAgendaTelephone.oublie(applicationContext)
                        redessineAgendaWidget()
                        screen = Screen.Board; appairer = false; paired = false
                    }
                    forget = oublie
                    Paired(onForget = oublie)
                }
            }
            // « Maison éteinte » : le voile de la tablette, par-dessus tout (Orders.voile).
            VoileMaisonEteinte()
        } }
    }

    /** Les widgets suivent le verrou d'Igor (titres masqués) et l'oubli de l'appairage : ils se redessinent. */
    private fun redessineAgendaWidget() { lifecycleScope.launch { WidgetData.refreshAll(applicationContext) } }

    /** L'autoradio sans appairage : la voiture se lit et s'affiche quand même ; une bande, en haut, mène à l'appairage. */
    @Composable
    private fun NonAppaire(onAppairer: () -> Unit) {
        val portes = remember { Autoradio.portes(applicationContext) }
        val reglages by portes.reglages.etat.collectAsState()
        val allume = work.igor.voiture.ecrans.Interrupteur.EcranAllume in reglages.allumes
        LaunchedEffect(allume) {
            val keep = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            if (allume) window.addFlags(keep) else window.clearFlags(keep)
        }
        // L'autoradio non appairé est en plein écran comme l'autre (« Cet écran » : plein écran, toujours).
        androidx.compose.runtime.DisposableEffect(Unit) {
            pleinEcran(true)
            onDispose { pleinEcran(false) }
        }
        Column(Modifier.fillMaxSize().fondIgor().margeHaut().margeBas()) {
            androidx.compose.foundation.layout.Row(
                Modifier.fillMaxWidth().background(IgorColors.carte).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onAppairer)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Cet autoradio n'est pas appairé à Igor.", style = TextStyle(fontFamily = Barlow, color = IgorColors.pale, fontSize = 15.sp), modifier = Modifier.weight(1f))
                Text("Appairer", style = TextStyle(fontFamily = Barlow, color = IgorColors.texte, fontSize = 16.sp),
                    modifier = Modifier.verre(16.dp).padding(horizontal = 14.dp, vertical = 6.dp))
            }
            Box(Modifier.weight(1f).fillMaxWidth()) { work.igor.telephone.voiture.DemarrageAutoradioEcran(portes) }
        }
    }

    @Composable
    private fun Unlock(onOpen: () -> Unit) {
        var typed by remember { mutableStateOf("") }
        var message by remember { mutableStateOf<String?>(null) }
        var checking by remember { mutableStateOf(false) }
        val mode = AppLock.mode(this)
        val ask = { AppLock.askBiometric(this, onOpen) { message = it } }
        if (mode == LockMode.Biometric) LaunchedEffect(Unit) { ask() }
        CodePad(
            title = "Igor est verrouillé",
            typed = typed,
            length = if (mode == LockMode.Code) AppLock.codeLength(this) else 0,
            message = message ?: if (mode == LockMode.Biometric) "Touchez « empreinte »." else null,
            onDigit = { d ->
                if (mode != LockMode.Code || checking) return@CodePad
                typed += d
                if (typed.length >= AppLock.codeLength(this)) {
                    val code = typed
                    checking = true
                    // The check is slow on purpose: off the main thread.
                    lifecycleScope.launch {
                        val r = withContext(Dispatchers.Default) { AppLock.tryCode(this@MainActivity, code) }
                        when (r) {
                            AppLock.Tried.Open -> onOpen()
                            is AppLock.Tried.Wrong -> { Haptics.refused(window.decorView); message = if (r.waitMs > 0) "Code faux. Attendez ${r.waitMs / 1000} s." else "Code faux." }
                            is AppLock.Tried.Wait -> message = "Attendez encore ${r.ms / 1000 + 1} s."
                        }
                        typed = ""
                        checking = false
                    }
                }
            },
            onErase = { typed = typed.dropLast(1) },
            onBiometric = if (mode == LockMode.Biometric) ask else null,
        )
    }

    @Composable
    private fun Paired(onForget: () -> Unit) {
        val view = LocalView.current
        val scope = rememberCoroutineScope()
        val board by House.board.collectAsState()
        val me by House.me.collectAsState()
        val landing by House.landing.collectAsState()
        val problem by House.problem.collectAsState()
        val states by House.store.states.collectAsState()
        val pending by House.store.pending.collectAsState()
        val freshness by House.freshness.collectAsState()
        // Les lueurs du fond (croquis 177) : ce que la maison dit déjà à l'application, lu ici une seule fois. Sans la
        // maison (plus rien ne répond, appareil refusé), elles s'éteignent en fondu.
        work.igor.theme.LueursDuFond(remember(states, freshness) {
            work.igor.commun.theme.LueursFond.maison(states.values, enDirect = freshness == work.igor.commun.Freshness.Live || freshness == work.igor.commun.Freshness.Reading)
        })
        // Le téléphone (croquis 205) : un fond et une lueur, peints une fois derrière tout l'écran.
        val lueurSocle = work.igor.telephone.page205.rememberLueurSocle()
        val lueurs = remember(states, freshness) { work.igor.telephone.page205.LueurMaison.lis(states.values, enDirect = freshness == work.igor.commun.Freshness.Live || freshness == work.igor.commun.Freshness.Reading) }
        val others by House.others.collectAsState()
        // The way through the boards: the landing board first, then those opened from it (croquis 53 §3).
        var trail by remember { mutableStateOf<Trail?>(null) }
        val way = trail ?: landing?.let { Trail.of(Place(it.board, it.view)) }
        val here = way?.here
        val shownBoard = if (here == null || here.board == landing?.board) board else others[here.board] ?: board
        var boardList by remember { mutableStateOf<List<BoardRef>?>(null) }
        var boardsProblem by remember { mutableStateOf<String?>(null) }
        var sheet by remember { mutableStateOf<TileSpec?>(null) }
        // Le téléphone : la fiche d'une lampe d'abord (croquis 205) ; [toutRegler] : sa feuille complète, demandée depuis la fiche.
        var toutRegler by remember { mutableStateOf(false) }
        // Tant que le tableau n'est pas lu : sa page attend, les autres s'ouvrent.
        var pageAttente by remember { mutableStateOf(ONGLET_MAISON) }
        var notice by remember { mutableStateOf<String?>(null) }
        var typed by remember { mutableStateOf("") }
        // « Mises à jour » s'ouvre des réglages ou de la tuile du tableau : le retour y ramène.
        var majDepuis by remember { mutableStateOf(Screen.Settings) }
        var coeurDepart by remember { mutableStateOf(OngletCoeur.FILS) }
        // Le carnet de la montre, partagé par les onglets Santé et Sport (chargé à la première page montrée).
        val carnet = work.igor.telephone.montre.rememberCarnetMontre()
        // Igor Sport installé : l'onglet Sport s'y fond, son entrée passe en haut de Santé (demande du 20 décembre 2026).
        val igorSport = remember { IgorSport.presente(applicationContext) }
        val ongletsMontre = remember(carnet) {
            listOf(
                ExtraPage(ONGLET_SANTE, "Santé", redessinee = true) { visible -> work.igor.telephone.montre.SanteOnglet(carnet, visible) },
                ExtraPage(ONGLET_SPORT, "Sport") { visible -> work.igor.telephone.montre.SportOnglet(carnet, visible) },
            )
        }
        // Agenda et Notes, juste après Sport (chantier « agenda et notes », PagesTableau.kt).
        val ongletsCoeur = remember {
            listOf(
                ExtraPage(ONGLET_AGENDA, "Agenda", redessinee = true) { visible ->
                    work.igor.telephone.coeur.AgendaOnglet(visible, demandesCoeur.enAttente?.takeIf { it.ouverture.agenda }, demandesCoeur::servie)
                },
                ExtraPage(ONGLET_NOTES, "Notes", redessinee = true) { visible ->
                    work.igor.telephone.coeur.NotesOnglet(visible, demandesCoeur.enAttente?.takeIf { it.ouverture.ouvre is work.igor.commun.Ouvre.Note }, demandesCoeur::servie)
                },
                ExtraPage(ONGLET_BOURSE, "Bourse", redessinee = true) { visible -> work.igor.telephone.coeur.BourseOnglet(visible) },
                ExtraPage(ONGLET_ACTUALITES, "Actualités", redessinee = true) { visible -> work.igor.telephone.coeur.ActualitesOnglet(visible) },
            )
        }
        val lines by House.talk.lines.collectAsState()
        val busy by House.talk.busy.collectAsState()
        val tablet = me?.views != null
        // Le rôle qui décide du mode : celui de l'appairage quand le site le donne (la clé retirée change le rôle, pas le
        // mode de la tablette) ; sans réponse du site, le dernier gardé.
        val roleMode = me?.roleDuMode ?: Store(applicationContext).role
        // The tablet's role (plan 5): full screen, always on, its way out behind the eye.
        val kiosk = DeviceRules.kiosk(roleMode)
        val explorerPresent = remember { Explorer.present(this) }
        // La tablette et l'autoradio : les tuiles prennent tout l'écran, sans barres d'Android.
        val fills = tablet || DeviceRules.fillsScreen(roleMode)
        // « Maison verrouillée · remettez la clé » : la clé de la maison est retirée (le site le dit dans /me).
        val verrouillee = DeviceRules.maisonVerrouillee(me)
        // La tablette (avec ou sans vues) : ni lien vers le site, ni texte d'erreur ; un point quand la maison n'est pas en direct.
        val wall = tablet || kiosk
        // L'autoradio (plan 7) : ses propres écrans à la place du tableau, dès que l'application sait les servir
        // (Autoradio.portes).
        val autoradio = if (DeviceRules.car(roleMode)) remember { Autoradio.portes(applicationContext) } else null
        // « Garder l'écran allumé » se règle dans les écrans de l'autoradio.
        val ecranAllume = autoradio?.reglages?.etat?.collectAsState()?.value?.allumes?.contains(work.igor.voiture.ecrans.Interrupteur.EcranAllume)
        val telephone = !wall && autoradio == null && !fills
        val linkStatus by Connection.status.collectAsState()
        val brightness by Orders.brightness.collectAsState()
        val followBrightness by Orders.followBrightness.collectAsState()
        LaunchedEffect(me?.roleDuMode, tablet) {
            val role = me?.roleDuMode ?: return@LaunchedEffect
            Store(applicationContext).role = role
            Store(applicationContext).vues = tablet
            Kiosk.apply(this@MainActivity)
            // L'autoradio : son service et ses démarrages suivent le rôle que le site donne.
            Autoradio.role(this@MainActivity, role)
        }
        LaunchedEffect(tablet, screen) { if (tablet && screen == Screen.Talk) screen = Screen.Board }
        LaunchedEffect(homeTick) { if (homeTick > 0) { trail = null; sheet = null } }

        LaunchedEffect(Unit) {
            House.store.notices.collect { n -> Haptics.refused(view); notice = n; delay(3_500); if (notice == n) notice = null }
        }
        val fullScreen = ((tablet || kiosk || fills) && screen == Screen.Board) || verrouillee
        // Pendant le verrou : /me relu toutes les 10 s tant que l'écran est devant (et à chaque reconnexion du flux, House).
        LaunchedEffect(verrouillee) {
            if (!verrouillee) return@LaunchedEffect
            // Rien ne reste ouvert sous le verrou (une fiche, les réglages) : il ne laisse que l'œil.
            sheet = null; screen = Screen.Board
            lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                while (true) {
                    delay(DeviceRules.RELIRE_VERROU_MS)
                    House.relisMe(this@MainActivity)
                }
            }
        }
        // L'écran d'accueil allumé sans verrou : le code d'abord, puis il s'allume.
        var accueilApresCode by remember { mutableStateOf(false) }
        val voile by Orders.voile.collectAsState()
        LaunchedEffect(fullScreen, ecranAllume, voile) {
            // The tablet: its screen stays on, nothing around it (the compat controller keeps to each Android's way).
            // Voilée par « maison éteinte » : toujours allumée, noire et au plus bas (le toucher la rallume).
            val keep = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            if (work.igor.commun.VeilleEcran.garderAllume(fullScreen && ecranAllume != false, voile)) window.addFlags(keep) else window.clearFlags(keep)
            // Tenu ensuite : recaché au retour du focus, au retour devant, et (Android 11 et moins) 2 s après leur retour.
            pleinEcran(fullScreen)
        }
        // The way out of the tablet: the eye held 5 s, then the application's lock (none chosen: straight to the settings).
        val exit = { if (AppLock.mode(this@MainActivity) == LockMode.None) screen = Screen.Settings else exitAsked = true }
        BackHandler(enabled = screen != Screen.Board || sheet != null || way?.canGoBack == true) {
            when {
                sheet != null -> sheet = null
                screen == Screen.Boards || screen == Screen.ReglagesCoeur || screen == Screen.ModelesIa || screen == Screen.Montre -> screen = Screen.Settings
                screen != Screen.Board -> screen = Screen.Board
                else -> trail = way?.back()
            }
        }

        fun say(n: String) { notice = n; scope.launch { delay(3_500); if (notice == n) notice = null } }
        // Le réveil du téléphone est une de ses pages (croquis 205), hors de la rangée d'onglets.
        fun montreReveil() {
            val l = landing
            screen = Screen.Board
            if (l == null || board == null) pageAttente = work.igor.telephone.page205.PAGE_REVEIL else trail = Trail.of(Place(l.board, work.igor.telephone.page205.PAGE_REVEIL))
        }
        // Another board (read first, the screen stays put if it cannot be), or a page of this one.
        fun go(g: Go) {
            val from = way ?: return
            val next = from.follow(g)
            val name = next.here.board
            if (name == landing?.board || others.containsKey(name)) { trail = next; screen = Screen.Board; return }
            scope.launch {
                val why = House.open(this@MainActivity, name)
                if (why != null) say(why) else { trail = next; screen = Screen.Board }
            }
        }
        // « ouvrir tableau/… » from Igor: once the landing board is known (the tablet keeps to its own view).
        LaunchedEffect(pendingGo, way) {
            val g = pendingGo ?: return@LaunchedEffect
            if (way == null) return@LaunchedEffect
            pendingGo = null
            if (!tablet) go(g)
        }
        LaunchedEffect(screen) {
            if (screen == Screen.Boards) {
                boardList = null; boardsProblem = null
                House.boards(this@MainActivity).fold({ boardList = it }, { boardsProblem = it.message ?: "Le site ne répond pas." })
            }
        }
        val openSite = { if (!wall) Store(applicationContext).saved?.let { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://${it.host}/site/"))) } }
        val env = CardEnv(
            states = states,
            pending = pending,
            watched = shownBoard?.controlled() ?: emptySet(),
            tablet = wall,
            son = if (Store(applicationContext).saved != null) remember { work.igor.telephone.son.SonDuSite(applicationContext) } else null,
            musique = if (telephone && Store(applicationContext).saved != null) remember { work.igor.telephone.musique.MusiqueTelephone.duSite(applicationContext) } else null,
            onTap = { t ->
                // Un coup, selon ce que fait le toucher, et deux pour une commande : l'appui, puis la tuile qui remonte ; une action importante attend la réponse.
                val doigt = work.igor.theme.Retour(view)
                val geste = work.igor.commun.GesteTuile.de(t, t.entity?.let(states::get))
                when (geste) {
                    work.igor.commun.GesteTuile.APPUI -> doigt.appui()
                    work.igor.commun.GesteTuile.ALLUME -> doigt.commande(true)
                    work.igor.commun.GesteTuile.ETEINT -> doigt.commande(false)
                    work.igor.commun.GesteTuile.REFUS -> doigt.refus()
                    work.igor.commun.GesteTuile.ATTEND -> {}
                }
                // La tuile du réveil : l'écran natif (heure, jours, actif) sur le téléphone ; la tablette le laisse au téléphone.
                if (t.alarm && !wall) { if (telephone) montreReveil() else screen = Screen.Reveil }
                else when (val tap = tapOf(t, t.entity?.let(states::get))) {
                    is Tap.Call -> scope.launch { if (House.run(this@MainActivity, tap.call) == Outcome.Done) { if (geste == work.igor.commun.GesteTuile.ATTEND) doigt.confirme(); WidgetData.refreshAll(applicationContext) } }
                    Tap.Options -> sheet = t
                    Tap.Site -> if (wall) say("Se règle sur le téléphone.") else openSite()
                    Tap.Nothing -> say("Cet appareil ne répond pas.")
                }
            },
            onLong = { t -> if (t.entity != null && states[t.entity] != null) sheet = t },
            onButton = { b ->
                // La tuile « Mises à jour » du tableau Système : l'écran natif, pour qui y a droit ; sinon le site, comme avant.
                val maj = DeviceRules.updates(me?.role, me?.admin == true) && me?.updates == true && !wall
                when {
                    Tuiles.ouvreMaj(b, maj) -> { majDepuis = Screen.Board; screen = Screen.Maj }
                    // « Discussions » : les fils d'Igor dans l'application, plus le site (lot T du cœur).
                    Tuiles.ouvreFils(b) -> if (wall) say("Les fils se lisent sur le téléphone.") else { demandesCoeur.ouvrirFils(); coeurDepart = OngletCoeur.FILS; screen = Screen.Coeur }
                    else -> button(b, scope, openSite, ::say)
                }
            },
            onAsk = { if (!tablet) screen = Screen.Talk },
            onSite = openSite,
            onCall = { call -> scope.launch { House.run(this@MainActivity, call) } },
            onGo = { g -> if (!tablet) go(g) },
            data = remember { work.igor.commun.SiteCardSource { House.client(this@MainActivity) } },
            onLink = { if (!tablet && it.startsWith("https://")) runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) } },
            onDire = ::say,
            // La carte météo du tableau ouvre l'écran Météo (la maison) : le téléphone seulement.
            onMeteo = if (wall) null else ({ meteoLieu = null; screen = Screen.Meteo }),
            // Explorer (la carte), s'il est dans l'application : un bouton rond en haut de l'accueil (croquis 182), plus dans la barre du bas.
            onExplorer = if (kiosk || !explorerPresent) null else ({ Explorer.ouvre(this@MainActivity) }),
            onBourse = if (wall || tablet) null else ({ screen = Screen.Bourse }),
            // Les musiques reconnues sous le lecteur (croquis 101, A) : le téléphone seulement.
            sousLecteur = if (wall) null else ({ p -> work.igor.telephone.musique.CarteReconnues(p, onToutVoir = { screen = Screen.Reconnues }) }),
        )

        val envCourant by rememberUpdatedState(env)
        // La sortie de la tablette, sans rien de dessiné : un doigt tenu 5 s dans le coin en haut à droite, puis le verrou.
        // Posée sur le fond (vue d'en haut, rien n'est pris) : la tuile de ce coin répond toujours.
        val corner = with(androidx.compose.ui.platform.LocalDensity.current) { 72.dp.toPx() }
        val exitCorner = if ((tablet || kiosk) && fullScreen && board != null) Modifier.cornerHold(5_000, corner, exit) else Modifier
        // La barre du bas du tableau : aussi sous la page d'attente de la maison (les réglages y restent).
        val barreDuBas: @Composable () -> Unit = {
            // La tablette (rôle) : sa barre, comme celle du mur (l'heure et la date, « Demander à Igor », ⏻ Éteindre l'écran).
            if (kiosk) BarreTablette(onEteindre = Orders::voileManuel, demander = if (tablet) null else ({ screen = Screen.Talk }))
            else BarreDuTableau(
                onAsk = { screen = Screen.Talk }, onReglages = { screen = Screen.Settings },
                // L'autoradio : son écran « Téléphone » (piloter le téléphone du propriétaire).
                onTelephone = if (DeviceRules.phoneRemote(me?.role ?: Store(applicationContext).role)) ({ work.igor.telephone.actions.CarPhoneActivity.open(this@MainActivity) }) else null,
            )
        }
        // Les pages de l'application parmi les onglets du tableau d'accueil (Santé, Sport, Agenda, Notes).
        val pagesAppli = PagesTableau.chemins(me?.role ?: Store(applicationContext).role, me?.admin == true, wall, igorSport)
            .let { c -> (ongletsMontre + ongletsCoeur).filter { it.path in c } }
        // Sans la maison : un seul bandeau fin, en haut, une fois (ni la tablette, qui a son point, ni l'autoradio).
        val etatMaison by House.etat.collectAsState()
        val bandeauVoulu by House.bandeau.collectAsState()
        val releve by House.releve.collectAsState()
        val texteBandeau = if (bandeauVoulu && !wall && autoradio == null) SuiviMaison.texte(etatMaison, releve, java.time.ZoneId.systemDefault()) else null
        // Une note ou l'agenda demandés (notification, widget, note d'un rappel) : leur onglet du tableau d'accueil.
        val aMontrer = demandesCoeur.aMontrer
        LaunchedEffect(aMontrer, me?.admin, landing?.board) {
            val o = aMontrer ?: return@LaunchedEffect
            if (o.ouverture.agenda && me == null) return@LaunchedEffect   // les droits pas encore lus : on attend
            val page = work.igor.telephone.coeur.DemandesCoeur.page(o.ouverture, me?.admin == true)
            if (page == null) { demandesCoeur.servie(o); demandesCoeur.montree(o); return@LaunchedEffect }
            screen = Screen.Board
            val l = landing
            if (l != null) trail = Trail.of(Place(l.board, page)) else pageAttente = page
            demandesCoeur.montree(o)
        }
        // Le téléphone a ses pages (croquis 205) ; la tablette, le mur et l'autoradio gardent leur tableau et leur fond.
        val sorties = remember(me, explorerPresent, igorSport, board, way) {
            val proprietaire = me?.admin == true
            fun coeur(o: OngletCoeur): () -> Unit = { coeurDepart = o; screen = Screen.Coeur }
            work.igor.telephone.page205.SortiesTelephone(
                explorer = if (explorerPresent) ({ Explorer.ouvre(this@MainActivity) }) else null,
                sport = if (igorSport) ({ IgorSport.ouvre(this@MainActivity); Unit }) else null,
                meteo = { meteoLieu = null; screen = Screen.Meteo },
                reveil = { montreReveil() },
                rappels = if (proprietaire) coeur(OngletCoeur.RAPPELS) else null,
                fils = { demandesCoeur.ouvrirFils(); coeurDepart = OngletCoeur.FILS; screen = Screen.Coeur },
                memoire = if (proprietaire) coeur(OngletCoeur.MEMOIRE) else null,
                couts = if (proprietaire) coeur(OngletCoeur.COUTS) else null,
                reglages = { screen = Screen.Settings },
                desarmer = if (me?.disarm == true) ({ startActivity(Intent(this@MainActivity, DisarmActivity::class.java)) }) else null,
                // Les comptes : le tableau de la banque, s'il est dans la maison (le lien de sa carte).
                banque = board?.views.orEmpty().flatMap { work.igor.commun.ecran.OngletsTelephone.cartes(it) }.filterIsInstance<work.igor.commun.BankCard>().firstOrNull()?.links?.firstOrNull()?.let { l -> { go(l.go) } },
            )
        }
        // Les réglages : une page du socle au téléphone (croquis 205), un écran ailleurs.
        val reglages: @Composable () -> Unit = {
            val montre by work.igor.telephone.montre.Montre.etat.collectAsState()
            val etatMontre = montre.nom?.let { n -> listOfNotNull(n, montre.batterie?.let { "$it %" }).joinToString(" · ") }
            @Suppress("UNUSED_EXPRESSION") settingsTick
            val ctx = this@MainActivity
            val st = Store(applicationContext)
            val info = SettingsInfo(
                site = st.saved?.host, device = me?.name, role = me?.role ?: st.role,
                version = packageManager.getPackageInfo(packageName, 0).versionName ?: "",
                lock = AppLock.mode(ctx), biometric = AppLock.biometricAvailable(ctx),
                connection = st.connection, connectionStatus = linkStatus.text,
                notifications = Notices.allowed(ctx), fullScreen = Notices.fullScreenAllowed(ctx),
                admin = IgorAdmin.active(ctx),
                // La section « Tablette » (l'écran d'accueil) : dès le mode tablette (rôle, rôle de l'appairage ou vues).
                tablet = DeviceRules.modeTablette(roleMode, tablet), home = st.homeWanted && Kiosk.homeEnabled(ctx),
                followBrightness = followBrightness, brightness = brightness,
                assistantReminder = if (AssistantRegles.concerne(me?.role ?: st.role)) AssistantRappel.previent(ctx) else null,
                musique = if (kiosk) null else st.detectionMusique,
                resumeMessages = if (!kiosk && DeviceRules.healthTab(me?.role ?: st.role, wall)) work.igor.telephone.resume.ResumePrefs.messages(ctx) else null,
                accesNotifications = work.igor.telephone.actions.Abilities.listenerGranted(ctx),
                accueil = if (DeviceRules.modeTablette(roleMode, tablet)) Kiosk.etat(ctx) else null,
                // « Assistant prêt / pas prêt » : relu à chaque retour devant (onResume relance settingsTick).
                assistant = if (AssistantRegles.concerne(me?.role ?: st.role)) AssistantRappel.diagnostic(ctx) else null,
                vibrations = if (telephone) st.vibrations else null, montre = etatMontre,
                // « Retrouver ce téléphone » : le téléphone seulement (lui seul sonne deux minutes et montre « Je l'ai »).
                retrouver = if (telephone && DeviceRules.phoneActions(me?.role ?: st.role)) work.igor.commun.EtatRetrouver(
                    connexion = st.connection, position = work.igor.telephone.position.PositionPrefs(ctx).phonePosition,
                    toujours = work.igor.telephone.position.LocationAccess.any(ctx) && work.igor.telephone.position.LocationAccess.inBackground(ctx),
                    dndVoulu = st.leverNePasDeranger, dndAcces = NePasDeranger.acces(ctx), sdk = android.os.Build.VERSION.SDK_INT,
                ) else null,
            )
            SettingsView(info, SettingsActions(
                onLock = { m ->
                    when (m) {
                        LockMode.None -> if (!work.igor.commun.EcranAccueil.verrouRetirable(DeviceRules.modeTablette(roleMode, tablet), st.homeWanted)) say("Écran d'accueil allumé : la tablette garde un verrou. Éteignez d'abord l'écran d'accueil.") else { AppLock.setNone(ctx); settingsTick++; redessineAgendaWidget() }
                        LockMode.Code -> screen = Screen.NewCode
                        LockMode.Biometric -> AppLock.askBiometric(ctx, { AppLock.setBiometric(ctx); screen = Screen.Settings; settingsTick++; redessineAgendaWidget() }) { say(it) }
                    }
                },
                onConnection = { on ->
                    Connection.setEnabled(ctx, on)
                    if (on && !Notices.allowed(ctx)) askNotifications()
                    settingsTick++
                },
                onNotifications = { askNotifications() },
                onFullScreen = {
                    if (android.os.Build.VERSION.SDK_INT >= 34) open(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName")))
                },
                onAdmin = { if (IgorAdmin.active(ctx)) { IgorAdmin.remove(ctx); settingsTick++ } else open(IgorAdmin.ask(ctx)) },
                onHome = { on ->
                    // Sans verrou, n'importe quel passant sortirait de la tablette : le choix du code s'ouvre d'abord,
                    // puis l'écran d'accueil s'allume (NewCode).
                    when (work.igor.commun.EcranAccueil.geste(on, verrou = AppLock.mode(ctx) != LockMode.None)) {
                        work.igor.commun.GesteAccueil.ChoisirCode -> { accueilApresCode = true; screen = Screen.NewCode }
                        work.igor.commun.GesteAccueil.Allumer -> { Kiosk.setWanted(ctx, true); settingsTick++ }
                        work.igor.commun.GesteAccueil.Eteindre -> { Kiosk.setWanted(ctx, false); settingsTick++ }
                    }
                },
                // « En faire l'écran d'accueil » : Igor se propose à Android (l'alias « Accueil »), puis le réglage
                // d'Android où on le choisit ; sans verrou, le choix du code d'abord (NewCode reprend ensuite).
                onHomeChoice = {
                    when (work.igor.commun.EcranAccueil.geste(true, verrou = AppLock.mode(ctx) != LockMode.None)) {
                        work.igor.commun.GesteAccueil.ChoisirCode -> { accueilApresCode = true; screen = Screen.NewCode }
                        else -> { Kiosk.setWanted(ctx, true); settingsTick++; if (!Kiosk.ouvreReglage(ctx)) say("Ouvrez les réglages d'Android, « Applications par défaut », puis « Application d'accueil ».") }
                    }
                },
                onAndroid = { open(Intent(Settings.ACTION_SETTINGS)) },
                onFollowBrightness = { on -> Orders.setFollowBrightness(ctx, on) },
                onDisarm = if (me?.disarm == true) ({ startActivity(Intent(ctx, DisarmActivity::class.java)) }) else null,
                onAssistant = { open(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                onAssistantReminder = { on -> AssistantRappel.previent(ctx, on); settingsTick++ },
                onMusique = { d -> st.detectionMusique = d; settingsTick++ },
                onResumeMessages = { on ->
                    work.igor.telephone.resume.ResumePrefs.setMessages(ctx, on)
                    // Allumé sans l'accès : la page d'Android qui le donne (l'écouteur est celui d'Igor, déjà déclaré).
                    if (on && !work.igor.telephone.actions.Abilities.listenerGranted(ctx)) runCatching {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                    settingsTick++
                },
                onForget = onForget,
                onVibrations = { v -> st.vibrations = v; settingsTick++ },
                // Allumé sans l'accès « Ne pas déranger » : la page d'Android qui le donne (relu au retour, onResume).
                onLeverNePasDeranger = { on ->
                    st.leverNePasDeranger = on
                    if (on && !NePasDeranger.acces(ctx)) open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    settingsTick++
                },
                onBack = { screen = Screen.Board },
                onBoards = if (tablet) null else ({ screen = Screen.Boards }),
                onDevices = if (me?.admin == true && !wall) ({ screen = Screen.Devices }) else null,
                // Réglages d'Igor : le téléphone administrateur seulement, jamais la tablette ni l'autoradio.
                onReglages = if (DeviceRules.siteSettings(me?.role, me?.admin == true) && !wall) ({ screen = Screen.Reglages }) else null,
                // Réglages du cœur : la même règle (administrateur, ni tablette ni autoradio).
                onReglagesCoeur = if (DeviceRules.siteSettings(me?.role, me?.admin == true) && !wall) ({ screen = Screen.ReglagesCoeur }) else null,
                onModelesIa = if (DeviceRules.siteSettings(me?.role, me?.admin == true) && !wall) ({ screen = Screen.ModelesIa }) else null,
                // Mises à jour : le téléphone administrateur seulement, et seulement si le site les a (un site ancien ne dit rien).
                onMaj = if (DeviceRules.updates(me?.role, me?.admin == true) && me?.updates == true && !wall) ({ majDepuis = Screen.Settings; screen = Screen.Maj }) else null,
                // La montre (Igor Connect : installer, appairer, réglages) : le téléphone seulement, comme les onglets Santé et Sport.
                onMontre = if (DeviceRules.healthTab(info.role, wall)) ({ screen = Screen.Montre }) else null,
                onTrajets = if (!kiosk && DeviceRules.phoneActions(info.role)) ({ trajetsPlein = false; screen = Screen.Trajets }) else null,
                onApis = if (DeviceRules.siteSettings(me?.role, me?.admin == true) && !wall) ({ screen = Screen.Apis }) else null,
                onAbilities = if (!kiosk && DeviceRules.phoneActions(info.role)) ({ open(Intent(ctx, work.igor.telephone.actions.AbilitiesActivity::class.java)) }) else null,
            ), positionAndCar = {
                val senderStatus by PositionLink.senderStatus.collectAsState(PositionSender.Status.Off)
                val relayStatus by PositionLink.relayStatus.collectAsState(GpsRelay.Status.Off)
                PositionAndCarSection(
                    role = info.role, connection = info.connection,
                    position = { PositionSettings(senderStatus, onChange = { PositionLink.refresh() }) },
                    relay = { RelaySettings(relayStatus, onChange = { PositionLink.refresh() }) },
                )
            }, modeDegrade = { work.igor.telephone.horsligne.CleDegradeeSection(me?.role, me?.admin == true && !wall) },
                transportsFavoris = { if (!wall) TransportsFavorisSection(work.igor.telephone.widgets.MagasinFavorisApp.de(this@MainActivity)) },
                position = if (DeviceRules.sendsOwnPosition(info.role)) ({
                    val etat by PositionLink.senderStatus.collectAsState(PositionSender.Status.Off)
                    // La rubrique « Retrouver ce téléphone » dit aussi où en est la position : elle se relit.
                    PositionSettings(etat, onChange = { PositionLink.refresh(); settingsTick++ })
                }) else null)
        }
        // Les écrans à part du croquis 205 : ils s'ouvrent dans le socle, leur case de « Tout » est leur sortie.
        val part: work.igor.telephone.page205.PageSocle? = if (!telephone) null else {
            val t = work.igor.telephone.page205.Traits205; val ferme = { screen = Screen.Board }
            fun page(cle: String, titre: String, trait: work.igor.telephone.page205.Trait205, lueur: androidx.compose.ui.graphics.Color? = null, contenu: @Composable () -> Unit) =
                work.igor.telephone.page205.PageSocle("igor:part:$cle", titre, trait, lueurs.urgence ?: lueur, horsOnglets = true, retour = ferme) { contenu() }
            when (screen) {
                Screen.Meteo -> page("meteo", "Météo", t.nuage, androidx.compose.ui.graphics.Color(58, 96, 132)) { key(meteoLieu) { work.igor.telephone.meteo.MeteoPage(meteoLieu, onRetour = ferme) } }
                Screen.Settings -> page("reglages", "Réglages", t.reglages) { reglages() }
                Screen.Coeur -> {
                    val o = if (coeurDepart in OngletCoeur.visibles(me?.admin == true)) coeurDepart else OngletCoeur.FILS
                    val (titre, trait) = when (o) { OngletCoeur.FILS -> "Conversations" to t.bulle; OngletCoeur.MEMOIRE -> "Mémoire" to t.couches; OngletCoeur.RAPPELS -> "Rappels" to t.cloche; OngletCoeur.COUTS -> "Coûts" to t.depenses }
                    page("coeur:$o", titre, trait) { key(o) { CoeurPage(o, admin = me?.admin == true, onRetour = ferme, onNote = { id -> demandesCoeur.demander(OuvertureDemandee(Ouverture(work.igor.commun.Ouvre.Note(id), false))) }) } }
                }
                else -> null
            }
        }
        // Le homelab : le téléphone du propriétaire seulement. Gardé ici, dans l'écran déverrouillé, et nulle part ailleurs.
        val homelab = remember(me?.admin == true && telephone) { if (me?.admin == true && telephone) work.igor.telephone.page205.homelab.EtatHomelab(work.igor.telephone.page205.homelab.SourceSite(applicationContext), scope) else null }
        val ecranTelephone: @Composable (work.igor.commun.Board?) -> Unit = { b -> androidx.compose.runtime.CompositionLocalProvider(work.igor.telephone.page205.homelab.LocalHomelab provides homelab) {
            // Tant que le tableau n'est pas lu, sa page attend parmi celles de l'application.
            val attente = if (b != null) emptyList() else listOf(ExtraPage(ONGLET_MAISON, "Maison") { Waiting(problem) { House.reload(this@MainActivity) } })
            val reveils = remember {
                listOf(work.igor.telephone.page205.PageSocle(work.igor.telephone.page205.PAGE_REVEIL, "Réveil", work.igor.telephone.page205.Traits205.reveil, Color(185, 110, 60), horsOnglets = true) { visible ->
                    val suivi = work.igor.telephone.coeur.suisReveils()
                    work.igor.telephone.page205.PageReveil(suivi, envCourant, visible) { s -> work.igor.telephone.page205.lanceMinuteur(this@MainActivity, s)?.let(::dire) }
                })
            }
            val ailleurs = part == null && here != null && landing != null && here.board != landing?.board
            work.igor.telephone.page205.EcranTelephone(
                board = b, autre = if (ailleurs) shownBoard else null, courante = part?.cle ?: if (b == null) pageAttente else here?.view ?: b.tabs.firstOrNull()?.path ?: "",
                onPage = { p ->
                    if (part != null) { screen = Screen.Board; if (b == null) pageAttente = p else trail = landing?.let { Trail.of(Place(it.board, p)) } }
                    else if (b == null) pageAttente = p else trail = way?.at(p)
                }, retour = { trail = way?.back() }, env = env, fraicheur = if (b == null) work.igor.commun.Freshness.Live else freshness, avis = notice,
                appli = attente + pagesAppli, sorties = sorties, lueurs = lueurs, onDemander = { voletOuvert = true; startActivity(Intent(this@MainActivity, AskActivity::class.java)) }, barreVisible = !voletOuvert, retourActif = screen == Screen.Board && sheet == null,
                onAccueil = { p -> if (part != null) screen = Screen.Board; landing?.let { trail = Trail.of(Place(it.board, p)) } ?: run { pageAttente = p } },
                aPart = reveils + listOfNotNull(part),
                dessus = {
                    val lampe = sheet?.takeIf { !toutRegler && work.igor.telephone.page205.aSaFiche(states[it.entity]) }
                    FicheLampe(lampe, states[lampe?.entity], env.onCall, onTout = { toutRegler = true }, onFermer = { sheet = null })
                },
            )
        } }
        Column(Modifier.fillMaxSize().then(if (telephone) Modifier.fondSocle(lueurSocle) else Modifier.fondIgor()).then(exitCorner)) {
        if (texteBandeau != null) work.igor.telephone.horsligne.BandeauMaison(texteBandeau) { House.masqueBandeau() }
        Box(Modifier.weight(1f).fillMaxWidth().then(if (texteBandeau != null) Modifier.consumeWindowInsets(margesHaut()) else Modifier)) {
            val b = board
            // Croquis 176, le téléphone seulement : une page arrive par la droite (280 ms) et « retour » fait l'inverse (PageQuiGlisse) ;
            // sous la feuille d'options, l'écran recule un peu (320 ms). Rien si les animations sont supprimées.
            val enMouvement = !wall && autoradio == null
            val aCoteTot = wall && work.igor.commun.TableauTablette.feuilleACote(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.toFloat())
            val recul = work.igor.theme.partGlissante(if (enMouvement && !aCoteTot && sheet?.entity?.let(states::get)?.let { !telephone || toutRegler || !work.igor.telephone.page205.aSaFiche(it) } == true) 1f else 0f, work.igor.commun.theme.Mouvement.FEUILLE_MS)
            // La tablette : l'écran se floute sous la feuille ouverte à droite.
            val flou = work.igor.theme.partGlissante(if (aCoteTot && sheet?.entity?.let(states::get) != null) 1f else 0f, work.igor.commun.theme.Mouvement.ETAT_MS)
            PageQuiGlisse(if (part != null) Screen.Board else screen, if (part != null) 0 else profondeur(screen), actif = enMouvement, Modifier.fillMaxSize().then(if (aCoteTot) Modifier.floueSousFeuille { flou.value } else Modifier).graphicsLayer {
                val r = work.igor.commun.theme.Mouvement.echelleSousFeuille(recul.value)
                if (r != 1f) { scaleX = r; scaleY = r; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.3f) }
            }) { androidx.compose.runtime.CompositionLocalProvider(work.igor.theme.LocalFondPose provides true, work.igor.telephone.page205.LocalLueurSocle provides lueurSocle) {
            when {
                // Avant le tableau : les écrans de la voiture lisent la mémoire de l'application, ils marchent sans le site.
                autoradio != null && screen == Screen.Board -> work.igor.telephone.voiture.DemarrageAutoradioEcran(autoradio)
                // La tablette et le mur : l'attente d'avant (rien d'autre à y montrer).
                b == null && screen == Screen.Board && wall -> Waiting(problem) { House.reload(this@MainActivity) }
                b == null && (screen == Screen.Board || part != null) && telephone -> ecranTelephone(null)
                b == null && screen == Screen.Board -> BoardView(
                    // Aucun état montré ici : rien à dire de leur fraîcheur (la page Maison dit ce qui se passe).
                    SANS_TABLEAU, pageAttente, { pageAttente = it }, env, work.igor.commun.Freshness.Live, notice,
                    bottomBar = barreDuBas, fill = fills,
                    extraPages = listOf(ExtraPage(ONGLET_MAISON, "Maison") { Waiting(problem) { House.reload(this@MainActivity) } }) + pagesAppli,
                )
                tablet && screen == Screen.Board && b != null -> BoardView(b, landing?.view ?: "", {}, env, freshness, null, showTabs = false, fill = true, quiet = true, tablette = true,
                    // La tablette des vues imposées ne parle pas : sa barre n'a que ⏻ et l'heure.
                    bottomBar = { BarreTablette(onEteindre = Orders::voileManuel) })
                screen == Screen.Talk -> ConversationView(
                    lines, busy, recording, typed, { typed = it },
                    onSend = { val q = typed; typed = ""; scope.launch { House.talk.say(q, PiecesConversation.prends()) } },
                    onEye = { if (recording) stopRecording(scope) else askMicrophone() },
                    onBack = { LectureVoix.arrete(); screen = Screen.Board }, env = env, icons = b?.icons ?: emptyMap(),
                    extras = rememberExtrasConversation(::dire),
                    pieces = remember { work.igor.telephone.coeur.pieces.PiecesTelephone.actions(this@MainActivity) { t -> scope.launch { House.talk.say(t) } } },
                )
                screen == Screen.Settings && !telephone -> reglages()
                screen == Screen.Boards -> BoardsView(boardList, boardsProblem, here?.board, onOpen = { go(Go.Board(it.urlPath, null)) }, onBack = { screen = Screen.Settings })
                screen == Screen.NewCode -> NewCode(onDone = { choisi ->
                    if (work.igor.commun.EcranAccueil.allumerApresCode(accueilApresCode, choisi)) {
                        Kiosk.setWanted(this@MainActivity, true)
                        Kiosk.ouvreReglage(this@MainActivity)
                    }
                    accueilApresCode = false
                    settingsTick++
                    screen = Screen.Settings
                })
                screen == Screen.Devices -> DevicesPage(this@MainActivity, onBack = { screen = Screen.Settings }, onChooseLock = { screen = Screen.Settings })
                screen == Screen.Reglages -> ReglagesPage(this@MainActivity, onBack = { screen = Screen.Settings }, onChooseLock = { screen = Screen.Settings })
                screen == Screen.Maj -> MajPage(this@MainActivity, onBack = { screen = majDepuis }, onChooseLock = { screen = Screen.Settings })
                screen == Screen.Coeur && !telephone -> CoeurPage(coeurDepart, admin = me?.admin == true, onRetour = { screen = Screen.Board },
                    onNote = { id -> demandesCoeur.demander(OuvertureDemandee(Ouverture(work.igor.commun.Ouvre.Note(id), false))) })
                screen == Screen.Reveil -> ReveilPage(onRetour = { screen = Screen.Board })
                screen == Screen.ReglagesCoeur -> ReglagesCoeurPage(this@MainActivity, onRetour = { screen = Screen.Settings })
                screen == Screen.ModelesIa -> work.igor.telephone.coeur.ModelesIaPage(this@MainActivity, onRetour = { screen = Screen.Settings })
                screen == Screen.Montre -> work.igor.telephone.montre.MontrePage(onRetour = { screen = Screen.Settings })
                screen == Screen.Reconnues -> work.igor.telephone.musique.ReconnuesPage(onRetour = { screen = Screen.Board })
                screen == Screen.Bourse -> work.igor.telephone.bourse.BoursePage(onRetour = { screen = Screen.Board })
                screen == Screen.Trajets -> key(trajetsPlein, trajetsFin) { work.igor.telephone.voiture.TrajetsPage(trajetsPlein, onRetour = { screen = Screen.Settings }, finA = trajetsFin) }
                screen == Screen.Apis -> work.igor.telephone.coeur.ApisPage(onRetour = { screen = Screen.Settings })
                screen == Screen.Meteo && !telephone -> key(meteoLieu) { work.igor.telephone.meteo.MeteoPage(meteoLieu, onRetour = { screen = Screen.Board }) }
                telephone && b != null -> ecranTelephone(b)
                else -> (shownBoard ?: b)?.let { vu -> key(here?.board) { BoardView(
                    vu, here?.view ?: vu.tabs.firstOrNull()?.path ?: "", { v -> trail = way?.at(v) }, env, freshness, notice,
                    onBack = if (way?.canGoBack == true) ({ trail = way.back() }) else null,
                    fill = fills,
                    quiet = wall,
                    // La tablette de rôle : les tuiles sur tout l'écran, l'heure en bas.
                    tablette = wall,
                    // Les onglets Santé et Sport (la montre), après le premier onglet du tableau d'accueil : le téléphone
                    // seulement, jamais la tablette, le mur ni l'autoradio.
                    // Agenda et Notes ensuite, avec les droits des onglets du cœur (PagesTableau).
                    extraPages = if (here == null || here.board == landing?.board) pagesAppli else emptyList(),
                    bottomBar = barreDuBas,
                ) } }
            }
            } }
            // Igor n'est plus l'assistant d'Android alors qu'il l'a été : le message, par-dessus (AssistantRappel.kt).
            AssistantRappelMessage(me?.role ?: Store(applicationContext).role, Modifier.align(Alignment.TopCenter))
            // The long press: the options, over the board.
            LaunchedEffect(sheet == null) { if (sheet == null) toutRegler = false }
            // (Une lampe sur le téléphone : sa fiche, dessinée au-dessus de la page ; cette feuille ne vient que si on la demande.)
            val fiche = telephone && screen == Screen.Board && !toutRegler && work.igor.telephone.page205.aSaFiche(sheet?.entity?.let(states::get))
            val spec = sheet.takeIf { !fiche }
            val st = spec?.entity?.let(states::get)
            // La tablette : la feuille s'ouvre à droite, par-dessus les tuiles floutées, et se ferme seule ; dès que l'écran
            // est assez large ; sinon, et sur le téléphone, la feuille du bas.
            val aCote = wall && work.igor.commun.TableauTablette.feuilleACote(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.toFloat())
            if (aCote) OptionsACote(spec, st, onFermer = { sheet = null },
                onSources = { visibles -> st?.let { House.sourcesAffichees(this@MainActivity, it.entityId, visibles) } ?: work.igor.commun.Outcome.Failed("") },
                others = states::get) { call -> scope.launch { House.run(this@MainActivity, call) } }
            else {
                // Croquis 176 : la feuille de verre monte du bas et l'écran derrière s'assombrit, en 320 ms (rien si les
                // animations sont supprimées).
                val sansAnim = work.igor.theme.animationsReduites()
                val dFeuille = work.igor.commun.theme.Mouvement.FEUILLE_MS
                androidx.compose.animation.AnimatedVisibility(st != null, enter = fadeIn(work.igor.theme.mouvementOuRien(dFeuille, sansAnim)), exit = fadeOut(work.igor.theme.mouvementOuRien(dFeuille, sansAnim))) {
                    Box(Modifier.fillMaxSize().background(Color(0x990C0B0A)).clickable(interactionSource = null, indication = null) { sheet = null })
                }
                androidx.compose.animation.AnimatedVisibility(st != null, modifier = Modifier.align(Alignment.BottomCenter),
                    enter = slideInVertically(work.igor.theme.mouvementOuRien(dFeuille, sansAnim)) { it }, exit = slideOutVertically(work.igor.theme.mouvementOuRien(dFeuille, sansAnim)) { it }) {
                    if (st != null) Box(Modifier.clickable(interactionSource = null, indication = null) {}) {
                        OptionsPanel(spec, st, onSources = { visibles -> House.sourcesAffichees(this@MainActivity, st.entityId, visibles) }, others = states::get) { call ->
                            scope.launch { House.run(this@MainActivity, call) }
                        }
                    }
                }
            }
            // La fiche d'une musique reconnue et son bandeau (« Annuler ») : par-dessus le tableau et la page.
            if (!wall && autoradio == null) HoteReconnues()
            // Le retour à la maison sur le mur (M2) : le tracé seul, plein écran, 5 min ; touché, fermé. La tablette seulement.
            val retour by RetourMurTablette.trace.collectAsState()
            retour?.takeIf { kiosk }?.let { RetourMurVue(it) { RetourMurTablette.ferme() } }
        }
        }
        // La clé retirée : par-dessus tout, plein écran, l'œil seul ; aucune tuile, aucune action (tout toucher est pris).
        if (verrouillee) MaisonVerrouillee()
    }

    @Composable
    private fun NewCode(onDone: (choisi: Boolean) -> Unit) {
        var first by remember { mutableStateOf<String?>(null) }
        var typed by remember { mutableStateOf("") }
        var message by remember { mutableStateOf<String?>(null) }
        BackHandler { onDone(false) }
        CodePad(
            title = if (first == null) "Choisissez un code" else "Le même, encore une fois",
            typed = typed, length = null, message = message ?: "4 à 8 chiffres, puis « valider ».",
            onDigit = { d -> if (typed.length < 8) typed += d },
            onErase = { typed = typed.dropLast(1) },
            onOk = {
                when {
                    !work.igor.commun.LockRules.validCode(typed) -> message = "4 à 8 chiffres."
                    first == null -> { first = typed; typed = ""; message = null }
                    first != typed -> { first = null; typed = ""; message = "Les deux codes diffèrent : recommencez." }
                    else -> { val code = typed; lifecycleScope.launch { withContext(Dispatchers.Default) { AppLock.setCode(this@MainActivity, code) }; redessineAgendaWidget(); onDone(true) } }
                }
            },
        )
    }

    private fun button(b: ButtonSpec, scope: kotlinx.coroutines.CoroutineScope, openSite: () -> Unit, say: (String) -> Unit) {
        when (val a = b.action) {
            is ButtonAction.Service -> scope.launch {
                val c = House.client(this@MainActivity) ?: return@launch
                val r = try { c.service(a.service, a.entities, a.data ?: emptyMap<String, Any?>()) } catch (e: Exception) { Outcome.Failed(e.message ?: "Le site ne répond pas.") }
                if (r is Outcome.Failed) { Haptics.refused(window.decorView); say(r.reason) }
            }
            else -> openSite()
        }
    }

    private fun askMicrophone() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startRecording()
        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun startRecording() {
        try {
            recorder.start { stopRecording(lifecycleScope) }
            recording = true
            work.igor.theme.Retour(window.decorView).allume() // Igor écoute.
            // The end of the sentence is heard: sent without touching again (one watcher at a time).
            silenceWatch?.cancel()
            silenceWatch = lifecycleScope.launch {
                val silence = work.igor.commun.Silence()
                val t0 = android.os.SystemClock.elapsedRealtime()
                while (recording) {
                    delay(100)
                    when (silence.feed(recorder.amplitude(), android.os.SystemClock.elapsedRealtime() - t0)) {
                        work.igor.commun.Silence.Verdict.Go -> {}
                        work.igor.commun.Silence.Verdict.Done -> stopRecording(lifecycleScope)
                        work.igor.commun.Silence.Verdict.Nothing -> { recorder.stopQuietly(); recording = false; House.talk.heardNothing() }
                    }
                }
            }
        } catch (_: Exception) {
            recording = false
        }
    }

    private fun stopRecording(scope: kotlinx.coroutines.CoroutineScope) {
        recording = false
        silenceWatch?.cancel()
        val audio = recorder.stop() ?: return
        work.igor.theme.Retour(window.decorView).eteint() // La phrase est prise.
        scope.launch { House.talk.spoken(audio, Recorder.MIME) }
    }

    companion object { const val EXTRA_TALK = "igor.parler" }
}

/** La page d'attente du tableau, parmi les pages de l'application : un tableau sans vue, son nom suffit. */
internal const val ONGLET_MAISON = "igor:maison"
internal val SANS_TABLEAU = work.igor.commun.Board("Igor", emptyList(), emptyMap())

/** « Maison verrouillée · remettez la clé » : l'œil d'Igor, plein écran, rien d'autre ; disparaît dès que /me ne le dit plus. */
@Composable
internal fun MaisonVerrouillee() {
    Column(
        Modifier.fillMaxSize().fondIgor().clickable(interactionSource = null, indication = null) {}
            .semantics(mergeDescendants = true) {}.padding(28.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Eye(96.dp)
        Text("Maison verrouillée", style = TextStyle(fontFamily = Barlow, color = IgorColors.texte, fontSize = 26.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
            modifier = Modifier.padding(top = 28.dp))
        Text("Remettez la clé", style = TextStyle(fontFamily = Barlow, color = IgorColors.pale, fontSize = 18.sp), modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
internal fun Waiting(problem: String?, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize().margeBas().padding(28.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
        Eye(56.dp)
        Text(problem ?: "Lecture du tableau…", style = TextStyle(fontFamily = Barlow, color = if (problem != null) IgorColors.ambre else IgorColors.pale, fontSize = 17.sp), modifier = Modifier.padding(top = 18.dp))
        if (problem != null) Text("Réessayer", style = TextStyle(fontFamily = Barlow, color = IgorColors.texte, fontSize = 16.sp),
            modifier = Modifier.padding(top = 18.dp).verre(20.dp).clickable(onClick = onRetry).padding(horizontal = 18.dp, vertical = 12.dp))
    }
}
