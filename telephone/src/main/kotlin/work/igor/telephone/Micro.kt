package work.igor.telephone

import android.media.MediaRecorder
import work.igor.commun.Silence
import work.igor.commun.VoiceMeter

/**
 * Le micro de « Parler à Igor ». Sur l'autoradio (micro faible, souvent loin), la source des appels (`VOICE_COMMUNICATION` :
 * souvent gain automatique et réduction du bruit), avec repli sur le micro brut ; le réglage « micro des appels » de
 * l'autoradio peut l'éteindre. Le téléphone garde la reconnaissance vocale. Sans Android hors des constantes (MicroTest).
 */
object Micro {
    fun sources(autoradio: Boolean, appel: Boolean): List<Int> = when {
        !autoradio -> listOf(MediaRecorder.AudioSource.VOICE_RECOGNITION)
        appel -> listOf(MediaRecorder.AudioSource.VOICE_COMMUNICATION, MediaRecorder.AudioSource.MIC, MediaRecorder.AudioSource.VOICE_RECOGNITION)
        else -> listOf(MediaRecorder.AudioSource.MIC, MediaRecorder.AudioSource.VOICE_RECOGNITION)
    }

    /**
     * L'écoute d'un morceau (« C'est quoi cette chanson ? ») : le micro brut d'abord (`UNPROCESSED`, sans traitement),
     * puis `MIC`, puis la reconnaissance vocale ; jamais `VOICE_COMMUNICATION`, dont l'annulation d'écho et la réduction du
     * bruit effaceraient la musique des haut-parleurs. La même liste sur l'autoradio et le téléphone ([autoradio] est
     * gardé pour l'ajuster après l'essai réel).
     */
    @Suppress("UNUSED_PARAMETER")
    fun sourcesMusique(autoradio: Boolean): List<Int> =
        listOf(MediaRecorder.AudioSource.UNPROCESSED, MediaRecorder.AudioSource.MIC, MediaRecorder.AudioSource.VOICE_RECOGNITION)

    /** Après ce temps sans le moindre son, une source est dite muette. */
    const val MUET_MS = 1_200L

    /** Sous cette crête (0 à 32 767), rien n'est entendu : l'autoradio rendait un souffle de 3 à 20 sans voix. */
    const val MUET_MAX = work.igor.voiture.ecrans.parler.EssaiMicro.MUET_MAX

    /** Passer à la source suivante : [depuisMs] d'écoute, rien entendu ([plusFort] sous [MUET_MAX]), et il en reste. */
    fun changer(depuisMs: Long, plusFort: Int, restantes: Int): Boolean = depuisMs >= MUET_MS && plusFort < MUET_MAX && restantes > 0

    /** La fin de la phrase : sur l'autoradio, les seuils de la voiture (facteur 1,8, plancher 300). */
    fun silence(autoradio: Boolean): Silence = if (autoradio) Silence.voiture() else Silence()

    /** Le seuil d'une voix sur l'échelle des barres (0 à 1) : le cercle pointillé de la fente (croquis 74, 2.1). */
    fun seuil(autoradio: Boolean): Float = VoiceMeter.echelle(if (autoradio) Silence.PLANCHER_VOITURE else Silence.PLANCHER)

    /** Rien d'entendu, ou pas de micro : le téléphone passe au clavier ; l'autoradio, jamais (réécouter ou fermer). */
    fun repli(autoradio: Boolean, raison: String): AskState =
        if (autoradio) AskState.Failed(null, "$raison Touchez l'œil pour réécouter, ou glissez vers le bas pour fermer.") else AskState.Typing("")
}
