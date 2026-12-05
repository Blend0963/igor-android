package work.igor.telephone

import android.media.MediaRecorder
import work.igor.commun.Silence

/**
 * Le micro de « Parler à Igor ». Sur l'autoradio (micro faible, souvent loin), la source des appels (`VOICE_COMMUNICATION` :
 * souvent gain automatique et réduction du bruit), avec repli sur le micro brut ; le réglage « micro des appels » de
 * l'autoradio peut l'éteindre. Le téléphone garde la reconnaissance vocale. Sans Android hors des constantes (MicroTest).
 */
object Micro {
    fun sources(autoradio: Boolean, appel: Boolean): List<Int> = when {
        !autoradio -> listOf(MediaRecorder.AudioSource.VOICE_RECOGNITION)
        appel -> listOf(MediaRecorder.AudioSource.VOICE_COMMUNICATION, MediaRecorder.AudioSource.MIC)
        else -> listOf(MediaRecorder.AudioSource.MIC, MediaRecorder.AudioSource.VOICE_RECOGNITION)
    }

    /** La fin de la phrase : sur l'autoradio, les seuils de la voiture (facteur 1,8, plancher 300). */
    fun silence(autoradio: Boolean): Silence = if (autoradio) Silence.voiture() else Silence()

    /** Rien d'entendu, ou pas de micro : le téléphone passe au clavier ; l'autoradio, jamais (réécouter ou fermer). */
    fun repli(autoradio: Boolean, raison: String): AskState =
        if (autoradio) AskState.Failed(null, "$raison Touchez l'œil pour réécouter, ou glissez vers le bas pour fermer.") else AskState.Typing("")
}
