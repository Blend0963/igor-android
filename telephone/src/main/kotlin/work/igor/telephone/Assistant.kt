package work.igor.telephone

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

/**
 * Igor as the phone's digital assistant (Settings → Applications → Assistant
 * numérique): the assistant's gesture (a long press on the power button, a
 * swipe from a corner) opens Igor's panel over what is open. Nothing listens
 * in the background: no hotword, the panel records only once opened.
 */
class IgorVoiceService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        // Igor never asks for what is on the screen: neither its text nor a capture is handed to the session.
        setDisabledShowContext(VoiceInteractionSession.SHOW_WITH_ASSIST or VoiceInteractionSession.SHOW_WITH_SCREENSHOT)
    }
}

class IgorSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = IgorSession(this)
}

/** The session only opens the panel (an activity of its own), then steps aside. */
class IgorSession(context: Context) : VoiceInteractionSession(context) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        startAssistantActivity(Intent(context, AskActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        hide()
    }
}

/**
 * Android lists an assistant only with a recognition service of its own. Igor
 * offers none to other applications: his voice goes through his site, from his
 * own screens. Any request is answered « not available ».
 */
class IgorRecognitionService : RecognitionService() {
    override fun onStartListening(intent: Intent?, listener: Callback) { listener.error(SpeechRecognizer.ERROR_CLIENT) }
    override fun onCancel(listener: Callback) {}
    override fun onStopListening(listener: Callback) {}
}
