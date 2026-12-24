package work.igor.explorer.ecrans.sport.montagne

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.TextureView
import work.igor.commun.sport.montagne.ImageMontagne
import work.igor.explorer.ecrans.bloc.Gl
import work.igor.explorer.ecrans.bloc.GlAndroid
import java.nio.ByteBuffer

/** Le vrai OpenGL du téléphone, pour la montagne. */
object GlMontagneAndroid : GlMontagne, Gl by GlAndroid {
    override fun image(l: Int, h: Int, octets: ByteBuffer, proche: Boolean): Int {
        val t = IntArray(1); GLES30.glGenTextures(1, t, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, t[0]); GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, l, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, octets)
        val f = if (proche) GLES30.GL_NEAREST else GLES30.GL_LINEAR
        for ((k, v) in listOf(GLES30.GL_TEXTURE_MIN_FILTER to f, GLES30.GL_TEXTURE_MAG_FILTER to f, GLES30.GL_TEXTURE_WRAP_S to GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_TEXTURE_WRAP_T to GLES30.GL_CLAMP_TO_EDGE)) GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, k, v)
        return t[0]
    }
    override fun oublieImage(i: Int) = GLES30.glDeleteTextures(1, intArrayOf(i), 0)
    override fun lie(place: Int, image: Int) { GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + place); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, image) }
    override fun maillage(sommets: ByteBuffer, triangles: ByteBuffer): GlMontagne.Maillage {
        val a = IntArray(1); val b = IntArray(2); GLES30.glGenVertexArrays(1, a, 0); GLES30.glGenBuffers(2, b, 0); GLES30.glBindVertexArray(a[0])
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, b[0]); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, sommets.remaining(), sommets, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 0, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, b[1]); GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, triangles.remaining(), triangles, GLES30.GL_STATIC_DRAW)
        rends(); return GlMontagne.Maillage(a[0], b[0], b[1], triangles.remaining() / 4)
    }
    override fun dessine(m: GlMontagne.Maillage) { GLES30.glBindVertexArray(m.tableau); GLES30.glDrawElements(GLES30.GL_TRIANGLES, m.nombre, GLES30.GL_UNSIGNED_INT, 0) }
    override fun oublie(m: GlMontagne.Maillage) { GLES30.glDeleteVertexArrays(1, intArrayOf(m.tableau), 0); GLES30.glDeleteBuffers(2, intArrayOf(m.sommets, m.triangles), 0) }
    override fun bande(s: Gl.Sommets, octets: ByteBuffer, nombre: Int) {
        GLES30.glBindVertexArray(s.tableau); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, s.tampon); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, octets.remaining(), octets, GLES30.GL_DYNAMIC_DRAW)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, nombre)
    }
    override fun ecritProfondeur(oui: Boolean) = GLES30.glDepthMask(oui)
    override fun efface(l: Int, h: Int) { GLES30.glViewport(0, 0, l, h); GLES30.glClearColor(0f, 0f, 0f, 0f); GLES30.glClearDepthf(1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT) }
}

/**
 * La montagne à l'écran : transparente, posée sur le fond d'Igor Sport. Son fil dessine la dernière image demandée et rien
 * d'autre ; sans demande, il dort. [onRefus] : l'appareil ne sait pas la dessiner (appelé une fois, sur le fil principal).
 */
@SuppressLint("ViewConstructor")
class VueGlMontagne(contexte: Context, private val densite: Float, private val onRefus: () -> Unit) : TextureView(contexte), TextureView.SurfaceTextureListener {
    private var fil: Fil? = null
    private var image: ImageMontagne? = null

    init { isOpaque = false; surfaceTextureListener = this }

    fun montre(i: ImageMontagne) { image = i; fil?.montre(i) }

    override fun onSurfaceTextureAvailable(s: SurfaceTexture, l: Int, h: Int) { fil = Fil(s, l, h).also { f -> image?.let(f::montre) } }
    override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, l: Int, h: Int) { fil?.taille(l, h) }
    override fun onSurfaceTextureUpdated(s: SurfaceTexture) = Unit
    /** La surface est rendue par le fil, une fois son dernier dessin fini. */
    override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean { val f = fil; fil = null; f?.ferme(); return f == null }

    private inner class Fil(private val surface: SurfaceTexture, private var l: Int, private var h: Int) {
        private val h0 = HandlerThread("montagne").apply { start() }
        private val main = Handler(h0.looper)
        private var ecran: EGLDisplay = EGL14.EGL_NO_DISPLAY; private var contexte: EGLContext = EGL14.EGL_NO_CONTEXT; private var face: EGLSurface = EGL14.EGL_NO_SURFACE
        private var dessin: DessinMontagne? = null
        @Volatile private var voulue: ImageMontagne? = null
        private val dessine = Runnable { voulue?.let(::peins) }

        init { main.post { essaie { ouvre(); dessin = DessinMontagne(GlMontagneAndroid).also { it.prepare() } } } }

        fun montre(i: ImageMontagne) { voulue = i; main.removeCallbacks(dessine); main.post(dessine) }
        fun taille(nl: Int, nh: Int) { main.post { l = nl; h = nh; dessine.run() } }
        fun ferme() { main.post { libere(); surface.release(); h0.quitSafely() } }

        private fun essaie(f: () -> Unit) = try { f() } catch (x: Exception) { Log.w("IgorSport", "montagne : ${x.message}"); dessin = null; libere(); this@VueGlMontagne.post(onRefus); Unit }

        private fun ouvre() {
            ecran = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY); val v = IntArray(2); check(EGL14.eglInitialize(ecran, v, 0, v, 1)) { "EGL absent" }
            val c = config(4) ?: config(0) ?: error("aucune configuration")
            contexte = EGL14.eglCreateContext(ecran, c, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0); check(contexte != EGL14.EGL_NO_CONTEXT) { "OpenGL ES 3 absent" }
            face = EGL14.eglCreateWindowSurface(ecran, c, surface, intArrayOf(EGL14.EGL_NONE), 0); check(face != EGL14.EGL_NO_SURFACE) { "surface refusée" }
            check(EGL14.eglMakeCurrent(ecran, face, face, contexte)) { "contexte refusé" }
        }
        private fun config(lisse: Int): EGLConfig? {
            val r = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
            val a = intArrayOf(EGL14.EGL_RENDERABLE_TYPE, 0x40, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT, EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 24, EGL14.EGL_SAMPLE_BUFFERS, if (lisse > 0) 1 else 0, EGL14.EGL_SAMPLES, lisse, EGL14.EGL_NONE)
            return if (EGL14.eglChooseConfig(ecran, a, 0, r, 0, 1, n, 0) && n[0] > 0) r[0] else null
        }
        private fun peins(i: ImageMontagne) = essaie {
            val d = dessin ?: return@essaie
            d.dessine(i, l, h, densite)
            // Une surface partie pendant le dessin n'est pas un refus de l'appareil.
            if (!EGL14.eglSwapBuffers(ecran, face) && EGL14.eglGetError() == EGL14.EGL_CONTEXT_LOST) error("contexte perdu")
        }
        private fun libere() {
            if (ecran == EGL14.EGL_NO_DISPLAY) return
            EGL14.eglMakeCurrent(ecran, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (face != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(ecran, face); if (contexte != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(ecran, contexte)
            EGL14.eglReleaseThread(); ecran = EGL14.EGL_NO_DISPLAY; face = EGL14.EGL_NO_SURFACE; contexte = EGL14.EGL_NO_CONTEXT
        }
    }
}
