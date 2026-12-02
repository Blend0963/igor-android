package work.igor.telephone

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.SiteException
import java.io.IOException

/**
 * The bottom panel, over whatever application is open (croquis 50, A): a
 * transparent activity, so Android keeps the other application behind it.
 * Opened by the bar of the dashboard, the widget « Parler à Igor », the quick
 * settings tile and the icon's shortcut.
 */
class AskActivity : ComponentActivity() {
    private var state by mutableStateOf<AskState>(AskState.Listening(""))
    private var recognizer: SpeechRecognizer? = null
    private var closing: Job? = null

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) listen() else state = AskState.Typing("")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Store(applicationContext).saved == null) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
            return
        }
        setContent {
            var shown by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { shown = true }
            Box(
                Modifier.fillMaxSize().background(Color(0x730C0B0A)).clickable(interactionSource = null, indication = null) { finish() },
                contentAlignment = Alignment.BottomCenter,
            ) {
                AnimatedVisibility(shown, enter = slideInVertically(tween(320)) { it } + fadeIn(tween(200))) {
                    Box(
                        Modifier.clickable(interactionSource = null, indication = null) { closing?.cancel() }
                            .pointerInput(Unit) { detectVerticalDragGestures { _, drag -> if (drag > 18) finish() } },
                    ) {
                        AskPanel(
                            state,
                            onTyped = { state = AskState.Typing(it) },
                            onSend = { (state as? AskState.Typing)?.text?.takeIf { it.isNotBlank() }?.let(::ask) },
                            onListen = ::start,
                        )
                    }
                }
            }
        }
        start()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Opened again while shown: listen again, unless Igor is answering.
        if (state !is AskState.Thinking) start()
    }

    private fun start() {
        closing?.cancel()
        // Never listens on a locked phone: unlocked first, then it listens.
        val keyguard = getSystemService(KEYGUARD_SERVICE) as android.app.KeyguardManager
        if (keyguard.isKeyguardLocked) {
            keyguard.requestDismissKeyguard(this, object : android.app.KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() { start() }
                override fun onDismissCancelled() { finish() }
                override fun onDismissError() { finish() }
            })
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { state = AskState.Typing(""); return }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) listen()
        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun listen() {
        state = AskState.Listening("")
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onPartialResults(b: Bundle) { words(b)?.let { state = AskState.Listening(it) } }
                override fun onResults(b: Bundle) {
                    val heard = words(b)
                    if (heard.isNullOrBlank()) state = AskState.Typing("") else ask(heard)
                }
                override fun onError(error: Int) {
                    // Nothing heard: the keyboard instead, without a word of blame.
                    if (state is AskState.Listening) state = AskState.Typing((state as AskState.Listening).partial)
                }
                override fun onReadyForSpeech(p: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(t: Int, p: Bundle?) {}
            })
            startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            })
        }
    }

    private fun words(b: Bundle) = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()

    private fun ask(question: String) {
        state = AskState.Thinking(question)
        lifecycleScope.launch {
            val client = Site.client(applicationContext, readTimeoutMs = 95_000) ?: return@launch finish()
            state = try {
                val r = client.ask(question)
                AskState.Answered(question, r.text, r.done)
            } catch (e: SiteException) {
                AskState.Failed(question, e.message ?: "Le site a refusé.")
            } catch (_: IOException) {
                AskState.Failed(question, "Le site ne répond pas.")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                AskState.Failed(question, "Réponse du site illisible.")
            }
            Site.keep(applicationContext, client)
            if (state is AskState.Answered && (state as AskState.Answered).done.isNotEmpty()) launch { WidgetData.refreshAll(applicationContext) }
            // The panel withdraws by itself once read, unless it is touched.
            closing = launch { delay(9_000); finish() }
        }
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION") overridePendingTransition(0, android.R.anim.fade_out)
    }

    override fun onStop() {
        // Out of sight, it stops listening.
        recognizer?.cancel()
        super.onStop()
    }

    override fun onDestroy() {
        recognizer?.destroy()
        super.onDestroy()
    }
}
