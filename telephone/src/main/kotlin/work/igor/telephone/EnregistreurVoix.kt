package work.igor.telephone

import android.media.MediaRecorder
import work.igor.voiture.ecrans.parler.EssaiMicro
import work.igor.voiture.ecrans.parler.Lecteur

/**
 * Ce que « Parler à Igor » demande à un enregistreur de la voix : [Recorder] (`MediaRecorder`, AAC), [EnregistreurPcm]
 * (`AudioRecord`, WAV) ou [EnregistreurAutoradio] (l'un puis l'autre, selon le réglage de l'autoradio).
 */
interface EnregistreurVoix {
    val recording: Boolean
    /** La source ouverte (`MediaRecorder.AudioSource`) ; null : aucune. */
    val source: Int?
    /** Les sources refusées ou remplacées depuis [start], avec leur raison courte. */
    val refusees: List<Pair<Int, String>>
    /** La dernière crête lue, et la plus forte depuis [start], de 0 à 32 767. */
    val derniere: Int
    val plusForte: Int
    /** Qui lit le micro, et à quelle fréquence la source est ouverte (pour le diagnostic). */
    val lecteur: Lecteur
    val frequence: Int?
    /** Le type de l'enregistrement rendu par [stop], pour le site. */
    val mime: String

    /** Enregistre par la première de [sources] qui s'ouvre ; aucune : la dernière erreur. [maxMs] : la durée la plus longue. */
    fun start(sources: List<Int> = listOf(MediaRecorder.AudioSource.VOICE_RECOGNITION), maxMs: Int = 30_000, onLimit: () -> Unit)
    /** La crête depuis la lecture précédente (0 hors enregistrement) ; remplace aussi une source muette. */
    fun amplitude(): Int
    /** L'enregistrement, ou null s'il est trop court ; le fichier est effacé dans les deux cas. */
    fun stop(): ByteArray?
    fun stopQuietly()

    /** Le petit diagnostic sous la jauge : « AR · VC · 16 kHz · crête 812 · max 3020 ». */
    fun diagnostic(gain: Double?): String = EssaiMicro.diagnostic(source, derniere, plusForte, gain, refusees, lecteur, frequence)
}

/** Un micro qui sait donner ses tampons PCM 16 kHz au fil de l'eau (le micro en direct, demande 13). */
interface RobinetPcm {
    var robinet: ((ShortArray, Int) -> Unit)?
}
