package work.igor.commun.maquette

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/** D'où l'on regarde : [a] le tour, [i] l'inclinaison (au ras : petit ; d'en haut : grand), [z] l'approche. */
data class Angle(val a: Float, val i: Float, val z: Float = 1f)

/** Un point de la maquette à l'écran, de 0 à 1 dans son cadre. */
data class PointEcran(val x: Float, val y: Float)

/**
 * Le regard porté sur la maquette et ses gestes, comme au mur : un doigt tourne et penche (avec de l'élan), deux doigts
 * approchent, un double appui (ou 30 secondes sans y toucher) ramène à l'angle de la page. [avance] fait un pas d'animation et
 * dit s'il en faut un autre : sans mouvement, rien n'est redessiné. Les temps sont en millisecondes, donnés par l'appelant.
 */
class VueMaquette(private val g: Geometrie, repos: Angle, private val baisse: Float = 0f) {
    /** Faux : la maquette reste comme on l'a mise (« Placer »). */
    var revient = true
    var repos = repos; private set
    private var va = repos.a; private var vi = repos.i; private var vz = repos.z
    private var ba = repos.a; private var bi = repos.i; private var bz = repos.z
    val angle: Angle get() = Angle(va, vi, vz)

    /** Ce que la page veut, et ce qui est montré : le jour (0 à 1), le volet (0 fermé, 1 ouvert), la force de chaque lampe. */
    var jourVoulu = .12f; var voletVoulu = 0f
    var jour = .12f; private set
    var volet = 0f; private set
    private val forces = HashMap<String, Float>()
    private var lampes: List<LampeMaquette> = emptyList()
    fun force(id: String): Float = forces[id] ?: 0f

    private var vit = 0f; private var vitI = 0f
    private var doigts = 0; private var bouge = 0f; private var dernierAppui = Long.MIN_VALUE / 2; private var dernierGeste = 0L
    /** Quand revenir à l'angle de la page (null : on y est, ou on y touche). */
    var retourA: Long? = null; private set

    /** Les lampes posées ; [toutDeSuite] : sans fondu (la première image, une capture). */
    fun lampes(l: List<LampeMaquette>, toutDeSuite: Boolean = false) {
        lampes = l
        forces.keys.retainAll(l.map { it.id }.toSet())
        l.forEach { if (toutDeSuite || it.id !in forces) forces[it.id] = if (toutDeSuite && it.allumee) it.force else forces[it.id] ?: 0f }
    }
    /** Tout est à sa place, sans mouvement. */
    fun pose(jour: Float, volet: Float) { jourVoulu = jour; voletVoulu = volet; this.jour = jour; this.volet = volet; va = ba; vi = bi; vz = bz; lampes.forEach { forces[it.id] = if (it.allumee) it.force else 0f } }

    private fun auPlusPres(a: Float) = a + ((ba - a) / TOUR).roundToInt() * TOUR
    private fun droit(z: Float) { ba = auPlusPres(repos.a); bi = repos.i; bz = z; vit = 0f; vitI = 0f }
    /** L'angle d'une page : la maquette y va en douceur. */
    fun va(vers: Angle) { repos = vers; droit(vers.z); retourA = null }

    // --- les doigts
    fun poseDoigt(t: Long) { doigts++; vit = 0f; vitI = 0f; if (doigts == 1) bouge = 0f; dernierGeste = t; retourA = null }
    /** Un doigt a glissé de ([dx], [dy]) sur une maquette large de [largeur] (la même unité), en [ms] millisecondes. */
    fun glisse(dx: Float, dy: Float, largeur: Float, t: Long) {
        val ms = max(8L, t - dernierGeste).toFloat(); val k = 3.6f / largeur
        ba -= dx * k; bi += dy * k * .8f
        vit = -dx * k / ms * 1000 * .55f; vitI = dy * k * .8f / ms * 1000 * .35f
        dernierGeste = t
    }
    /** Le chemin parcouru par les doigts, en dp : un appui n'en fait presque pas. */
    fun chemin(d: Float) { bouge += d }
    fun approche(rapport: Float, t: Long) { bz *= rapport; dernierGeste = t }
    fun leveDoigt(t: Long) {
        doigts = max(0, doigts - 1)
        if (t - dernierGeste > 80) { vit = 0f; vitI = 0f }
        if (doigts == 0) {
            if (bouge < 10) { if (t - dernierAppui < 320) droit(1f); dernierAppui = t }
            retourA = if (revient) t + RETOUR_MS else null
        }
    }

    private fun vers(x: Float, y: Float, dt: Float, k: Float): Float { val d = y - x; return if (abs(d) < .002f) y else x + d * (1 - exp(-dt * k)) }

    /** Un pas de [dt] secondes ([t] : l'heure des gestes). Vrai : il en faut un autre. */
    fun avance(dt0: Float, t: Long): Boolean {
        val dt = dt0.coerceIn(0f, .05f); var encore = false
        retourA?.let { if (t >= it) { droit(repos.z); retourA = null } }
        if (doigts == 0) {
            if (abs(vit) > .02f || abs(vitI) > .02f) { ba += vit * dt; bi += vitI * dt; vit *= exp(-dt * 3.2f); vitI *= exp(-dt * 5f); encore = true } else { vit = 0f; vitI = 0f }
        }
        bi = bi.coerceIn(I_MIN, I_MAX); bz = bz.coerceIn(Z_MIN, Z_MAX)
        fun pas(x: Float, y: Float, k: Float) = vers(x, y, dt, k).also { if (it != x) encore = true }
        va = pas(va, ba, 14f); vi = pas(vi, bi, 14f); vz = pas(vz, bz, 12f)
        jour = pas(jour, jourVoulu, 5f); volet = pas(volet, voletVoulu, 2.2f)
        for (l in lampes) forces[l.id] = pas(force(l.id), if (l.allumee) l.force else 0f, 4.5f)
        return encore
    }

    /** La matrice du regard (colonnes d'abord, comme OpenGL) : toute la maquette tient dans [l] × [h], quel que soit l'angle. */
    fun matrice(l: Float, h: Float): FloatArray {
        val f = 1 / tan(.36f); val n = 800f; val lo = 6000f
        val ca = cos(va); val sa = sin(va); val ci = cos(vi); val si = sin(vi)
        val dl = (g.large + 1) / 2; val dh = (g.profond + 2) / 2
        val lar = dl * abs(ca) + dh * abs(sa); val pro = dl * abs(sa) + dh * abs(ca); val hau = pro * si + 70 * ci
        val d = (max(lar * f / (l / h), hau * f) + pro * ci * .6f) / vz
        val r = FloatArray(16)
        r[0] = ca; r[4] = -sa; r[1] = -sa * si; r[5] = -ca * si; r[2] = sa * ci; r[6] = ca * ci; r[9] = ci; r[10] = si
        r[13] = -20 * ci + 105 * si * ci - baisse * ci; r[14] = -d; r[15] = 1f
        return fois(floatArrayOf(f / (l / h), 0f, 0f, 0f, 0f, f, 0f, 0f, 0f, 0f, (lo + n) / (n - lo), -1f, 0f, 0f, 2 * lo * n / (n - lo), 0f), r)
    }

    /** Où tombe un point du plan, avec la matrice [m] : de 0 à 1 dans le cadre. */
    fun ecran(m: FloatArray, x: Float, y: Float, z: Float): PointEcran {
        val a = x - g.cx; val b = y - g.cy; val w = m[3] * a + m[7] * b + m[11] * z + m[15]
        return PointEcran((m[0] * a + m[4] * b + m[8] * z + m[12]) / w * .5f + .5f, .5f - (m[1] * a + m[5] * b + m[9] * z + m[13]) / w * .5f)
    }

    /** Le point du plan, à la hauteur [z], qu'on voit en ([px], [py]) (de 0 à 1 dans le cadre) avec la matrice [m] ; null : rien de ce côté. */
    fun sol(m: FloatArray, px: Float, py: Float, z: Float): Pair<Float, Float>? {
        val u = px * 2 - 1; val v = 1 - py * 2
        // (m · (a, b, z, 1)).x = u · w et .y = v · w : deux équations, deux inconnues.
        val a0 = m[0] - u * m[3]; val b0 = m[4] - u * m[7]; val c0 = u * (m[11] * z + m[15]) - m[8] * z - m[12]
        val a1 = m[1] - v * m[3]; val b1 = m[5] - v * m[7]; val c1 = v * (m[11] * z + m[15]) - m[9] * z - m[13]
        val d = a0 * b1 - a1 * b0; if (abs(d) < 1e-9f) return null
        val a = (c0 * b1 - c1 * b0) / d; val b = (a0 * c1 - a1 * c0) / d
        // Derrière l'œil (le doigt au-dessus de l'horizon) : ce n'est pas le plan.
        if (!a.isFinite() || !b.isFinite() || m[3] * a + m[7] * b + m[11] * z + m[15] <= 0f) return null
        return a + g.cx to b + g.cy
    }

    companion object {
        const val RETOUR_MS = 30_000L
        const val I_MIN = .24f; const val I_MAX = 1.5f; const val Z_MIN = .8f; const val Z_MAX = 2.4f
        private const val TOUR = (2 * PI).toFloat()

        fun fois(a: FloatArray, b: FloatArray): FloatArray { val o = FloatArray(16); for (c in 0 until 4) for (r in 0 until 4) o[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1] + a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3]; return o }
        /** La distance de deux doigts. */
        fun ecart(ax: Float, ay: Float, bx: Float, by: Float) = hypot(ax - bx, ay - by)
    }
}
