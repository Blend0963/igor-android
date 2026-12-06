package work.igor.telephone.voiture

import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import work.igor.voiture.ecrans.parler.EssaiMicro
import work.igor.voiture.ecrans.parler.EssaiMicroVu
import work.igor.voiture.ecrans.parler.Lecteur
import work.igor.voiture.ecrans.parler.LigneEssaiMicro
import work.igor.voiture.ecrans.parler.MesureTampon
import java.io.File

/**
 * Réglages → Igor → Tester le micro, sur l'autoradio (retour d'essai du 6 décembre : « Parler à Igor » n'entend rien ;
 * il faut des preuves de l'appareil). Chaque source de [EssaiMicro.SOURCES] est ouverte par `AudioRecord` en PCM 16 bits
 * mono, à 16 puis 48 kHz, et lue une seconde ; puis `MediaRecorder` sur `MIC`, au réglage de « Parler à Igor ». Chaque
 * enregistreur est toujours relâché. [lance] bloque environ 14 s : jamais sur le fil principal.
 *
 * Non essayé sur le vrai autoradio : c'est son but.
 */
internal object EssaiMicroAutoradio {
    private const val DUREE_MS = 1_000L
    /** Le moment où l'on demande à Android s'il a rendu notre enregistrement muet. */
    private const val VERIF_MS = 500L

    fun lance(ctx: Context, montre: (EssaiMicroVu) -> Unit) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val tete = EssaiMicro.appareil(Build.VERSION.SDK_INT, Build.MANUFACTURER.orEmpty(), Build.MODEL.orEmpty())
        val lignes = ArrayList<LigneEssaiMicro>()
        var autres: Int? = null
        montre(EssaiMicroVu(true, tete, emptyList()))
        for (source in EssaiMicro.SOURCES) for (hz in EssaiMicro.FREQUENCES) {
            lignes += audioRecord(am, source, hz) { n -> if (autres == null) autres = n }
            montre(EssaiMicroVu(true, tete, lignes.toList(), autres))
        }
        lignes += mediaRecorder(ctx)
        montre(EssaiMicroVu(false, tete, lignes.toList(), autres))
    }

    /** Une source par `AudioRecord` ; [autres] reçoit le nombre des autres enregistrements actifs vus par Android. */
    private fun audioRecord(am: AudioManager?, source: Int, hz: Int, autres: (Int) -> Unit): LigneEssaiMicro {
        fun refus(r: String) = LigneEssaiMicro(source, hz, Lecteur.AudioRecord, refus = r)
        val min = AudioRecord.getMinBufferSize(hz, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return refus("tampon $min")
        var r: AudioRecord? = null
        try {
            r = AudioRecord(source, hz, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, hz / 5 * 2))
            if (r.state != AudioRecord.STATE_INITIALIZED) return refus("non initialisé")
            r.startRecording()
            if (r.recordingState != AudioRecord.RECORDSTATE_RECORDING) return refus("ne démarre pas")
            val tampon = ShortArray(hz / 20)
            val mesure = MesureTampon()
            var muet = false
            var verifie = false
            val t0 = SystemClock.elapsedRealtime()
            while (SystemClock.elapsedRealtime() - t0 < DUREE_MS) {
                val n = r.read(tampon, 0, tampon.size)
                if (n < 0) return refus(EssaiMicro.erreurLecture(n))
                if (n == 0) { Thread.sleep(10); continue }
                mesure.ajoute(tampon, n)
                if (!verifie && SystemClock.elapsedRealtime() - t0 >= VERIF_MS) {
                    verifie = true
                    if (Build.VERSION.SDK_INT >= 29 && am != null) {
                        val confs = runCatching { am.activeRecordingConfigurations }.getOrDefault(emptyList())
                        val notre = confs.firstOrNull { it.clientAudioSessionId == r.audioSessionId }
                        muet = notre?.isClientSilenced == true
                        autres(confs.count { it.clientAudioSessionId != r.audioSessionId })
                    }
                }
            }
            if (mesure.echantillons == 0) return refus("aucun échantillon")
            return LigneEssaiMicro(source, hz, Lecteur.AudioRecord, crete = mesure.crete, moyenne = mesure.moyenne, muetParAndroid = muet)
        } catch (e: SecurityException) {
            return refus("micro non autorisé")
        } catch (e: Exception) {
            return refus(EssaiMicro.raison(e.javaClass.simpleName, e.message))
        } finally {
            r?.let { runCatching { it.stop() }; runCatching { it.release() } }
        }
    }

    /** `MIC` par `MediaRecorder`, au réglage de « Parler à Igor » (AAC, mono, 16 kHz) : la crête de `getMaxAmplitude`. */
    private fun mediaRecorder(ctx: Context): LigneEssaiMicro {
        val source = MediaRecorder.AudioSource.MIC
        fun refus(r: String) = LigneEssaiMicro(source, 16_000, Lecteur.MediaRecorder, refus = r)
        var f: File? = null
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()
        var demarre = false
        try {
            f = File.createTempFile("essai", ".m4a", ctx.cacheDir)
            r.setAudioSource(source)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(16_000)
            r.setAudioEncodingBitRate(32_000)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            demarre = true
            r.maxAmplitude // le premier appel rend 0 : il remet seulement le compteur
            var crete = 0
            var muet = false
            var verifie = false
            val t0 = SystemClock.elapsedRealtime()
            while (SystemClock.elapsedRealtime() - t0 < DUREE_MS) {
                Thread.sleep(100)
                crete = maxOf(crete, r.maxAmplitude)
                if (!verifie && SystemClock.elapsedRealtime() - t0 >= VERIF_MS) {
                    verifie = true
                    if (Build.VERSION.SDK_INT >= 29) muet = runCatching { r.activeRecordingConfiguration?.isClientSilenced == true }.getOrDefault(false)
                }
            }
            return LigneEssaiMicro(source, 16_000, Lecteur.MediaRecorder, crete = crete, muetParAndroid = muet)
        } catch (e: SecurityException) {
            return refus("micro non autorisé")
        } catch (e: Exception) {
            return refus(EssaiMicro.raison(e.javaClass.simpleName, e.message))
        } finally {
            if (demarre) runCatching { r.stop() }
            runCatching { r.release() }
            f?.delete()
        }
    }
}
