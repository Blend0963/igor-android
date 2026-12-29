package work.igor.commun.maquette

import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/*
 * La maquette en trois dimensions (croquis 192, 193 et 205), la même que celle du mur : des boîtes. Ici, les calculs seuls, sans
 * dessin ni Android : ils sont essayés, et le dessin (OpenGL au téléphone, un rendu logiciel dans les essais) les reprend tels
 * quels. Par sommet, [PAS] nombres : position (3), normale (3), teinte, genre, et la normale du mur extérieur (2).
 * [libres] : des formes toutes faites en plus des boîtes ([Volumes]), en points du plan ; la maison n'en a pas.
 */
class Geometrie(val plan: PlanMaison, libres: FloatArray = FloatArray(0)) {
    val cadre = plan.cadre
    val hauteur = plan.hauteur
    val large = cadre.x1 - cadre.x0
    val profond = cadre.y1 - cadre.y0
    /** Le milieu du plan : la maquette tourne autour. */
    val cx = floor((cadre.x0 + cadre.x1) / 2)
    val cy = floor((cadre.y0 + cadre.y1) / 2)
    /** La façade où est la fenêtre. */
    internal val facadeFenetre: Pair<Float, Float>? = plan.fenetre?.let(::facade)

    val sommets: FloatArray
    /** Le nombre de sommets. */
    val nombre: Int get() = sommets.size / PAS

    private val s = ArrayList<Float>(40_000)

    init {
        construit()
        sommets = if (libres.isEmpty()) s.toFloatArray() else s.toFloatArray() + autourDuMilieu(libres)
        s.clear()
    }

    /** Des sommets en points du plan, ramenés autour du milieu comme les autres. */
    fun autourDuMilieu(libres: FloatArray): FloatArray = libres.copyOf().also { l -> for (i in 0 until l.size / PAS) { l[i * PAS] -= cx; l[i * PAS + 1] -= cy } }

    private fun face(p: Array<FloatArray>, nx: Float, ny: Float, nz: Float, teinte: Float, genre: Int, ext: Pair<Float, Float>?) {
        for (k in ORDRE) { val q = p[k]; s.add(q[0]); s.add(q[1]); s.add(q[2]); s.add(nx); s.add(ny); s.add(nz); s.add(teinte); s.add(genre.toFloat()); s.add(ext?.first ?: 0f); s.add(ext?.second ?: 0f) }
    }

    private fun boite(ax0: Float, ay0: Float, ax1: Float, ay1: Float, b: Float, h: Float, t: Float, g: Int, ext: Pair<Float, Float>? = null) {
        val x0 = ax0 - cx; val x1 = ax1 - cx; val y0 = ay0 - cy; val y1 = ay1 - cy
        fun p(x: Float, y: Float, z: Float) = floatArrayOf(x, y, z)
        face(arrayOf(p(x0, y0, h), p(x1, y0, h), p(x1, y1, h), p(x0, y1, h)), 0f, 0f, 1f, t, g, ext)
        face(arrayOf(p(x0, y0, b), p(x1, y0, b), p(x1, y0, h), p(x0, y0, h)), 0f, -1f, 0f, t, g, ext)
        face(arrayOf(p(x1, y1, b), p(x0, y1, b), p(x0, y1, h), p(x1, y1, h)), 0f, 1f, 0f, t, g, ext)
        face(arrayOf(p(x0, y1, b), p(x0, y0, b), p(x0, y0, h), p(x0, y1, h)), -1f, 0f, 0f, t, g, ext)
        face(arrayOf(p(x1, y0, b), p(x1, y1, b), p(x1, y1, h), p(x1, y0, h)), 1f, 0f, 0f, t, g, ext)
    }

    /** La façade d'un mur extérieur (il touche le tour du plan et il est mince) : il s'abaisse quand on le regarde de face. */
    fun facade(m: Rectangle): Pair<Float, Float>? = when {
        m.x0 == cadre.x0 && m.x1 - m.x0 <= MINCE -> -1f to 0f
        m.x1 == cadre.x1 && m.x1 - m.x0 <= MINCE -> 1f to 0f
        m.y0 == cadre.y0 && m.y1 - m.y0 <= MINCE -> 0f to -1f
        m.y1 == cadre.y1 && m.y1 - m.y0 <= MINCE -> 0f to 1f
        else -> null
    }

    /** Une boîte à l'intérieur de la fenêtre ([a] : le retrait le long du mur ; [b] et [c] : l'épaisseur). */
    internal fun dansFenetre(a: Float, b: Float, c: Float): Rectangle? {
        val f = plan.fenetre ?: return null; val fe = facadeFenetre ?: return null
        return if (fe.first == 0f) (if (fe.second < 0) Rectangle(f.x0 + a, f.y0 + b, f.x1 - a, f.y0 + c) else Rectangle(f.x0 + a, f.y1 - c, f.x1 - a, f.y1 - b))
        else if (fe.first < 0) Rectangle(f.x0 + b, f.y0 + a, f.x0 + c, f.y1 - a) else Rectangle(f.x1 - c, f.y0 + a, f.x1 - b, f.y1 - a)
    }

    private fun construit() {
        val c = cadre
        boite(c.x0 - 12, c.y0 - 12, c.x1 + 12, c.y1 + 12, -26f, -1f, .8f, SOCLE)
        face(arrayOf(floatArrayOf(c.x0 - cx, c.y0 - cy, 0f), floatArrayOf(c.x1 - cx, c.y0 - cy, 0f), floatArrayOf(c.x1 - cx, c.y1 - cy, 0f), floatArrayOf(c.x0 - cx, c.y1 - cy, 0f)), 0f, 0f, 1f, 1f, SOL, null)
        plan.murs.forEach { boite(it.x0, it.y0, it.x1, it.y1, 0f, hauteur, 1f, MUR, facade(it)) }
        val f = plan.fenetre; val fe = facadeFenetre
        if (f != null && fe != null) boite(f.x0, f.y0, f.x1, f.y1, 0f, 26f, 1f, MUR, fe)
        plan.meubles.forEach { boite(it.x0, it.y0, it.x1, it.y1, it.b, it.h, it.teinte, it.genre) }
        plan.plante?.let { (px, py) ->
            boite(px - 24, py - 24, px + 24, py + 24, 0f, 34f, 1.2f, MEUBLE)
            for (i in 0 until 9) {
                val a = i * .7f; val r = 46f; val x = px - cx; val y = py - cy; val dx = cos(a); val dy = sin(a); val h = 74f + (i % 3) * 16
                face(arrayOf(floatArrayOf(x, y, 32f), floatArrayOf(x + dx * r * .5f - dy * 9, y + dy * r * .5f + dx * 9, h), floatArrayOf(x + dx * r, y + dy * r, h - 12),
                    floatArrayOf(x + dx * r * .5f + dy * 9, y + dy * r * .5f - dx * 9, h)), 0f, 0f, 1f, 1f, FEUILLE, null)
            }
        }
        if (fe != null) dansFenetre(2f, 14f, 24f)?.let { boite(it.x0, it.y0, it.x1, it.y1, 26f, hauteur - 4, 1f, VOLET, fe) }
    }

    companion object {
        const val PAS = 10
        const val SOL = 0; const val MUR = 1; const val MEUBLE = 2; const val SOCLE = 3; const val FEUILLE = 4; const val VOLET = 5
        /** Deux couleurs vives, sans lumière reçue (les filets des machines). */
        const val VIF = 6; const val VIF2 = 7
        private const val MINCE = 60f
        private val ORDRE = intArrayOf(0, 1, 2, 0, 2, 3)
    }
}
