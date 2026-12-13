package work.igor.telephone

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.UserManager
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
        // « Assistant prêt » dans les réglages : Android a relié le service dans ce processus (EtatAssistant).
        EtatAssistant.relie = true
        // Igor never asks for what is on the screen: neither its text nor a capture is handed to the session.
        setDisabledShowContext(VoiceInteractionSession.SHOW_WITH_ASSIST or VoiceInteractionSession.SHOW_WITH_SCREENSHOT)
        // Android ne lie ce service que pour l'assistant choisi : Igor l'est, on s'en souvient (AssistantRappel.kt).
        // Jamais avant le premier déverrouillage : les préférences ne sont pas encore lisibles.
        if (deverrouille(this)) AssistantRappel.estChoisi(this)
    }

    /** Android délie le service (un autre assistant choisi, ou Igor retiré) : le geste n'arrive plus à Igor par ici. */
    override fun onShutdown() {
        EtatAssistant.relie = false
        super.onShutdown()
    }
}

/**
 * Les services de l'assistant peuvent démarrer avant le premier déverrouillage du téléphone (directBootAware) :
 * tant qu'il n'a pas eu lieu, ils ne lisent aucun stockage et n'ouvrent rien.
 */
private fun deverrouille(ctx: Context): Boolean =
    runCatching { ctx.getSystemService(UserManager::class.java).isUserUnlocked }.getOrDefault(false)

class IgorSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = IgorSession(this)
}

/**
 * The session only opens the panel (an activity of its own), then steps aside.
 *
 * Elle se termine ensuite (finish) au lieu de rester cachée : une session seulement cachée reste la « session active »
 * d'Android, réutilisée au geste suivant ; si le processus d'Igor a été tué entre-temps (batterie, mise à jour), le geste
 * pouvait tomber sur une session morte jusqu'à ce qu'on resélectionne l'assistant. Terminée, chaque geste en recrée une
 * neuve (onNewSession). Non vérifié sur le vrai téléphone (L6-rapport.md).
 */
class IgorSession(context: Context) : VoiceInteractionSession(context) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        // Avant le premier déverrouillage, le volet n'existe pas encore pour Android : rien ne s'ouvre.
        if (deverrouille(context)) runCatching {
            startAssistantActivity(Intent(context, AskActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        hide()
    }

    override fun onHide() {
        super.onHide()
        runCatching { finish() }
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
