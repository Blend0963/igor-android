package work.igor.commun.sport.montagne

import kotlin.math.PI
import kotlin.math.pow

/** Une couleur, rouge, vert, bleu, de 0 à 1. */
data class Teinte(val r: Float, val v: Float, val b: Float) {
    companion object {
        /** « #FF6B2C » ; illisible : l'orange d'Igor Sport. */
        fun de(hex: String): Teinte {
            val n = hex.removePrefix("#").takeIf { it.length == 6 }?.toIntOrNull(16) ?: return ORANGE
            return Teinte((n shr 16 and 255) / 255f, (n shr 8 and 255) / 255f, (n and 255) / 255f)
        }
        val ORANGE = Teinte(1f, 107 / 255f, 44 / 255f)
    }
}

/** Une trace d'une scène : [parcours] dit laquelle, [cle] la distingue aussi par sa mesure. */
class TraceScene(val parcours: String, val cle: String, val trace: Trace)

/** Les cases du territoire posées sur un terrain ([CasesTerritoire]). */
class Cases(val image: ByteArray)

/**
 * Tout ce qu'une image de la montagne montre (croquis 207). [prog] : la part de la trace déjà dessinée ; [rev] : 0 sa
 * couleur, 1 celles de sa mesure ; [viv] : sa force ; [cont] : les courbes de niveau ; [ter] : le territoire.
 */
data class ImageMontagne(
    val terrain: Terrain, val vue: VueMontagne, val trace: TraceScene? = null, val teinte: Teinte = Teinte.ORANGE,
    val prog: Float = 1f, val rev: Float = 0f, val viv: Float = 1f, val cont: Float = 0f, val ter: Float = 0f,
    val cases: Cases? = null, val autres: List<Pair<TraceScene, Teinte>> = emptyList(),
)

/**
 * La montagne va d'une scène à l'autre sans coupure : la caméra glisse, la trace s'éteint puis se dessine ; le pays qui
 * change s'aplatit, puis se relève. Sans animations (réglage d'Android), elle y est tout de suite. Pas de fil ni d'horloge :
 * [avance] reçoit l'heure et rend l'image du moment.
 */
class VolMontagne {
    private class Etape(val de: ImageMontagne, val a: ImageMontagne, val ms: Float)
    private var etapes: List<Etape> = emptyList()
    private var depart = 0L
    var image: ImageMontagne? = null
        private set
    var but: ImageMontagne? = null
        private set
    val encore: Boolean get() = etapes.isNotEmpty()

    fun va(vers: ImageMontagne, maintenant: Long, reduit: Boolean, ms: Float = DUREE, dessin: Float = ms * 1.5f) {
        val ici = image; but = vers; depart = maintenant
        if (ici == null || reduit) { image = vers; etapes = emptyList(); return }
        etapes = when {
            ici.terrain !== vers.terrain -> { val plat = vers.copy(vue = vers.vue.copy(lev = 0f), viv = 0f); listOf(Etape(ici, ici.copy(vue = ici.vue.copy(lev = 0f), viv = 0f), ms * .4f), Etape(plat, vers, ms * .8f)) }
            ici.trace?.cle == vers.trace?.cle -> listOf(Etape(ici.copy(trace = vers.trace, autres = vers.autres, cases = vers.cases ?: ici.cases), vers, ms))
            // Le même parcours, une autre mesure : les couleurs changent, il ne se redessine pas.
            ici.trace != null && ici.trace.parcours == vers.trace?.parcours -> listOf(Etape(ici.copy(trace = vers.trace, autres = vers.autres, teinte = vers.teinte, rev = vers.rev, viv = 1f, prog = 1f), vers, 260f))
            else -> {
                val eteint = ici.copy(viv = 0f); val neuf = ici.copy(trace = vers.trace, autres = vers.autres, cases = vers.cases ?: ici.cases, teinte = vers.teinte, rev = vers.rev, prog = 0f, viv = 1f)
                listOfNotNull(if (ici.trace != null) Etape(ici, eteint, 160f) else null, Etape(neuf, vers, if (vers.trace == null) ms else dessin))
            }
        }
    }

    /** Le doigt, la relecture : la montagne est à eux, le vol s'arrête où il en est. */
    fun tiens(i: ImageMontagne) { etapes = emptyList(); image = i }
    /** Le doigt se pose en plein vol : la scène voulue tout de suite, vue d'où l'on est. */
    fun arrete() { val b = but; val i = image; if (encore && b != null && i != null) tiens(b.copy(vue = if (i.terrain === b.terrain) i.vue.copy(lev = 1f) else b.vue)) }

    fun avance(maintenant: Long): ImageMontagne? {
        var t = (maintenant - depart).coerceAtLeast(0).toFloat()
        for (e in etapes) { if (t < e.ms) return entre(e.de, e.a, doux(t / e.ms)).also { image = it }; t -= e.ms }
        if (etapes.isNotEmpty()) { etapes = emptyList(); image = but }
        return image
    }

    companion object {
        const val DUREE = 700f
        /** La fin d'une course : sa trace se dessine lentement. */
        const val DESSIN_FIN = 2600f
        fun doux(t: Float): Float = if (t < .5f) 4 * t * t * t else 1 - (2 - 2 * t).pow(3) / 2

        private fun entre(p: ImageMontagne, q: ImageMontagne, u: Float): ImageMontagne {
            fun m(a: Float, b: Float) = a + (b - a) * u
            // Au plus court : la montagne ne refait pas le tour du doigt.
            val ecart = Math.IEEEremainder((q.vue.a - p.vue.a).toDouble(), 2 * PI).toFloat()
            return p.copy(
                vue = VueMontagne(m(p.vue.x, q.vue.x), m(p.vue.y, q.vue.y), m(p.vue.demi, q.vue.demi), p.vue.a + ecart * u, m(p.vue.i, q.vue.i), m(p.vue.d, q.vue.d), m(p.vue.plein, q.vue.plein), m(p.vue.cx, q.vue.cx), m(p.vue.cy, q.vue.cy), m(p.vue.z, q.vue.z), m(p.vue.lev, q.vue.lev)),
                teinte = Teinte(m(p.teinte.r, q.teinte.r), m(p.teinte.v, q.teinte.v), m(p.teinte.b, q.teinte.b)),
                prog = m(p.prog, q.prog), rev = m(p.rev, q.rev), viv = m(p.viv, q.viv), cont = m(p.cont, q.cont), ter = m(p.ter, q.ter),
            )
        }
    }
}

/** Où la montagne se pose à l'écran : au-dessus du volet (plié), à gauche du volet (déplié), ou partout. */
object CadrageMontagne {
    /** Le pays d'un seul regard, quand rien n'est choisi. */
    val LIBRE = VueMontagne(a = .85f)

    /**
     * [v] : la vue voulue (son centre, son demi-côté, son cap). [volet] et [tete] (dp) : le haut du volet, le bas de l'en-tête.
     * [plat] : le bouton 2D, le nord en haut.
     */
    fun bloc(v: VueMontagne, deplie: Boolean, hauteur: Float, volet: Float, tete: Float, plat: Boolean): VueMontagne {
        val r = if (deplie) v.copy(plein = 0f, d = 4.6f, cx = -.5f, z = .5f, cy = .06f)
        else v.copy(plein = 0f, d = 4.6f, cx = 0f, z = ((volet - tete) / 385f).coerceIn(.2f, .92f), cy = 1 - (volet + tete) / hauteur)
        return if (plat) r.copy(i = .12f, a = 0f) else r
    }

    /** La montagne partout ; [autour] : le demi-côté de ce qui est choisi, null s'il n'y a rien. */
    fun plein(v: VueMontagne, km: Float, deplie: Boolean, autour: Float?, plat: Boolean): VueMontagne {
        val demi = km / 2
        return v.copy(plein = 1f, demi = demi, d = if (deplie) 1.9f else ((autour ?: v.demi) / demi * 2.15f).coerceAtLeast(1.25f), i = if (plat) .02f else .62f,
            a = if (plat) 0f else v.a, cx = 0f, cy = if (autour != null) .12f else 0f, z = 1f, x = if (autour != null) v.x else demi, y = if (autour != null) v.y else demi)
    }

    /** La montagne partout, autour d'un lieu posé dans la place que le volet laisse libre ; [d] : de près (0,9) à loin. */
    fun grand(v: VueMontagne, km: Float, deplie: Boolean, d: Float, plat: Boolean): VueMontagne =
        v.copy(plein = 1f, demi = km / 2, d = d, i = if (plat) .02f else .62f, a = if (plat) 0f else v.a, cx = if (deplie) -.48f else 0f, cy = if (deplie) 0f else .42f, z = 1f)

    /** Le doigt : [dx], [dy] en dp. */
    fun tourne(v: VueMontagne, dx: Float, dy: Float): VueMontagne = v.copy(a = v.a - dx * .006f, i = (v.i - dy * .004f).coerceIn(.15f, 1.25f))
}
