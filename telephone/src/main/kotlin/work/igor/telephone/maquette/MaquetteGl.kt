package work.igor.telephone.maquette

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import work.igor.commun.maquette.Geometrie
import work.igor.commun.maquette.ImageMaquette
import work.igor.commun.maquette.Lumiere
import work.igor.commun.maquette.ProgrammeMaquette
import java.nio.ByteBuffer
import java.nio.ByteOrder

/*
 * Le dessin de la maquette par la carte graphique (OpenGL ES 2) : un seul fil et un seul contexte pour toute l'application,
 * une surface par page qui la montre. Rien ne tourne ici tout seul : une image est dessinée quand la page en demande une
 * ([Toile.dessine]). Plus aucune page ne la montre : tout est rendu à la machine. La carte graphique refuse (vieil appareil,
 * mémoire pleine) : [indisponible] passe à vrai, et les pages montrent leurs tuiles.
 */
internal object MaquetteGl {
    var indisponible by mutableStateOf(false)
        private set
    private const val TAG = "Maquette"
    private val fil: Handler by lazy { Handler(HandlerThread("maquette").apply { start() }.looper) }
    private val ecran = Handler(Looper.getMainLooper())

    private var affichage: EGLDisplay? = null
    private var config: EGLConfig? = null
    private var contexte: EGLContext? = null
    private val surfaces = HashMap<Toile, EGLSurface>()
    private val pieces = HashMap<MaquettePrete, Pieces>()

    /** La surface d'une page. Ses fonctions s'appellent du fil de l'écran. */
    class Toile(private val texture: SurfaceTexture, private val prete: MaquettePrete) : ToileMaquette {
        private class Demande(val im: ImageMaquette, val cuites: Map<String, ByteArray>, val l: Int, val h: Int, val vif: FloatArray, val vif2: FloatArray)
        private val attend = java.util.concurrent.atomic.AtomicReference<Demande?>(null)
        @Volatile private var fermee = false

        /** Dessine cette image ; une plus récente remplace celle qui attendait. */
        override fun dessine(im: ImageMaquette, l: Int, h: Int, vif: FloatArray, vif2: FloatArray) {
            if (fermee || l <= 0 || h <= 0) return
            // Les lumières sont lues ici (fil de l'écran) : le dessin n'en reçoit qu'une copie de la liste.
            if (attend.getAndSet(Demande(im, prete.cuites.toMap(), l, h, vif, vif2)) == null) fil.post {
                val d = attend.getAndSet(null) ?: return@post
                if (fermee) return@post
                try { image(this, texture, prete, d.im, d.cuites, d.l, d.h, d.vif, d.vif2) } catch (e: Throwable) { panne(e) }
            }
        }

        /** La page s'en va : la surface est rendue, puis la texture d'Android. */
        override fun ferme() { fermee = true; fil.post { runCatching { lache(this) }; texture.release() } }
    }

    private fun panne(e: Throwable) {
        Log.w(TAG, "La maquette ne se dessine pas ici : ${e.message}")
        runCatching { detruit() }
        ecran.post { indisponible = true }
    }

    private fun ouvre() {
        if (contexte != null) return
        val d = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(d != EGL14.EGL_NO_DISPLAY && EGL14.eglInitialize(d, IntArray(1), 0, IntArray(1), 0)) { "pas d'écran EGL" }
        affichage = d
        fun choisit(lissage: Int): EGLConfig? {
            val c = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
            val a = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT, EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 16, EGL14.EGL_SAMPLE_BUFFERS, if (lissage > 0) 1 else 0, EGL14.EGL_SAMPLES, lissage, EGL14.EGL_NONE,
            )
            return if (EGL14.eglChooseConfig(d, a, 0, c, 0, 1, n, 0) && n[0] > 0) c[0] else null
        }
        val c = checkNotNull(choisit(4) ?: choisit(0)) { "aucun réglage OpenGL ES 2" }
        config = c
        val x = EGL14.eglCreateContext(d, c, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
        check(x != null && x != EGL14.EGL_NO_CONTEXT) { "pas de contexte OpenGL ES 2" }
        contexte = x
    }

    private fun image(t: Toile, texture: SurfaceTexture, prete: MaquettePrete, im: ImageMaquette, cuites: Map<String, ByteArray>, l: Int, h: Int, vif: FloatArray, vif2: FloatArray, encore: Boolean = true) {
        ouvre()
        val s = surfaces[t] ?: EGL14.eglCreateWindowSurface(affichage, config, texture, intArrayOf(EGL14.EGL_NONE), 0).also {
            // La page est partie entre-temps : rien à dessiner, et ce n'est pas une panne.
            if (it == null || it == EGL14.EGL_NO_SURFACE) { if (surfaces.isEmpty()) detruit(); return }
            surfaces[t] = it
        }
        if (!EGL14.eglMakeCurrent(affichage, s, s, contexte)) {
            if (encore && EGL14.eglGetError() == EGL14.EGL_CONTEXT_LOST) { detruit(); image(t, texture, prete, im, cuites, l, h, vif, vif2, false); return }
            error("surface refusée")
        }
        pieces.getOrPut(prete) { Pieces(prete) }.also { it.pages += t }.dessine(im, cuites, l, h, vif, vif2)
        if (EGL14.eglSwapBuffers(affichage, s)) return
        // Le contexte est perdu (la machine a eu besoin de sa mémoire) : tout est refait une fois.
        val e = EGL14.eglGetError()
        if (e == EGL14.EGL_CONTEXT_LOST && encore) { detruit(); image(t, texture, prete, im, cuites, l, h, vif, vif2, false) }
        else if (e == EGL14.EGL_BAD_SURFACE || e == EGL14.EGL_BAD_NATIVE_WINDOW) lache(t)   // la page vient de partir
        else if (e != EGL14.EGL_SUCCESS) error("échange refusé ($e)")
    }

    private fun lache(t: Toile) {
        val s = surfaces.remove(t) ?: return
        val finies = pieces.filterValues { it.pages.remove(t); it.pages.isEmpty() }
        if (finies.isNotEmpty() && EGL14.eglMakeCurrent(affichage, s, s, contexte)) finies.values.forEach { it.rend() }
        finies.keys.forEach { pieces.remove(it) }
        EGL14.eglMakeCurrent(affichage, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(affichage, s)
        if (surfaces.isEmpty()) detruit()
    }

    /** (L'écran EGL, partagé avec le reste de l'application, n'est jamais fermé.) */
    private fun detruit() {
        val d = affichage ?: return
        EGL14.eglMakeCurrent(d, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        surfaces.values.forEach { EGL14.eglDestroySurface(d, it) }
        surfaces.clear(); pieces.clear()
        contexte?.let { EGL14.eglDestroyContext(d, it) }
        contexte = null; config = null; affichage = null
    }

    /** Ce qu'une maquette garde sur la carte graphique : ses sommets, ses lumières, ses programmes. */
    private class Pieces(private val prete: MaquettePrete) {
        val pages = HashSet<Toile>()
        private val g = prete.geometrie   // les murs et le tour du plan ; les boîtes envoyées : [boites]
        private var boites: Geometrie? = null
        private var ombres: ByteArray? = null
        private val tampon = IntArray(2); private val images = IntArray(2)   // les lumières, puis les ombres et le jour
        private class Programme(val id: Int) { private val places = HashMap<String, Int>(); fun u(n: String) = places.getOrPut(n) { GLES20.glGetUniformLocation(id, n) } }
        private val programmes = HashMap<Int, Programme>()
        /** Les lampes rangées dans l'image des lumières, quatre par paquet, et leur lumière déjà envoyée. */
        private var rangs: List<String>? = null
        private val envoyees = HashMap<Int, List<ByteArray?>>()
        private var colonnes = 1; private var rangees = 1
        private val plafond: Int
        private val paquetsMax: Int

        init {
            val v = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, v, 0); plafond = (v[0].coerceAtLeast(2048) / Lumiere.LY).coerceAtLeast(1)
            // Neuf vecteurs par paquet, une douzaine pour le reste : au-delà, les lampes en trop n'éclairent pas la maquette.
            GLES20.glGetIntegerv(GLES20.GL_MAX_FRAGMENT_UNIFORM_VECTORS, v, 0); paquetsMax = ((v[0] - 12) / 9).coerceIn(1, 12)
            GLES20.glGenBuffers(2, tampon, 0); GLES20.glGenTextures(2, images, 0)
            envoie()
        }

        /** Les boîtes et l'ombre à leur pied ; renvoyées quand « Placer » a bougé un meuble. */
        private fun envoie() {
            val s = prete.geometrie
            if (s !== boites) {
                boites = s
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, tampon[0])
                val b = ByteBuffer.allocateDirect(s.sommets.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(s.sommets).apply { position(0) }
                GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, s.sommets.size * 4, b, GLES20.GL_STATIC_DRAW)
            }
            val contact = prete.contact
            if (contact !== ombres) {
                ombres = contact
                val n = Lumiere.LX * Lumiere.LY; val o = ByteBuffer.allocateDirect(n * 4)
                for (i in 0 until n) { o.put(contact[i]); o.put(prete.jour[i]); o.put(0); o.put(0) }
                image2(GLES20.GL_TEXTURE1, images[1], Lumiere.LX, Lumiere.LY, o.apply { position(0) })
            }
        }

        private fun image2(unite: Int, t: Int, l: Int, h: Int, d: ByteBuffer?) {
            GLES20.glActiveTexture(unite); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t)
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, l, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, d)
            for ((k, x) in listOf(GLES20.GL_TEXTURE_MIN_FILTER to GLES20.GL_LINEAR, GLES20.GL_TEXTURE_MAG_FILTER to GLES20.GL_LINEAR, GLES20.GL_TEXTURE_WRAP_S to GLES20.GL_CLAMP_TO_EDGE, GLES20.GL_TEXTURE_WRAP_T to GLES20.GL_CLAMP_TO_EDGE))
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, k, x)
        }

        private fun compile(genre: Int, texte: String): Int {
            val s = GLES20.glCreateShader(genre); GLES20.glShaderSource(s, texte); GLES20.glCompileShader(s)
            val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { "programme refusé : " + GLES20.glGetShaderInfoLog(s) }
            return s
        }
        /** Un programme par nombre de paquets allumés, gardé. */
        private fun programme(paquets: Int): Programme = programmes.getOrPut(paquets) {
            val p = GLES20.glCreateProgram()
            val a = compile(GLES20.GL_VERTEX_SHADER, ProgrammeMaquette.sommets(g)); val b = compile(GLES20.GL_FRAGMENT_SHADER, ProgrammeMaquette.points(g, prete.lumiere, paquets))
            GLES20.glAttachShader(p, a); GLES20.glAttachShader(p, b)
            listOf("p", "n", "t", "e").forEachIndexed { i, n -> GLES20.glBindAttribLocation(p, i, n) }
            GLES20.glLinkProgram(p); GLES20.glDeleteShader(a); GLES20.glDeleteShader(b)
            val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
            check(ok[0] != 0) { "programme non lié : " + GLES20.glGetProgramInfoLog(p) }
            Programme(p)
        }

        /** Les lumières calculées depuis la dernière image sont envoyées ; l'image entière est refaite si les lampes ont changé. */
        private fun lumieres(cuites: Map<String, ByteArray>): List<String> {
            val ids = cuites.keys.sorted()
            if (ids != rangs) {
                rangs = ids; envoyees.clear()
                val n = ((ids.size + 3) / 4).coerceAtLeast(1)
                rangees = minOf(n, plafond); colonnes = (n + plafond - 1) / plafond
                image2(GLES20.GL_TEXTURE0, images[0], Lumiere.LX * colonnes, Lumiere.LY * rangees, null)
            }
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, images[0])
            ids.chunked(4).forEachIndexed { p, quatre ->
                val l = quatre.map { cuites[it] }; val avant = envoyees[p]
                if (avant != null && avant.size == l.size && avant.indices.all { avant[it] === l[it] }) return@forEachIndexed
                val n = Lumiere.LX * Lumiere.LY; val b = ByteBuffer.allocateDirect(n * 4)
                for (i in 0 until n) for (k in 0..3) b.put(l.getOrNull(k)?.get(i) ?: 0)
                GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, p / rangees * Lumiere.LX, p % rangees * Lumiere.LY, Lumiere.LX, Lumiere.LY, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, b.apply { position(0) })
                envoyees[p] = l
            }
            return ids
        }

        fun dessine(im: ImageMaquette, cuites: Map<String, ByteArray>, l: Int, h: Int, vif: FloatArray, vif2: FloatArray) {
            envoie()
            val ids = lumieres(cuites)
            // Seuls les paquets des lampes qui éclairent sont lus.
            val vues = im.lampes.mapNotNull { a -> ids.indexOf(a.id).takeIf { it >= 0 }?.let { it to a } }
            val paquets = vues.map { it.first / 4 }.distinct().take(paquetsMax); val np = paquets.size.coerceAtLeast(1)
            val c = FloatArray(np * 12); val s = FloatArray(np * 12); val k = FloatArray(np) { paquets.getOrElse(it) { 0 }.toFloat() }
            for ((r, a) in vues) {
                val p = paquets.indexOf(r / 4); if (p < 0) continue
                val o = (p * 4 + r % 4) * 3
                c[o] = a.r; c[o + 1] = a.v; c[o + 2] = a.b; s[o] = a.x; s[o + 1] = a.y; s[o + 2] = a.z
            }
            val p = programme(np)
            GLES20.glUseProgram(p.id); GLES20.glViewport(0, 0, l, h); GLES20.glEnable(GLES20.GL_DEPTH_TEST)
            GLES20.glClearColor(0f, 0f, 0f, 0f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, images[1])
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, tampon[0]); places()
            GLES20.glUniform1i(p.u("L"), 0); GLES20.glUniform1i(p.u("A"), 1)
            GLES20.glUniform3fv(p.u("E0"), 1, vif, 0); GLES20.glUniform3fv(p.u("E1"), 1, vif2, 0)
            GLES20.glUniformMatrix4fv(p.u("m"), 1, false, im.m, 0); GLES20.glUniform2f(p.u("vue"), im.vueX, im.vueY)
            GLES20.glUniform1f(p.u("hm"), 1f); GLES20.glUniform1f(p.u("vol"), 1 - im.volet); GLES20.glUniform3f(p.u("cj"), im.jr, im.jv, im.jb)
            GLES20.glUniform3fv(p.u("c[0]"), np * 4, c, 0); GLES20.glUniform3fv(p.u("s[0]"), np * 4, s, 0); GLES20.glUniform1fv(p.u("k[0]"), np, k, 0)
            GLES20.glUniform2f(p.u("LG"), colonnes.toFloat(), rangees.toFloat())
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, boites?.nombre ?: 0)
            // Ce qui circule (les paquets du réseau) : quelques boîtes, renvoyées à chaque image.
            val mobiles = prete.mobiles
            if (mobiles.isNotEmpty()) {
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, tampon[1])
                val b = ByteBuffer.allocateDirect(mobiles.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(mobiles).apply { position(0) }
                GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, mobiles.size * 4, b, GLES20.GL_STREAM_DRAW); places()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mobiles.size / Geometrie.PAS)
            }
        }

        /** Où lire chaque nombre d'un sommet, dans le tampon du moment. */
        private fun places() { for ((i, x) in listOf(3 to 0, 3 to 12, 2 to 24, 2 to 32).withIndex()) { GLES20.glEnableVertexAttribArray(i); GLES20.glVertexAttribPointer(i, x.first, GLES20.GL_FLOAT, false, Geometrie.PAS * 4, x.second) } }

        fun rend() { GLES20.glDeleteBuffers(2, tampon, 0); GLES20.glDeleteTextures(2, images, 0); programmes.values.forEach { GLES20.glDeleteProgram(it.id) }; programmes.clear() }
    }
}
