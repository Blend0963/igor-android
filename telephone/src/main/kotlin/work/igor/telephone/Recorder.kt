package work.igor.telephone

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import work.igor.commun.VoiceLevel
import work.igor.commun.VoiceMeter
import java.io.File

/**
 * The voice, recorded for the site to transcribe (the phone's own recognizer
 * did not hear the owner). AAC in MP4, mono, 30 s at most; the file lives in
 * the application's cache only while it is sent, then it is deleted.
 */
class Recorder(private val context: Context) : EnregistreurVoix {
    private var recorder: MediaRecorder? = null
    private var file: File? = null

    override val recording: Boolean get() = recorder != null
    override val lecteur = work.igor.voiture.ecrans.parler.Lecteur.MediaRecorder
    override val frequence: Int? get() = if (source != null) 16_000 else null
    override val mime: String get() = MIME

    private var meter = VoiceMeter()

    // Le micro muet : une source qui s'ouvre mais ne rend que du silence (sur l'autoradio, le micro des appels relié au
    // Bluetooth hors appel) est remplacée par la suivante (Micro.changer).
    private var restantes: List<Int> = emptyList()
    private var parametres: Triple<Int, Int, () -> Unit>? = null
    private var debut = 0L
    private var plusFort = 0

    /** La source ouverte (`MediaRecorder.AudioSource`) ; null : aucune. Pour le diagnostic de l'autoradio. */
    @Volatile override var source: Int? = null
        private set
    /** Les sources refusées ou remplacées depuis [start], avec leur raison courte (« muet », message d'Android). */
    @Volatile override var refusees: List<Pair<Int, String>> = emptyList()
        private set
    /** La dernière crête brute lue, et la plus forte depuis [start] (toutes sources), de 0 à 32 767. */
    @Volatile override var derniere = 0
        private set
    @Volatile override var plusForte = 0
        private set

    /**
     * The loudness since the last reading (0 when not recording). Each reading
     * (every ~100 ms, by the watch for the end of the sentence) also moves [level].
     */
    override fun amplitude(): Int {
        val a = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
        if (recorder != null) {
            plusFort = maxOf(plusFort, a)
            derniere = a
            plusForte = maxOf(plusForte, a)
            val p = parametres
            if (p != null && Micro.changer(android.os.SystemClock.elapsedRealtime() - debut, plusFort, restantes.size)) {
                val suite = restantes
                val m = meter
                source?.let { refusees = refusees + (it to "muet") }
                runCatching { ouvre(suite, p.first, p.second, p.third) }
                meter = m
            }
        }
        if (recorder != null) _level.value = meter.feed(a)
        return a
    }

    /**
     * Records from the first of [sources] that works (`MediaRecorder.AudioSource`; the car radio's call microphone may
     * not exist): each one refused is released and the next is tried; none at all, the last error is thrown.
     * [maxMs] : la durée la plus longue ; [debit] : le débit de l'AAC (64 kb/s pour écouter un morceau, 32 pour la voix).
     */
    override fun start(sources: List<Int>, maxMs: Int, onLimit: () -> Unit) = start(sources, maxMs, DEBIT_VOIX, onLimit)

    /** [debit] : celui de l'AAC (64 kb/s pour écouter un morceau, [DEBIT_VOIX] pour la voix). */
    fun start(sources: List<Int>, maxMs: Int, debit: Int, onLimit: () -> Unit) {
        stopQuietly()
        meter = VoiceMeter()
        refusees = emptyList()
        derniere = 0
        plusForte = 0
        ouvre(sources, maxMs, debit, onLimit)
    }

    private fun ouvre(sources: List<Int>, maxMs: Int, debit: Int, onLimit: () -> Unit) {
        stopQuietly()
        // A recording left by a process killed half-way is not kept either.
        context.cacheDir.listFiles { f -> f.name.startsWith("voix") && f.name.endsWith(".m4a") }?.forEach { it.delete() }
        var erreur: Exception? = null
        val liste = sources.ifEmpty { listOf(MediaRecorder.AudioSource.MIC) }
        for ((i, source) in liste.withIndex()) {
            val f = File.createTempFile("voix", ".m4a", context.cacheDir)
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
            try {
                r.setAudioSource(source)
                r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                r.setAudioChannels(1)
                r.setAudioSamplingRate(16_000)
                r.setAudioEncodingBitRate(debit)
                r.setMaxDuration(maxMs)
                r.setOutputFile(f.absolutePath)
                r.setOnInfoListener { _, what, _ -> if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) onLimit() }
                r.prepare()
                r.start()
                recorder = r
                file = f
                this.source = source
                restantes = liste.drop(i + 1)
                parametres = Triple(maxMs, debit, onLimit)
                debut = android.os.SystemClock.elapsedRealtime()
                plusFort = 0
                return
            } catch (e: Exception) {
                runCatching { r.release() }
                f.delete()
                erreur = e
                refusees = refusees + (source to work.igor.voiture.ecrans.parler.EssaiMicro.raison(e.javaClass.simpleName, e.message))
            }
        }
        file = null
        this.source = null
        throw erreur ?: IllegalStateException("aucun micro")
    }

    /** The recording, or null when too short to hold a word; the file is gone either way. */
    override fun stop(): ByteArray? {
        val r = recorder ?: return null
        recorder = null
        _level.value = VoiceLevel.Quiet
        val ok = runCatching { r.stop() }.isSuccess
        r.release()
        val f = file
        file = null
        val bytes = try { if (ok) f?.readBytes() else null } catch (_: Exception) { null } finally { f?.delete() }
        return bytes?.takeIf { it.size > 1_000 }
    }

    override fun stopQuietly() {
        recorder?.let { runCatching { it.stop() }; it.release() }
        recorder = null
        _level.value = VoiceLevel.Quiet
        file?.delete()
        file = null
    }

    companion object {
        const val MIME = "audio/mp4"
        const val DEBIT_VOIX = 32_000
        /** Partagé avec [EnregistreurPcm] : une seule voix écoutée à la fois. */
        internal val _level = MutableStateFlow(VoiceLevel.Quiet)
        /** The voice heard now, for the bars (one recording at a time on the phone). */
        val level: StateFlow<VoiceLevel> = _level.asStateFlow()
    }
}
