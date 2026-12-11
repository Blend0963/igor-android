package work.igor.telephone

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import work.igor.commun.VoiceLevel
import work.igor.commun.VoiceMeter
import work.igor.voiture.ecrans.parler.EssaiMicro
import work.igor.voiture.ecrans.parler.Lecteur
import work.igor.voiture.ecrans.parler.Pcm
import work.igor.voiture.ecrans.parler.Reechantillonneur
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger

/**
 * La voix lue par `AudioRecord` (PCM 16 bits mono), pour l'autoradio : `MediaRecorder` y rendait une crête nulle pendant
 * qu'on parlait, alors que les autres applications (qui passent par `AudioRecord`) entendaient. La source s'ouvre à
 * 16 kHz, sinon à 48 ou 44,1 kHz, ramenés à 16 kHz ([Reechantillonneur]) ; le son part au site en WAV 16 kHz mono.
 * La lecture se fait sur un fil à part, qui retient la crête de chaque tampon (comme `getMaxAmplitude`, de 0 à 32 767)
 * pour la jauge et la fin de la phrase. 30 s au plus ; le fichier ne vit dans le cache que le temps de l'envoi.
 *
 * Non essayé sur le vrai autoradio : écrit d'après la documentation d'Android, les calculs seuls sont essayés (ChoixMicroTest).
 */
class EnregistreurPcm(private val context: Context) : EnregistreurVoix, RobinetPcm {
    @Volatile private var lecture: AudioRecord? = null
    private var fil: Thread? = null
    @Volatile private var enCours = false
    private var file: File? = null
    private var sortie: RandomAccessFile? = null
    /** Les octets de PCM écrits (après l'en-tête), par le fil seulement. */
    @Volatile private var octets = 0
    /** La crête depuis la dernière [amplitude], posée par le fil. */
    private val crete = AtomicInteger(0)
    private val principal = Handler(Looper.getMainLooper())

    private var meter = VoiceMeter()
    // Le micro muet, comme [Recorder] : une source qui ne rend que du silence est remplacée par la suivante (Micro.changer).
    private var restantes: List<Int> = emptyList()
    private var parametres: Pair<Int, () -> Unit>? = null
    private var debut = 0L
    private var plusFort = 0

    /** L'oreille de la musique ([OreilleMusique]) : nourrie par le fil de lecture, du son à 16 kHz ; null : aucune. */
    @Volatile var oreille: OreilleMusique? = null

    /** Le micro en direct (demande 13) : chaque tampon écrit, à 16 kHz, lui est aussi donné ; null : aucun. */
    @Volatile override var robinet: ((ShortArray, Int) -> Unit)? = null

    override val recording: Boolean get() = lecture != null && enCours
    /** Change à chaque ouverture : un `onLimit` posté pour un enregistrement fini ne touche pas le suivant. */
    @Volatile private var session = 0
    override val lecteur = Lecteur.AudioRecord
    override val mime = MIME
    @Volatile override var source: Int? = null
        private set
    @Volatile override var frequence: Int? = null
        private set
    @Volatile override var refusees: List<Pair<Int, String>> = emptyList()
        private set
    @Volatile override var derniere = 0
        private set
    @Volatile override var plusForte = 0
        private set

    @Synchronized override fun amplitude(): Int {
        if (lecture == null) return 0
        val a = crete.getAndSet(0)
        plusFort = maxOf(plusFort, a)
        derniere = a
        plusForte = maxOf(plusForte, a)
        val p = parametres
        if (p != null && Micro.changer(android.os.SystemClock.elapsedRealtime() - debut, plusFort, restantes.size)) {
            val suite = restantes
            val m = meter
            source?.let { refusees = refusees + (it to "muet") }
            runCatching { ouvre(suite, p.first, p.second) }
            meter = m
        }
        if (lecture != null) Recorder._level.value = meter.feed(a)
        return a
    }

    @Synchronized override fun start(sources: List<Int>, maxMs: Int, onLimit: () -> Unit) {
        stopQuietly()
        meter = VoiceMeter()
        refusees = emptyList()
        derniere = 0
        plusForte = 0
        ouvre(sources, maxMs, onLimit)
    }

    private fun ouvre(sources: List<Int>, maxMs: Int, onLimit: () -> Unit) {
        stopQuietly()
        // Un enregistrement laissé par un processus tué en route n'est pas gardé non plus ; ceux de moins de 5 min peuvent
        // être ceux d'une autre écoute en cours (une autre instance), on les laisse.
        val vieux = System.currentTimeMillis() - 5 * 60_000L
        context.cacheDir.listFiles { f -> f.name.startsWith("voix") && f.name.endsWith(".wav") && f.lastModified() < vieux }?.forEach { it.delete() }
        var erreur: Exception? = null
        val liste = sources.ifEmpty { listOf(MediaRecorder.AudioSource.MIC) }
        for ((i, s) in liste.withIndex()) {
            val (ar, hz) = try { ouvreSource(s) } catch (e: Exception) {
                erreur = e
                refusees = refusees + (s to EssaiMicro.raison(e.javaClass.simpleName, e.message))
                continue
            }
            val f = try { File.createTempFile("voix", ".wav", context.cacheDir) } catch (e: Exception) {
                runCatching { ar.stop() }; ar.release(); throw e
            }
            val raf = RandomAccessFile(f, "rw").apply { setLength(0); write(ByteArray(Pcm.ENTETE)) }
            lecture = ar
            file = f
            sortie = raf
            octets = 0
            crete.set(0)
            source = s
            frequence = hz
            restantes = liste.drop(i + 1)
            parametres = maxMs to onLimit
            debut = android.os.SystemClock.elapsedRealtime()
            plusFort = 0
            enCours = true
            val ici = ++session
            val limite = { principal.post { if (session == ici) onLimit() }; Unit }
            fil = Thread({ lit(ar, hz, raf, maxMs.toLong() * Pcm.FREQUENCE / 1000 * 2, limite) }, "igor-micro").apply { start() }
            return
        }
        source = null
        frequence = null
        throw erreur ?: IllegalStateException("aucun micro")
    }

    /** La source ouverte et lancée, à 16 kHz si possible, sinon à 48 puis 44,1 kHz. */
    @SuppressLint("MissingPermission") // demandée par les écrans avant toute écoute
    private fun ouvreSource(s: Int): Pair<AudioRecord, Int> {
        var erreur: Exception? = null
        for (hz in FREQUENCES) {
            val min = AudioRecord.getMinBufferSize(hz, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (min <= 0) { erreur = IllegalStateException("${hz / 1000} kHz refusé"); continue }
            val ar = try {
                AudioRecord(s, hz, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, hz / 5 * 2))
            } catch (e: Exception) { erreur = e; continue }
            if (ar.state != AudioRecord.STATE_INITIALIZED) { ar.release(); erreur = IllegalStateException("non initialisé"); continue }
            try { ar.startRecording() } catch (e: Exception) { ar.release(); erreur = e; continue }
            if (ar.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                runCatching { ar.stop() }; ar.release(); erreur = IllegalStateException("ne démarre pas"); continue
            }
            return ar to hz
        }
        throw erreur ?: IllegalStateException("refusé")
    }

    /** Le fil de lecture : un dixième de seconde par tampon, ramené à 16 kHz et écrit, jusqu'à l'arrêt ou [max] octets. */
    private fun lit(ar: AudioRecord, hz: Int, raf: RandomAccessFile, max: Long, onLimit: () -> Unit) {
        val tampon = ShortArray(hz / 10)
        val r = Reechantillonneur(hz)
        val octetsTampon = ByteBuffer.allocate(tampon.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        try {
            while (enCours) {
                val n = ar.read(tampon, 0, tampon.size)
                if (n < 0) break
                if (n == 0) continue
                val c = Pcm.crete(tampon, n)
                crete.accumulateAndGet(c) { a, b -> maxOf(a, b) }
                val s = r.passe(tampon, n)
                oreille?.nourrit(s, s.size)
                val k = minOf(s.size.toLong(), (max - octets) / 2).toInt()
                octetsTampon.clear()
                for (j in 0 until k) octetsTampon.putShort(s[j])
                raf.write(octetsTampon.array(), 0, k * 2)
                octets += k * 2
                robinet?.invoke(s, k)
                if (octets >= max) { enCours = false; onLimit(); break }
            }
        } catch (_: Exception) {
            // Le fichier fermé sous lui (arrêt) : ce qui est écrit reste.
        }
    }

    /** Arrête la lecture et le fil ; le fichier, en-tête écrit, est rendu (null : rien d'ouvert). */
    private fun ferme(): File? {
        val ar = lecture ?: return null
        lecture = null
        enCours = false
        runCatching { ar.stop() }
        val f0 = fil
        runCatching { f0?.join(1_000) }
        fil = null
        // Le fil encore vivant après 1 s : le fichier pourrait encore bouger sous l'en-tête, il n'est pas envoyé ; et il
        // ne nourrit plus l'oreille (un nouveau fil, après un changement de source, la nourrirait en même temps).
        val vivant = f0?.isAlive == true
        if (vivant) { oreille = null; robinet = null }
        session++
        ar.release()
        Recorder._level.value = VoiceLevel.Quiet
        val raf = sortie
        sortie = null
        val f = file
        file = null
        val ok = !vivant && runCatching { raf?.apply { seek(0); write(Pcm.entete(octets)) } }.isSuccess
        runCatching { raf?.close() }
        if (!ok) { f?.delete(); return null }
        return f
    }

    @Synchronized override fun stop(): ByteArray? {
        val f = ferme() ?: return null
        val bytes = try { f.readBytes() } catch (_: Exception) { null } finally { f.delete() }
        return bytes?.takeIf { it.size > TROP_COURT }
    }

    @Synchronized override fun stopQuietly() {
        ferme()?.delete()
        Recorder._level.value = VoiceLevel.Quiet
    }

    companion object {
        const val MIME = "audio/wav"
        /** 16 kHz d'abord (le fichier envoyé) ; sinon les fréquences que toute puce donne, ramenées à 16 kHz. */
        val FREQUENCES = listOf(16_000, 48_000, 44_100)
        /** Moins d'un quart de seconde de voix : trop court pour un mot. */
        const val TROP_COURT = Pcm.ENTETE + Pcm.FREQUENCE / 2
    }
}
