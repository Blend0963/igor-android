package work.igor.telephone

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import work.igor.telephone.voiture.Autoradio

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
    private val recorder by lazy { Recorder(applicationContext) }
    private var closing: Job? = null
    private var listening: Job? = null
    /** « Partager → Igor » : le texte partagé, posé dans la question à relire (jamais envoyé seul). */
    private var shared: String? = null
    /** L'autoradio : la voix seulement (jamais de clavier), son micro et ses seuils (voir [Micro]). */
    private var attendre = false
    private val autoradio by lazy { DeviceRules.car(Store(applicationContext).role) }

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) listen() else state = Micro.repli(autoradio, "Le micro n'est pas autorisé pour Igor.")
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
        attendre = prendAttente()
        // No veil: the window is the panel only, at the bottom; the application behind stays as it is,
        // and a touch elsewhere goes to it and closes the panel.
        window.setGravity(android.view.Gravity.BOTTOM)
        window.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or android.view.WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH)
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        setContent {
            // « Le ressort » (croquis 53, A): the panel rises, goes a little past its place, and settles.
            val lift = remember { Animatable(0f) }
            LaunchedEffect(Unit) { lift.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 380f)) }
            val voice by Recorder.level.collectAsState()
            Column {
                // Room above, for the panel to go past its place (the window is only as tall as its content).
                Spacer(Modifier.height(SPRING_ROOM))
                Box(
                    Modifier
                        .graphicsLayer {
                            val v = lift.value
                            // Below its place it comes up its whole height; past it, only a little (a third).
                            translationY = if (v <= 1f) (1f - v) * size.height else (-(v - 1f) * size.height / 3f).coerceAtLeast(-SPRING_ROOM.toPx())
                        }
                        // While past its place, its own colour fills the bottom: nothing of the window shows under it.
                        .drawBehind { drawRect(IgorColors.fond, Offset(0f, size.height - 30.dp.toPx()), Size(size.width, 30.dp.toPx() + SPRING_ROOM.toPx())) }
                        .clickable(interactionSource = null, indication = null) { closing?.cancel() }
                        .pointerInput(Unit) { detectVerticalDragGestures { _, drag -> if (drag > 18) finish() } },
                ) {
                    AskPanel(
                        state,
                        // Écrire : le volet ne se retire plus de lui-même.
                        onTyped = { closing?.cancel(); state = AskState.Typing(it) },
                        onSend = { (state as? AskState.Typing)?.text?.takeIf { it.isNotBlank() }?.let(::ask) },
                        onListen = { if (state is AskState.Listening) send() else start() },
                        voice = voice,
                        pop = true,
                        onKeyboard = ::typeInstead,
                        clavier = !autoradio,
                    )
                }
            }
        }
        start()
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.action == android.view.MotionEvent.ACTION_OUTSIDE) { finish(); return true }
        return super.onTouchEvent(event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_SHARED)?.let { shared = it }
        attendre = prendAttente()
        // Opened again while shown: listen again, unless Igor is answering.
        if (state !is AskState.Thinking) start()
    }

    private fun start() {
        closing?.cancel()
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
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) listen()
        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun listen() {
        listening?.cancel()
        try {
            recorder.start(Micro.sources(autoradio, Autoradio.microAppel(applicationContext))) { send() }
        } catch (_: Exception) {
            state = Micro.repli(autoradio, "Le micro ne répond pas.")
            return
        }
        state = AskState.Listening("")
        listening = lifecycleScope.launch {
            val silence = Micro.silence(autoradio)
            val t0 = SystemClock.elapsedRealtime()
            while (recorder.recording) {
                delay(100)
                when (silence.feed(recorder.amplitude(), SystemClock.elapsedRealtime() - t0)) {
                    Silence.Verdict.Go -> {}
                    Silence.Verdict.Done -> { send(); return@launch }
                    Silence.Verdict.Nothing -> { recorder.stopQuietly(); state = Micro.repli(autoradio, "Je n'ai rien entendu."); return@launch }
                }
            }
        }
    }

    /** Le bouton clavier : l'écoute s'arrête (rien d'enregistré n'est envoyé), le champ s'ouvre avec le clavier. */
    private fun typeInstead() {
        if (autoradio) return
        closing?.cancel()
        listening?.cancel()
        recorder.stopQuietly()
        state = AskState.Typing("")
    }

    /** The sentence is over: to the site, transcribed, then asked. */
    private fun send() {
        listening?.cancel()
        val audio = recorder.stop() ?: run { state = Micro.repli(autoradio, "C'était trop court."); return }
        state = AskState.Thinking("…")
        lifecycleScope.launch {
            House.talk.spoken(audio, Recorder.MIME)
            show()
        }
    }

    private fun ask(question: String) {
        state = AskState.Thinking(question)
        lifecycleScope.launch {
            House.talk.say(question)
            show()
        }
    }

    private fun show() {
        val lines = House.talk.lines.value
        val answer = lines.lastOrNull()
        val question = lines.getOrNull(lines.size - 2)?.takeIf { it.fromMe }?.text
        state = when {
            answer == null -> Micro.repli(autoradio, "Igor n'a pas répondu.")
            answer.failed -> AskState.Failed(question, answer.text)
            else -> AskState.Answered(question ?: "", answer.text, answer.done)
        }
        if (answer?.done?.isNotEmpty() == true) lifecycleScope.launch { WidgetData.refreshAll(applicationContext) }
        // The panel withdraws by itself once read, unless it is touched.
        closing = lifecycleScope.launch { delay(9_000); finish() }
    }

    companion object {
        const val TOUCHEZ = "Touchez pour parler."
        /** Posé par [AssistActivity] juste avant d'ouvrir le volet pour une autre application (heure d'horloge système). */
        @Volatile var attendreToucher: Long = 0L
        private fun prendAttente(): Boolean {
            val a = attendreToucher
            attendreToucher = 0L
            return a != 0L && android.os.SystemClock.elapsedRealtime() - a < 5_000
        }
        /** Le texte partagé par [work.igor.telephone.actions.ShareActivity] (l'activité n'est pas exportée : seule l'application le pose). */
        const val EXTRA_SHARED = "igor.partage"
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION") overridePendingTransition(0, android.R.anim.fade_out)
    }

    override fun onStop() {
        // Out of sight, it stops listening, nothing recorded is kept, and the panel is gone:
        // coming back (the phone unlocked hours later) never finds it open past Igor's lock.
        listening?.cancel()
        recorder.stopQuietly()
        super.onStop()
        if (!isChangingConfigurations) finish()
    }
}
