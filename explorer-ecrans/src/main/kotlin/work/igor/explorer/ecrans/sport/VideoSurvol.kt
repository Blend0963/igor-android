package work.igor.explorer.ecrans.sport

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import work.igor.commun.sport.CalendrierVideo
import work.igor.commun.sport.Yuv
import java.io.File
import kotlin.coroutines.coroutineContext

/**
 * La vidéo du survol (choix du 11 décembre 2026) : MP4 H.264 carré, 30 images par seconde, 20 s et 25 Mo au plus,
 * fabriquée sur le téléphone par MediaCodec et MediaMuxer, sans réseau. Les images viennent de la carte ([image]) ;
 * le calendrier, le débit et les bornes de taille sont dans commun (CalendrierVideo, sous essais).
 *
 * Une vidéo trop lourde est refaite une fois plus légère ; un encodeur qui refuse 1 080 × 1 080 (largeur non multiple
 * de 16 sur certains appareils) est repris en 1 072 × 1 072.
 */
object VideoSurvol {
    private const val MIME = MediaFormat.MIMETYPE_VIDEO_AVC
    private const val ATTENTE_US = 10_000L

    sealed interface Resultat {
        data class Faite(val fichier: File) : Resultat
        data class Echec(val texte: String) : Resultat
    }

    /**
     * Fabrique la vidéo dans [fichier]. [image] rend l'image k (n'importe quelle taille : elle est recadrée au carré),
     * ou null pour abandonner ; [avance] reçoit l'avancée de 0 à 1.
     */
    suspend fun fabrique(fichier: File, image: suspend (k: Int, cal: CalendrierVideo) -> Bitmap?, avance: (Float) -> Unit,
                         habille: (carre: Bitmap, k: Int) -> Unit = { _, _ -> }): Resultat {
        var cal: CalendrierVideo? = CalendrierVideo.de()
        var essais = 0
        while (cal != null && essais < 2) {
            essais++
            val c = cal
            val r = runCatching { encode(fichier, c, image, avance, habille) }.recoverCatching { e ->
                // Repli : un encodeur qui refuse la largeur de 1 080.
                if (e is kotlinx.coroutines.CancellationException || c.cote != CalendrierVideo.COTE) throw e
                encode(fichier, c.copy(cote = 1072), image, avance, habille)
            }
            val ok = r.getOrElse { e ->
                fichier.delete()
                if (e is kotlinx.coroutines.CancellationException) throw e
                return Resultat.Echec("La vidéo n'a pas pu être fabriquée sur ce téléphone.")
            }
            if (!ok) { fichier.delete(); return Resultat.Echec("La vidéo a été interrompue.") }
            val taille = fichier.length()
            if (CalendrierVideo.tailleOk(taille)) return Resultat.Faite(fichier)
            fichier.delete()
            cal = c.plusLeger(taille)
        }
        return Resultat.Echec("La vidéo dépasse 25 Mo, elle n'est pas partagée.")
    }

    /** Vrai si toutes les images ont été encodées ; faux si [image] a abandonné. */
    private suspend fun encode(fichier: File, cal: CalendrierVideo, image: suspend (Int, CalendrierVideo) -> Bitmap?, avance: (Float) -> Unit,
                               habille: (Bitmap, Int) -> Unit): Boolean {
        val enc = withContext(Dispatchers.Default) { Encodeur(fichier, cal) }
        try {
            val carre = Bitmap.createBitmap(cal.cote, cal.cote, Bitmap.Config.ARGB_8888)
            val pixels = IntArray(cal.cote * cal.cote)
            for (k in 0 until cal.images) {
                coroutineContext.ensureActive()
                val b = image(k, cal) ?: return false
                withContext(Dispatchers.Default) {
                    ImageSurvol.recadre(b, carre)
                    habille(carre, k)
                    carre.getPixels(pixels, 0, cal.cote, 0, 0, cal.cote, cal.cote)
                    enc.image(pixels, k)
                }
                avance((k + 1).toFloat() / cal.images)
            }
            withContext(Dispatchers.Default) { enc.fin() }
            return true
        } finally {
            withContext(Dispatchers.Default) { enc.close() }
        }
    }

    private class Encodeur(fichier: File, private val cal: CalendrierVideo) : AutoCloseable {
        private val codec = MediaCodec.createEncoderByType(MIME)
        private val info = MediaCodec.BufferInfo()
        private var piste = -1
        private var demarre = false
        private val muxer: MediaMuxer = run {
            try {
                val f = MediaFormat.createVideoFormat(MIME, cal.cote, cal.cote)
                f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                f.setInteger(MediaFormat.KEY_BIT_RATE, cal.debit)
                f.setInteger(MediaFormat.KEY_FRAME_RATE, cal.imagesParSeconde)
                f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                codec.start()
                MediaMuxer(fichier.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            } catch (e: Exception) {
                runCatching { codec.release() }
                throw e
            }
        }

        fun image(argb: IntArray, k: Int) {
            val i = entree()
            val img = codec.getInputImage(i) ?: error("Pas d'image d'entrée")
            ecris(img, argb, cal.cote)
            codec.queueInputBuffer(i, 0, cal.cote * cal.cote * 3 / 2, cal.instantUs(k), 0)
            vide(false)
        }

        fun fin() {
            val i = entree()
            codec.queueInputBuffer(i, 0, 0, cal.instantUs(cal.images), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            vide(true)
        }

        private fun entree(): Int {
            repeat(1_000) {
                val i = codec.dequeueInputBuffer(ATTENTE_US)
                if (i >= 0) return i
                vide(false)
            }
            error("L'encodeur ne prend plus d'image")
        }

        private fun vide(jusquAuBout: Boolean) {
            var attentes = 0
            while (true) {
                val o = codec.dequeueOutputBuffer(info, ATTENTE_US)
                when {
                    o == MediaCodec.INFO_TRY_AGAIN_LATER -> { if (!jusquAuBout || ++attentes > 500) return }
                    o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!demarre) { piste = muxer.addTrack(codec.outputFormat); muxer.start(); demarre = true }
                    }
                    o >= 0 -> {
                        val buf = codec.getOutputBuffer(o)
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                        if (buf != null && info.size > 0 && demarre) {
                            buf.position(info.offset); buf.limit(info.offset + info.size)
                            muxer.writeSampleData(piste, buf, info)
                        }
                        codec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }

        override fun close() {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (demarre) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }

        /** L'image ARGB dans les trois plans YUV 4:2:0 de l'encodeur (pas et écarts lus dans l'image, jamais supposés). */
        private fun ecris(img: Image, argb: IntArray, cote: Int) {
            val p = img.planes
            val y = p[0]; val u = p[1]; val v = p[2]
            val yb = y.buffer; val ub = u.buffer; val vb = v.buffer
            for (r in 0 until cote) {
                val ligne = r * cote
                val base = r * y.rowStride
                for (c in 0 until cote) yb.put(base + c * y.pixelStride, Yuv.y(argb[ligne + c]).toByte())
            }
            for (r in 0 until cote / 2) {
                for (c in 0 until cote / 2) {
                    val px = argb[(2 * r) * cote + 2 * c]
                    ub.put(r * u.rowStride + c * u.pixelStride, Yuv.u(px).toByte())
                    vb.put(r * v.rowStride + c * v.pixelStride, Yuv.v(px).toByte())
                }
            }
        }
    }
}

/** Les images de la vidéo : la carte recadrée au carré, et les chiffres d'Igor posés dessus. */
object ImageSurvol {
    /** [src] recadrée au centre et mise à l'échelle dans [dest] (carrée). */
    fun recadre(src: Bitmap, dest: Bitmap) {
        val c = Canvas(dest)
        val cote = minOf(src.width, src.height)
        val x = (src.width - cote) / 2; val y = (src.height - cote) / 2
        c.drawBitmap(src, Rect(x, y, x + cote, y + cote), Rect(0, 0, dest.width, dest.height), Paint(Paint.FILTER_BITMAP_FLAG))
    }

    /**
     * Pose sur [b] (modifiée sur place) l'œil d'Igor, le titre de la sortie et les chiffres du moment, en Barlow
     * ([police]), sur un voile sombre en bas. Rien d'une marque : les couleurs et la police d'Igor.
     */
    fun habille(b: Bitmap, titre: String, chiffres: String, police: Typeface?) {
        val c = Canvas(b)
        val w = b.width.toFloat(); val h = b.height.toFloat()
        val voile = Paint().apply { shader = LinearGradient(0f, h * 0.7f, 0f, h, 0x00131211, 0xE6131211.toInt(), Shader.TileMode.CLAMP) }
        c.drawRect(0f, h * 0.7f, w, h, voile)
        val rouge = 0xFFE0372F.toInt()
        val s = w * 0.05f
        val anneau = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = rouge; style = Paint.Style.STROKE; strokeWidth = s * 36f / 256f }
        c.drawCircle(w * 0.06f, h - w * 0.1f, s * 105f / 256f, anneau)
        c.drawCircle(w * 0.06f, h - w * 0.1f, s * 46f / 256f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = rouge })
        val texte = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFECE7DE.toInt(); textSize = w * 0.045f; typeface = police }
        c.drawText(titre, w * 0.1f, h - w * 0.085f, texte)
        texte.color = 0xFF9A948A.toInt(); texte.textSize = w * 0.032f
        c.drawText(chiffres, w * 0.1f, h - w * 0.04f, texte)
    }
}
