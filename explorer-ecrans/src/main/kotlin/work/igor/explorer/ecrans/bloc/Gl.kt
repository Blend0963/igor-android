package work.igor.explorer.ecrans.bloc

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Les quelques ordres d'OpenGL ES 3 dont le bloc a besoin ; les essais les enregistrent et les rejouent ailleurs. */
interface Gl {
    /** Un programme compilé ; lève une exception avec le message du pilote s'il refuse. */
    fun programme(sommets: String, couleurs: String): Int
    fun uniforme(programme: Int, nom: String): Int
    fun attribut(programme: Int, nom: String): Int
    fun utilise(programme: Int)
    /** Un tableau de sommets de [octets], chaque attribut : (place, nombre, type GL, normalisé, décalage). Rend (tableau, tampon). */
    fun sommets(octets: ByteBuffer, pas: Int, attributs: List<Attribut>): Sommets
    fun oublie(s: Sommets)
    fun oublieProgramme(programme: Int)
    fun entier(u: Int, v: Int)
    fun reels(u: Int, vararg v: Float)
    fun points(u: Int, xy: FloatArray)
    fun matrice(u: Int, m: FloatArray)
    fun active(quoi: Int, oui: Boolean)
    fun melange(source: Int, dest: Int)
    fun profondeur(ecrit: Boolean, fonction: Int)
    fun ecritCouleur(oui: Boolean)
    fun faces(avant: Int, cachees: Int)
    /** La profondeur remise au plus loin, sur toute sa plage. */
    fun videProfondeur()
    fun dessine(s: Sommets, nombre: Int)
    /** Rien ne reste attaché après nous. */
    fun rends()

    data class Attribut(val place: Int, val nombre: Int, val type: Int, val norme: Boolean, val ou: Int)
    data class Sommets(val tableau: Int, val tampon: Int)

    companion object {
        const val COURT = GLES30.GL_SHORT; const val OCTET = GLES30.GL_BYTE; const val REEL = GLES30.GL_FLOAT
        const val MELANGE = GLES30.GL_BLEND; const val PROFONDEUR = GLES30.GL_DEPTH_TEST; const val FACES = GLES30.GL_CULL_FACE; const val POCHOIR = GLES30.GL_STENCIL_TEST; const val CISEAUX = GLES30.GL_SCISSOR_TEST
        const val UN = GLES30.GL_ONE; const val ZERO = GLES30.GL_ZERO; const val RESTE = GLES30.GL_ONE_MINUS_SRC_ALPHA
        const val PLUS_PRES = GLES30.GL_LEQUAL; const val TOUJOURS = GLES30.GL_ALWAYS; const val DIRECT = GLES30.GL_CCW; const val DERRIERE = GLES30.GL_BACK
        fun octets(n: Int): ByteBuffer = ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder())
    }
}

/** Le vrai OpenGL du téléphone, sur le fil qui dessine la carte. */
object GlAndroid : Gl {
    override fun programme(sommets: String, couleurs: String): Int {
        fun un(type: Int, texte: String): Int {
            val s = GLES30.glCreateShader(type); GLES30.glShaderSource(s, texte); GLES30.glCompileShader(s)
            val ok = IntArray(1); GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) { val mot = GLES30.glGetShaderInfoLog(s); GLES30.glDeleteShader(s); error("shader refusé : $mot") }
            return s
        }
        val v = un(GLES30.GL_VERTEX_SHADER, sommets); val f = un(GLES30.GL_FRAGMENT_SHADER, couleurs)
        val p = GLES30.glCreateProgram(); GLES30.glAttachShader(p, v); GLES30.glAttachShader(p, f); GLES30.glLinkProgram(p)
        GLES30.glDeleteShader(v); GLES30.glDeleteShader(f)
        val ok = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) { val mot = GLES30.glGetProgramInfoLog(p); GLES30.glDeleteProgram(p); error("programme refusé : $mot") }
        return p
    }
    override fun uniforme(programme: Int, nom: String) = GLES30.glGetUniformLocation(programme, nom)
    override fun attribut(programme: Int, nom: String) = GLES30.glGetAttribLocation(programme, nom)
    override fun utilise(programme: Int) = GLES30.glUseProgram(programme)
    override fun sommets(octets: ByteBuffer, pas: Int, attributs: List<Gl.Attribut>): Gl.Sommets {
        val a = IntArray(1); val b = IntArray(1)
        GLES30.glGenVertexArrays(1, a, 0); GLES30.glGenBuffers(1, b, 0)
        GLES30.glBindVertexArray(a[0]); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, b[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, octets.remaining(), octets, GLES30.GL_STATIC_DRAW)
        for (t in attributs) if (t.place >= 0) { GLES30.glEnableVertexAttribArray(t.place); GLES30.glVertexAttribPointer(t.place, t.nombre, t.type, t.norme, pas, t.ou) }
        rends()
        return Gl.Sommets(a[0], b[0])
    }
    override fun oublie(s: Gl.Sommets) { GLES30.glDeleteVertexArrays(1, intArrayOf(s.tableau), 0); GLES30.glDeleteBuffers(1, intArrayOf(s.tampon), 0) }
    override fun oublieProgramme(programme: Int) = GLES30.glDeleteProgram(programme)
    override fun entier(u: Int, v: Int) = GLES30.glUniform1i(u, v)
    override fun reels(u: Int, vararg v: Float) = when (v.size) { 1 -> GLES30.glUniform1f(u, v[0]); 2 -> GLES30.glUniform2f(u, v[0], v[1]); else -> GLES30.glUniform3f(u, v[0], v[1], v[2]) }
    override fun points(u: Int, xy: FloatArray) = GLES30.glUniform2fv(u, xy.size / 2, xy, 0)
    override fun matrice(u: Int, m: FloatArray) = GLES30.glUniformMatrix4fv(u, 1, false, m, 0)
    override fun active(quoi: Int, oui: Boolean) = if (oui) GLES30.glEnable(quoi) else GLES30.glDisable(quoi)
    override fun melange(source: Int, dest: Int) { GLES30.glBlendEquation(GLES30.GL_FUNC_ADD); GLES30.glBlendFunc(source, dest) }
    override fun profondeur(ecrit: Boolean, fonction: Int) { GLES30.glDepthMask(ecrit); GLES30.glDepthFunc(fonction) }
    override fun ecritCouleur(oui: Boolean) = GLES30.glColorMask(oui, oui, oui, oui)
    override fun faces(avant: Int, cachees: Int) { GLES30.glFrontFace(avant); GLES30.glCullFace(cachees) }
    override fun videProfondeur() { GLES30.glDepthRangef(0f, 1f); GLES30.glDepthMask(true); GLES30.glClearDepthf(1f); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT) }
    override fun dessine(s: Gl.Sommets, nombre: Int) { GLES30.glBindVertexArray(s.tableau); GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, nombre) }
    override fun rends() { GLES30.glBindVertexArray(0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0) }
}
