package work.igor.telephone

import android.Manifest
import work.igor.commun.musique.DetecteurMusique
import work.igor.commun.musique.SonClasse
import work.igor.voiture.ecrans.parler.DetectionMusique
import work.igor.voiture.ecrans.parler.MethodeMicro
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import work.igor.commun.VoiceLevel
import work.igor.voiture.ecrans.parler.SpecPaupiere
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.DeviceRules
import work.igor.commun.Silence
import work.igor.commun.musique.DemandeMusique
import work.igor.telephone.voiture.Autoradio
import work.igor.telephone.voiture.FocusMusique

/**
 * The bottom panel, over whatever application is open (croquis 50, A): a
 * transparent activity, so Android keeps the other application behind it.
 * Opened by the assistant's gesture (Igor chosen as the phone's assistant),
 * the widget « Parler à Igor », the quick settings tile and the icon's
 * shortcut. The voice is recorded and transcribed by the site; the question
 * joins the conversation of the application.
 */
private val SPRING_ROOM = 16.dp

class AskActivity : ComponentActivity() {
    private var state by mutableStateOf<AskState>(AskState.Listening(""))
    /** « Musique entendue » (croquis 83) : lu à l'ouverture du volet. */
    private val detection by lazy { runCatching { Store(applicationContext).detectionMusique }.getOrDefault(DetectionMusique.DEPART) }
    /**
     * Sur l'autoradio, le micro suit son réglage ([EnregistreurAutoradio], dont `media` écoute les morceaux). Sur le
     * téléphone aussi depuis la demande 13 : `AudioRecord` d'abord (le texte en direct et l'oreille de la musique
     * l'entendent), `MediaRecorder` en secours s'il ne s'ouvre pas.
     */
    private val autoradioMicro: EnregistreurAutoradio? by lazy { EnregistreurAutoradio(applicationContext) }
    /** Le micro en direct de l'écoute en cours (demande 13) : le texte qui s'écrit ; null : l'enregistrement entier. */
    private var direct: DirectMicro? = null
    /** Une voix a été entendue pendant l'écoute en cours : un direct muet passe alors au secours. */
    private var voixEntendue = false
    /** `MediaRecorder` : la voix du téléphone, et l'écoute d'un morceau partout. */
    private val recorder: Recorder by lazy { autoradioMicro?.media ?: Recorder(applicationContext) }
    /** La voix : celle de l'autoradio, ou [recorder] sur le téléphone. */
    private val micro: EnregistreurVoix get() = autoradioMicro ?: recorder
    private var closing: Job? = null
    /** La fin du volet se joue ([ferme]). */
    private var fin by mutableStateOf(false)
    /** Le verre fumé du volet : flouté si l'appareil le permet, presque plein sinon (croquis 183). */
    private var palier by mutableStateOf(work.igor.commun.theme.PalierVerre.Plein)
    private var verre: VerreFenetre? = null
    /** Qui parle : Igor ne dit sa réponse que si la question a été dite au micro ([ParoleReponse]). */
    private val parole = ParoleReponse()
    private val voix by lazy { VoixReponse(applicationContext, lifecycleScope) }
    private var listening: Job? = null
    /** La musique du téléphone : en pause pendant l'écoute et la réflexion, rendue ensuite ([VoixReponse] prend le sien pour parler). */
    private val focusMusique by lazy { FocusMusique.android(applicationContext) }
    /** « Partager → Igor » : le texte partagé, posé dans la question à relire (jamais envoyé seul). */
    private var shared: String? = null
    /** L'autoradio : la voix seulement (jamais de clavier), son micro et ses seuils (voir [Micro]). */
    private var attendre = false
    private val autoradio by lazy { DeviceRules.car(Store(applicationContext).role) }
    /** Le téléphone : le volet est une carte posée au-dessus de la page (croquis 205) ; ailleurs, il tient tout le bas. */
    private val carte by lazy { val s = Store(applicationContext); !autoradio && !DeviceRules.modeTablette(s.role, s.vues) }
    /** L'écran entier (dp), dont la carte prend ses mesures : sa fenêtre à elle ne fait que sa taille. */
    private var ecran by mutableStateOf(androidx.compose.ui.unit.DpSize.Zero)

    private fun placeVolet(): work.igor.telephone.page205.PlaceVolet {
        val c = resources.configuration; val d = resources.displayMetrics.density
        // La barre de geste d'Android, sous la carte.
        val barre = if (android.os.Build.VERSION.SDK_INT >= 30) windowManager.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.navigationBars()).bottom / d
        else resources.getIdentifier("navigation_bar_height", "dimen", "android").let { if (it != 0) resources.getDimensionPixelSize(it) / d else 0f }
        return work.igor.telephone.page205.PlaceVolet.de(c.screenWidthDp.toFloat(), barre)
    }

    /** La fenêtre prend la taille de la carte, à sa place. Quand on écrit, elle descend jusqu'au clavier. */
    private fun poseCarte() {
        val c = resources.configuration; val d = resources.displayMetrics.density; val p = placeVolet()
        ecran = androidx.compose.ui.unit.DpSize(androidx.compose.ui.unit.Dp(c.screenWidthDp.toFloat()), androidx.compose.ui.unit.Dp(c.screenHeightDp.toFloat()))
        window.setGravity(android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL)
        window.setLayout(Math.round(p.largeur * d), android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        val bas = if (state is AskState.Typing) 0 else Math.round(p.bas * d)
        if (window.attributes.y != bas) window.attributes = window.attributes.also { it.y = bas }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        // Plié, déplié, tourné : la carte reprend sa place.
        if (carte && Store(applicationContext).saved != null) poseCarte()
    }

    /** Ouvert par « Reconnaître une musique » : on écoute la musique, pas une phrase. */
    private var reconnait = false
    /** Demandé pendant que le volet se fermait : il se rouvre, une fois fermé. */
    private var rouvre = false
    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) ecoute() else state = Micro.repli(autoradio, "Le micro n'est pas autorisé pour Igor.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Store(applicationContext).saved == null) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
            return
        }
        House.client(this)
        shared = intent?.getStringExtra(EXTRA_SHARED)
        reconnait = prendReconnaissance()
        attendre = prendAttente()
        // No veil: the window is the panel only, at the bottom; the application behind stays as it is,
        // and a touch elsewhere goes to it and closes the panel.
        window.setGravity(android.view.Gravity.BOTTOM)
        window.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or android.view.WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH)
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        val densite = resources.displayMetrics.density
        if (carte) poseCarte()
        verre = VerreFenetre(window, (if (carte) placeVolet().rayon else ARRONDI_VOLET.value) * densite).also { v -> palier = v.ouvre { palier = it } }
        val reduit = mouvementsReduits(this)
        poseIgor {
            val ecrit = state is AskState.Typing
            LaunchedEffect(ecrit) { if (carte) poseCarte() }
            val voice by Recorder.level.collectAsState()
            AskVolet(
                state, voice,
                seuil = Micro.seuil(autoradio), reduit = reduit, clavier = !autoradio,
                ecran = if (carte) ecran else null,
                onDiscussion = { startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_TALK, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish() },
                // Écrire : le volet ne se retire plus de lui-même.
                onTyped = { closing?.cancel(); state = AskState.Typing(it) },
                onSend = { (state as? AskState.Typing)?.text?.takeIf { it.isNotBlank() }?.let(::ask) },
                onListen = { if (state is AskState.Listening) send() else start() },
                onKeyboard = ::typeInstead,
                onTouch = { closing?.cancel() },
                onDragDown = ::ferme,
                fin = fin,
                onFini = { finish(); if (rouvre) { rouvre = false; reconnait(applicationContext) } },
                palier = palier,
                onFlou = { dp -> verre?.floute(Math.round(dp * densite)) },
                // Un appui seulement : le morceau se joue dans la page Musique d'Igor (le volet se retire en passant derrière).
                onOuvrir = { n -> work.igor.telephone.musique.OuvrirAvecIgor.ouvre(this, n); ferme() },
                // Les pièces d'Igor sous la réponse : un toucher garde le volet ouvert ; ✦ et réponses partent comme une question tapée.
                pieces = remember { work.igor.telephone.coeur.pieces.PiecesTelephone.actions(applicationContext) { t -> closing?.cancel(); ask(t) } },
            )
        }
        // L'écoute et la réflexion finies : la musique du téléphone reprend.
        lifecycleScope.launch { androidx.compose.runtime.snapshotFlow { state }.collect { if (state !is AskState.Listening && state !is AskState.Thinking) focusMusique.aucun() } }
        start()
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.action == android.view.MotionEvent.ACTION_OUTSIDE) { ferme(); return true }
        return super.onTouchEvent(event)
    }

    /**
     * Le volet se ferme de lui-même, glissé vers le bas ou touché à côté : la voix se tait, l'écoute s'arrête, et la fin
     * « téléphone » de la fente se joue (croquis 74, 2.1 : la paupière se ferme, le trait descend vers la barre de geste),
     * puis l'activité s'en va.
     */
    private fun ferme() {
        if (fin) return
        closing?.cancel()
        if (parole.fermeture()) voix.coupe()
        listening?.cancel()
        micro.stopQuietly()
        annuleDirect()
        focusMusique.aucun()
        fin = true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Déjà en train de se fermer : la fin va à son terme (un nouvel appel rouvrira le volet).
        val musiqueVoulue = prendReconnaissance()
        if (fin) { rouvre = musiqueVoulue; return }
        intent.getStringExtra(EXTRA_SHARED)?.let { shared = it }
        reconnait = musiqueVoulue
        attendre = prendAttente()
        // Opened again while shown: listen again, unless Igor is answering.
        if (state !is AskState.Thinking) start()
    }

    private fun start() {
        closing?.cancel()
        // Une nouvelle écoute : la voix d'Igor se tait.
        if (parole.ecoute()) voix.coupe()
        // Never on a locked phone: unlocked first, then it listens.
        val keyguard = getSystemService(KEYGUARD_SERVICE) as android.app.KeyguardManager
        if (keyguard.isKeyguardLocked) {
            keyguard.requestDismissKeyguard(this, object : android.app.KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() { start() }
                override fun onDismissCancelled() { finish() }
                override fun onDismissError() { finish() }
            })
            return
        }
        // Igor's own lock, when chosen: opened in the application, then the conversation there.
        if (AppLock.mustAsk(this)) {
            startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_TALK, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
            return
        }
        shared?.let { state = AskState.Typing(it); shared = null; return }
        // Ouvert par une autre application (AssistActivity) : pas de micro sans un toucher.
        if (attendre) { attendre = false; state = AskState.Failed(null, TOUCHEZ); return }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) ecoute()
        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun ecoute() { if (reconnait) { reconnait = false; musique("") } else listen() }

    private fun listen() {
        listening?.cancel()
        val a = autoradioMicro
        // L'oreille de la musique (croquis 83) : nourrie par le micro, lue ici toutes les 100 ms.
        val sons = java.util.concurrent.ConcurrentLinkedQueue<SonClasse>()
        val oreille = if (a != null && detection.analyse) OreilleMusique(applicationContext) { sons.add(it) } else null
        a?.oreille = oreille
        // Le texte en direct (demande 13). Le site a dit il y a peu qu'il n'a pas de temps réel : sur le téléphone,
        // l'enregistrement d'avant (AAC, huit fois plus léger que le WAV), sauf si l'oreille de la musique en a besoin.
        annuleDirect()
        val nonRegle = DirectMicro.nonRegle()
        if (a != null && !autoradio) a.methode = if (nonRegle && !detection.analyse) MethodeMicro.MediaRecorder else MethodeMicro.Automatique
        val d = if (a != null && !nonRegle) runCatching { DirectMicro.ouvre(applicationContext) }.getOrNull() else null
        // Le robinet avant le micro : le début de la parole n'est pas perdu.
        if (a != null) d?.branche(a)
        voixEntendue = false
        focusMusique.ecoute()
        try {
            when {
                a != null && autoradio -> a.start(Autoradio.reglageMicro(applicationContext)) { send() }
                a != null -> a.start(Micro.sources(autoradio = false)) { send() }
                else -> recorder.start(Micro.sources(autoradio = false)) { send() }
            }
        } catch (_: Exception) {
            d?.annule()
            a?.oreille = null
            oreille?.ferme()
            focusMusique.aucun()
            state = Micro.repli(autoradio, "Le micro ne répond pas.")
            return
        }
        // MediaRecorder a pris la main : pas de direct, l'onde seule, le texte à la fin.
        direct = if (d != null && a?.direct == true) d else { d?.annule(); null }
        work.igor.theme.Retour(window.decorView).allume() // Igor écoute.
        state = AskState.Listening("")
        listening = lifecycleScope.launch {
            // Seulement la sienne : une écoute relancée par-dessus a déjà posé la nouvelle oreille.
            try { ecouteJusquAuBout(a, sons) } finally { if (a?.oreille === oreille) a?.oreille = null; oreille?.ferme() }
        }
    }

    /** L'écoute, jusqu'à la fin de la phrase ; ou, 2 s de musique sans voix ([DetecteurMusique]), la bascule sur le morceau. */
    private suspend fun ecouteJusquAuBout(a: EnregistreurAutoradio?, sons: java.util.Queue<SonClasse>) {
        run {
            val silence = Micro.silence(autoradio)
            val detecteur = DetecteurMusique()
            val t0 = SystemClock.elapsedRealtime()
            while (micro.recording) {
                delay(100)
                var bascule = false
                while (true) { val son = sons.poll() ?: break; if (detecteur.lit(son)) bascule = true }
                if (bascule && detection.bascule && a?.analysable == true) {
                    // Rien de ce qui a été entendu ne part : seul l'extrait du morceau, comme « C'est quoi cette chanson ? ».
                    micro.stopQuietly()
                    annuleDirect()
                    parole.envoiParLaVoix()
                    musique("")
                    return
                }
                // Ce qui est compris jusqu'ici s'écrit sous l'œil.
                val compris = (direct?.etat?.value as? work.igor.commun.EtatDictee.Ecoute)?.texte ?: ""
                (state as? AskState.Listening)?.let { if (it.partial != compris) state = it.copy(partial = compris) }
                if (detection == DetectionMusique.Essai) detecteur.dernierSon?.let { son ->
                    val e = DetecteurMusique.essai(son)
                    (state as? AskState.Listening)?.let { if (it.essai != e) state = it.copy(essai = e) }
                }
                val verdict = silence.feed(micro.amplitude(), SystemClock.elapsedRealtime() - t0)
                voixEntendue = silence.entendu
                when (verdict) {
                    Silence.Verdict.Go -> {}
                    Silence.Verdict.Done -> { send(); return }
                    Silence.Verdict.Nothing -> { micro.stopQuietly(); annuleDirect(); state = Micro.repli(autoradio, "Je n'ai rien entendu."); return }
                }
            }
        }
    }

    /** Le direct de l'écoute en cours n'envoie plus rien (rien ne part, la session du site est fermée). */
    private fun annuleDirect() {
        direct?.annule()
        direct = null
    }

    /** Le bouton clavier : l'écoute s'arrête (rien d'enregistré n'est envoyé), le champ s'ouvre avec le clavier. */
    private fun typeInstead() {
        if (autoradio) return
        closing?.cancel()
        if (parole.clavier()) voix.coupe()
        listening?.cancel()
        micro.stopQuietly()
        annuleDirect()
        state = AskState.Typing("")
    }

    /** The sentence is over: to the site, transcribed, then asked. */
    private fun send() {
        listening?.cancel()
        // Le micro s'arrête d'abord : son fil de lecture a alors tout donné au direct.
        val d = direct
        direct = null
        val audio = micro.stop() ?: run { d?.annule(); state = Micro.repli(autoradio, "C'était trop court."); return }
        work.igor.theme.Retour(window.decorView).eteint() // La phrase est prise.
        // Dite au micro : la réponse sera dite à voix haute.
        parole.envoiParLaVoix()
        state = AskState.Thinking((state as? AskState.Listening)?.partial?.ifBlank { null } ?: "…")
        lifecycleScope.launch {
            // « C'est quoi cette chanson ? » : le téléphone répond lui-même (MusiqueAsk) ; rien ne part à Igor.
            var entendue = ""
            val avant = House.talk.lines.value.size
            val prend = { t: String -> DemandeMusique.est(t).also { if (it) entendue = t } }
            // Le texte du direct ; sans lui (MediaRecorder), l'enregistrement entier transcrit comme avant.
            val musique = if (d != null) House.talk.entendu(prend) { d.termine(voixEntendue) } else House.talk.spoken(audio, micro.mime, prend)
            if (musique) musique(entendue) else show(avant, dite = true)
        }
    }

    /** La question de musique, dite ou tapée : la réponse suit la règle de la voix ([ParoleReponse]). */
    private fun musique(question: String) {
        // Croquis 83 : le disque tourne, l'égaliseur suit le micro ; puis « Je cherche le morceau… ».
        focusMusique.aucun()
        state = AskState.Musique()
        // Dans [listening] : fermer le volet arrête l'écoute, et rien n'est envoyé.
        listening = lifecycleScope.launch {
            val r = MusiqueAsk.repond(applicationContext, recorder, autoradio) { state = AskState.Musique(cherche = true) }
            // Rangé dans les musiques reconnues : la carte de l'onglet Musique le met en avant et se relit.
            r.reconnue?.let(work.igor.telephone.musique.ReconnuesTel::reconnue)
            montre(AskState.Answered(question, r.phrase, emptyList(), deezer = r.deezer))
        }
    }

    private fun ask(question: String) {
        // Tapée : la réponse s'affiche sans voix (mais l'assistant est « que du vocal » : le style de la voix, court).
        if (parole.envoiAuClavier()) voix.coupe()
        if (DemandeMusique.est(question)) { musique(question); return }
        state = AskState.Thinking(question)
        lifecycleScope.launch {
            val avant = House.talk.lines.value.size
            House.talk.say(question, voix = true)
            show(avant, dite = false)
        }
    }

    /**
     * La réponse à la question posée : seules les lignes ajoutées depuis [avant] comptent (la conversation est partagée
     * avec l'application, une vieille réponse ne doit jamais relancer quoi que ce soit). [dite] : la question a été dite
     * au micro.
     */
    private fun show(avant: Int, dite: Boolean) {
        val nouvelles = House.talk.lines.value.drop(avant)
        val answer = nouvelles.lastOrNull { !it.fromMe }
        val question = nouvelles.firstOrNull { it.fromMe }?.text
        // Une autre façon de le demander (« tu sais ce que c'est, ce son ? ») : Igor a compris qu'il faut écouter (la
        // puce `musique`) ; le même déroulé que la liste fixe, au lieu de montrer « J'écoute. ». Seulement pour une
        // question dite au micro : tapée, le micro ne s'ouvre pas sans un geste de plus.
        if (answer != null && !answer.failed && answer.ecouteMusique) {
            if (dite) musique(question ?: "") else montre(AskState.Answered(question ?: "", ECOUTE_AU_MICRO, emptyList()))
            return
        }
        montre(when {
            answer == null -> Micro.repli(autoradio, "Igor n'a pas répondu.")
            answer.failed -> AskState.Failed(question, answer.text)
            else -> AskState.Answered(question ?: "", answer.text, answer.done, degrade = answer.degrade, modele = answer.modele, composition = answer.composition)
        })
        if (answer?.done?.isNotEmpty() == true) lifecycleScope.launch { WidgetData.refreshAll(applicationContext) }
    }

    /** La réponse montrée, dite si la question l'a été, puis le volet se retire. */
    private fun montre(s: AskState) {
        state = s
        // La voix d'Igor, seulement si la question a été dite au micro.
        val dite = voix.dit(parole.aDire(state))
        // The panel withdraws by itself once read (and heard), unless it is touched.
        // Avec « Ouvrir avec Igor » : le temps de le toucher.
        val lu = if ((s as? AskState.Answered)?.deezer != null || (s as? AskState.Answered)?.composition?.vide == false) 15_000L else 9_000L
        closing = lifecycleScope.launch { dite?.join(); delay(lu); ferme() }
    }

    companion object {
        const val TOUCHEZ = "Touchez pour parler."
        /** La puce `musique` après une question tapée : le micro ne s'ouvre pas tout seul. */
        const val ECOUTE_AU_MICRO = "Pour que j'écoute la musique, touchez l'œil et demandez-le à voix haute."
        /** Posé par [AssistActivity] juste avant d'ouvrir le volet pour une autre application (heure d'horloge système). */
        @Volatile var attendreToucher: Long = 0L
        private fun prendAttente(): Boolean {
            val a = attendreToucher
            attendreToucher = 0L
            return a != 0L && android.os.SystemClock.elapsedRealtime() - a < 5_000
        }
        /** Le texte partagé par [work.igor.telephone.actions.ShareActivity] (l'activité n'est pas exportée : seule l'application le pose). */
        const val EXTRA_SHARED = "igor.partage"

        /** Demandé par la page Musique ; gardé ici, jamais dans l'intention : le micro ne s'ouvre pas sur la demande d'une autre application. */
        private var aReconnaitre = 0L
        private fun prendReconnaissance(): Boolean { val a = aReconnaitre; aReconnaitre = 0L; return a != 0L && android.os.SystemClock.elapsedRealtime() - a < 5_000 }
        /** Écoute la musique qui passe autour, tout de suite. */
        fun reconnait(ctx: android.content.Context) { aReconnaitre = android.os.SystemClock.elapsedRealtime(); ctx.startActivity(Intent(ctx, AskActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    override fun onDestroy() {
        verre?.ferme()
        super.onDestroy()
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION") overridePendingTransition(0, android.R.anim.fade_out)
    }

    override fun onStop() {
        // Out of sight, it stops listening, nothing recorded is kept, and the panel is gone:
        // coming back (the phone unlocked hours later) never finds it open past Igor's lock.
        listening?.cancel()
        micro.stopQuietly()
        annuleDirect()
        // Out of sight (the screen off, another application): Igor's voice stops too.
        parole.fermeture()
        voix.ferme()
        focusMusique.aucun()
        super.onStop()
        if (!isChangingConfigurations) finish()
    }
}

/**
 * Ce que montre la fenêtre de [AskActivity] : le volet qui monte avec son ressort (croquis 53, A), la fente de l'écoute
 * ([AskPanel], croquis 74, 2.1) et, quand il se ferme ([fin]), la fin « téléphone » : la paupière se ferme, le trait
 * descend vers la barre de geste pendant que le volet s'efface ([FinVoletOverlay]), puis [onFini]. [finFige] : une image
 * de la fin à cet instant (les captures).
 */
@Composable
internal fun AskVolet(
    state: AskState,
    voice: VoiceLevel,
    seuil: Float,
    reduit: Boolean,
    clavier: Boolean,
    onTyped: (String) -> Unit,
    onSend: () -> Unit,
    onListen: () -> Unit,
    onKeyboard: () -> Unit,
    onTouch: () -> Unit,
    onDragDown: () -> Unit,
    fin: Boolean = false,
    onFini: () -> Unit = {},
    finFige: Long? = null,
    onOuvrir: (String) -> Unit = {},
    pieces: work.igor.telephone.coeur.pieces.ActionsPieces = work.igor.telephone.coeur.pieces.ActionsPieces(),
    /** Ce que l'appareil sait flouter derrière la fenêtre ; [onFlou] : le rayon voulu (dp), à chaque changement. */
    palier: work.igor.commun.theme.PalierVerre = work.igor.commun.theme.PalierVerre.Plein,
    onFlou: (Float) -> Unit = {},
    /** La carte du téléphone (croquis 205), mesurée sur cet écran ; null : le volet qui tient tout le bas. */
    ecran: androidx.compose.ui.unit.DpSize? = null,
    onDiscussion: (() -> Unit)? = null,
    /** Le verre à cet instant, pour les captures (0 : plein, 1 : translucide). */
    verreFige: Float? = null,
) {
    val still = LocalInspectionMode.current
    // « Le ressort » (croquis 53, A): the panel rises, goes a little past its place, and settles.
    val lift = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (lift.value < 1f) lift.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 380f)) }
    // Croquis 183 : Android floute toute la fenêtre, à sa place. Le verre ne glisse donc pas : il apparaît là où il sera, son
    // flou avec lui dès la première image (retour du 23 décembre : le flou arrivait une demi-seconde après), et c'est son
    // contenu qui monte avec le ressort. Sans flou, le volet entier monte, comme avant.
    val flou = palier == work.igor.commun.theme.PalierVerre.Flou
    val entree = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!still) entree.animateTo(1f, androidx.compose.animation.core.tween(if (reduit) 0 else work.igor.commun.theme.VerreAssistant.POSE_MS))
    }
    val floute by androidx.compose.runtime.rememberUpdatedState(flou)
    fun teinte() = verreFige ?: if (floute) 1f else 0f
    // Le centre de l'œil et le coin de ce dessin, dans la fenêtre : la fin part de l'œil, dans ce dessin.
    var oeil by remember { mutableStateOf<Offset?>(null) }
    var origine by remember { mutableStateOf(Offset.Zero) }
    var finMs by remember { mutableLongStateOf(0L) }
    val diametre = ecran?.let { androidx.compose.ui.unit.Dp(66f * work.igor.commun.ecran.MesuresCroquis.unite(it.width.value)) } ?: OEIL
    val enFin = fin || finFige != null
    val t = finFige ?: finMs
    // Pendant la fin, le volet s'efface à mesure que le trait descend (en fondu, si les animations sont supprimées).
    val opacite = when {
        !enFin -> 1f
        reduit -> 1f - (t.toFloat() / SpecPaupiere.REDUIT_DUREE).coerceIn(0f, 1f)
        else -> 1f - SpecPaupiere.descente(t)
    }
    val presence by androidx.compose.runtime.rememberUpdatedState(opacite)
    val dis by androidx.compose.runtime.rememberUpdatedState(onFlou)
    LaunchedEffect(Unit) { androidx.compose.runtime.snapshotFlow { work.igor.commun.theme.VerreAssistant.rayon(if (floute) entree.value else 0f, presence) }.collect { dis(it) } }
    Box(Modifier.onGloballyPositioned { origine = it.positionInRoot() }) {
        Column(Modifier.graphicsLayer { alpha = opacite * if (floute) entree.value else 1f }) {
            // Room above, for the panel to go past its place (the window is only as tall as its content).
            if (ecran == null && (!flou || still)) Spacer(Modifier.height(SPRING_ROOM))
            Box(
                Modifier
                    .graphicsLayer {
                        if (floute) return@graphicsLayer
                        // La carte ne touche pas le bas : elle monte un peu et apparaît, sans jamais laisser de vide dessous.
                        if (ecran != null) { translationY = (1f - lift.value) * 40.dp.toPx(); alpha = lift.value.coerceIn(0f, 1f); return@graphicsLayer }
                        val v = lift.value
                        // Below its place it comes up its whole height; past it, only a little (a third).
                        translationY = if (v <= 1f) (1f - v) * size.height else (-(v - 1f) * size.height / 3f).coerceAtLeast(-SPRING_ROOM.toPx())
                    }
                    // While past its place, its own colour fills the bottom: nothing of the window shows under it.
                    .drawBehind { if (ecran == null && lift.value > 1f && !floute) drawRect(teinteVolet(0f), Offset(0f, size.height), Size(size.width, SPRING_ROOM.toPx())) }
                    .clickable(interactionSource = null, indication = null, onClick = onTouch)
                    .pointerInput(Unit) { detectVerticalDragGestures { _, drag -> if (drag > 18) onDragDown() } },
            ) {
                if (ecran != null) work.igor.telephone.page205.AuxMesures(ecran.width, ecran.height) {
                    work.igor.telephone.page205.VoletIgor(
                        state, onTyped, onSend, onListen, voice, reduit, enFin, { oeil = it }, onKeyboard, onDragDown, onDiscussion, onOuvrir, pieces, ::teinte,
                        monte = { if (floute) (1f - lift.value) * work.igor.commun.theme.VerreAssistant.MONTEE_DP else 0f },
                    )
                } else AskPanel(
                    state, onTyped = onTyped, onSend = onSend, onListen = onListen,
                    voice = voice, pop = true, onKeyboard = onKeyboard, clavier = clavier,
                    seuil = seuil, reduit = reduit, fin = enFin, onOeil = { oeil = it }, onOuvrir = onOuvrir, pieces = pieces, onAnnuler = onDragDown, verre = ::teinte,
                    monte = { if (floute) (1f - lift.value) * work.igor.commun.theme.VerreAssistant.MONTEE_DP else 0f },
                )
            }
        }
        when {
            finFige != null -> FinVolet(finFige, reduit, Modifier.matchParentSize(), oeil?.minus(origine), diametre)
            fin -> FinVoletOverlay(reduit, onFini, Modifier.matchParentSize(), oeil?.minus(origine), diametre, onAvance = { finMs = it })
        }
    }
}
