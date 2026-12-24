package work.igor.commun.maquette

import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Une lampe à dessiner : sa lumière (quelle place), sa couleur déjà multipliée par sa force, et sa source. */
class LampeDessin(val id: String, val r: Float, val v: Float, val b: Float, val x: Float, val y: Float, val z: Float)

/** Une image de la maquette, prête à dessiner : le regard et la lumière du moment. Ce que reçoivent OpenGL et le rendu des essais. */
class ImageMaquette(val m: FloatArray, val vueX: Float, val vueY: Float, val volet: Float, val jr: Float, val jv: Float, val jb: Float, val lampes: List<LampeDessin>) {
    companion object {
        /** L'image que montre [v] maintenant, dans un cadre de [l] × [h]. */
        fun de(g: Geometrie, v: VueMaquette, lampes: List<LampeMaquette>, l: Float, h: Float): ImageMaquette {
            val j = v.jour * v.volet
            return ImageMaquette(v.matrice(l, h), sin(v.angle.a), cos(v.angle.a), v.volet, j * .75f, j * .9f, j * 1.15f, lampes.mapNotNull { x ->
                val f = v.force(x.id); if (f <= 0f) return@mapNotNull null
                val k = f * 1.5f / 255
                LampeDessin(x.id, x.couleur.first * k, x.couleur.second * k, x.couleur.third * k, x.x - g.cx, x.y - g.cy, x.z + 25)
            })
        }
    }
}

/**
 * Le programme de la carte graphique (OpenGL ES 2), le même qu'au mur. [paquets] : combien d'images de lumière il lit (quatre
 * lampes par image). Les murs extérieurs qu'on regarde de face s'abaissent ; le volet descend devant la fenêtre.
 */
object ProgrammeMaquette {
    private fun n(x: Float, d: Int = 6) = String.format(java.util.Locale.ROOT, "%.${d}f", x)

    fun sommets(g: Geometrie): String = "attribute vec3 p;attribute vec3 n;attribute vec2 t;attribute vec2 e;uniform mat4 m;uniform vec2 vue;uniform float hm,vol;varying vec3 P,N;varying float T,G,F;" +
        "void main(){vec3 q=p;F=dot(e,vue);if(t.y>.5&&t.y<1.5&&q.z>30.)q.z=mix(q.z*hm,24.,smoothstep(.12,.55,F));" +
        "if(t.y>4.5&&t.y<5.5){float h=mix(${n(g.hauteur - 4, 1)}*hm,24.,smoothstep(.12,.55,F));q.z=q.z>${n((g.hauteur + 22) / 2, 1)}?h:mix(h-1.,26.,vol);q.z=max(q.z,24.);}" +
        "P=vec3(p.xy,q.z);N=n;T=t.x;G=t.y;gl_Position=m*vec4(q,1.);}"

    fun points(g: Geometrie, l: Lumiere, paquets: Int): String {
        val lx = Lumiere.LX.toFloat(); val ly = Lumiere.LY.toFloat()
        return "precision highp float;varying vec3 P,N;varying float T,G,F;uniform sampler2D L,A;uniform vec3 c[${paquets * 4}];uniform vec3 s[${paquets * 4}];uniform float k[$paquets];uniform vec2 LG;uniform vec3 cj;uniform vec3 E0,E1;" +
            "vec4 li(float r,vec2 v){v=clamp(v,vec2(${n(.5f / lx)},${n(.5f / ly)}),vec2(${n(1 - .5f / lx)},${n(1 - .5f / ly)}));float col=floor(r/LG.y+.001);return texture2D(L,(v+vec2(col,r-col*LG.y))/LG);}" +
            "float lam(vec3 q){vec3 d=q-P;float x=max(0.,dot(N,normalize(d)));return G<.5?1.:mix(.25,1.,x);}" +
            "void main(){vec2 u=(P.xy+N.xy*9.+vec2(${n(g.cx - l.gx, 1)},${n(g.cy - l.gy, 1)}))/vec2(${n(l.gl, 1)},${n(l.gh, 1)});float jr=texture2D(A,u).g;float ao=N.z>.5&&G>.5?1.:texture2D(A,u).r;if(G>.5&&N.z<.5)ao=mix(.72,1.,clamp(P.z/70.,0.,1.));" +
            "float dessus=N.z>.5&&G>.5&&G<1.5?.55:1.;vec3 base=G<.5?vec3(.150):G<1.5?vec3(.255):G<2.5?vec3(.215)*T:G<3.5?vec3(.105):vec3(.16,.27,.19);" +
            "if(G<.5){float r=abs(fract(P.x/27.)-.5);base*=.97+.05*smoothstep(.49,.44,r);}" +
            "float haut=.62+.38*N.z+.10*N.x-.12*N.y;vec3 co=base*haut*ao;bool des=G<1.5&&G>.5&&N.z>.5;" +
            "if(des)jr=.225*(texture2D(A,u+vec2(.034,0.)).g+texture2D(A,u-vec2(.034,0.)).g+texture2D(A,u+vec2(0.,.021)).g+texture2D(A,u-vec2(0.,.021)).g);" +
            "vec3 lu=cj*jr;for(int i=0;i<$paquets;i++){float r=k[i];vec4 l=des?.225*(li(r,u+vec2(.034,0.))+li(r,u-vec2(.034,0.))+li(r,u+vec2(0.,.021))+li(r,u-vec2(0.,.021))):li(r,u);" +
            "lu+=c[i*4]*l.r*lam(s[i*4])+c[i*4+1]*l.g*lam(s[i*4+1])+c[i*4+2]*l.b*lam(s[i*4+2])+c[i*4+3]*l.a*lam(s[i*4+3]);}" +
            "co+=(base*3.0+.03)*lu*ao*dessus;if(G>4.5){co=vec3(.30,.36,.42)*(.7+.3*step(.18,fract(P.z/9.)));co*=.9;}" +
            "if(G>2.5&&G<3.5)co=vec3(.115)*(.7+.3*N.z);if(G>5.5){gl_FragColor=vec4(mix(E0,E1,step(6.5,G))*(.62+.38*max(N.z,.35))*T,1.);return;}co=1.-exp(-co*1.55);gl_FragColor=vec4(co,1.);}"
    }
}

/**
 * Le même dessin, calculé par le processeur : pour vérifier la maquette sans carte graphique (les captures des essais). Ligne pour
 * ligne le programme ci-dessus ; trop lent pour l'écran du téléphone, qui dessine avec OpenGL.
 */
class RenduLogiciel(private val g: Geometrie, private val l: Lumiere, private val vif: FloatArray = VIF, private val vif2: FloatArray = VIF2) {
    private val jour = l.jour(); private val contact = l.contact()

    private fun doux(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
    private fun lit(t: ByteArray, u: Float, v: Float): Float {
        val x = (u * Lumiere.LX - .5f).coerceIn(0f, Lumiere.LX - 1f); val y = (v * Lumiere.LY - .5f).coerceIn(0f, Lumiere.LY - 1f)
        val i = x.toInt(); val j = y.toInt(); val a = x - i; val b = y - j; val i1 = min(i + 1, Lumiere.LX - 1); val j1 = min(j + 1, Lumiere.LY - 1)
        fun p(q: Int, r: Int) = (t[r * Lumiere.LX + q].toInt() and 255) / 255f
        return (p(i, j) * (1 - a) + p(i1, j) * a) * (1 - b) + (p(i, j1) * (1 - a) + p(i1, j1) * a) * b
    }
    private fun quatre(t: ByteArray, u: Float, v: Float) = .225f * (lit(t, u + .034f, v) + lit(t, u - .034f, v) + lit(t, u, v + .021f) + lit(t, u, v - .021f))

    /** L'image de [w] × [h] points, en ARVB, transparente hors de la maquette. [cuites] : la lumière de chaque lampe. */
    fun dessine(im: ImageMaquette, cuites: Map<String, ByteArray>, w: Int, h: Int): IntArray {
        val sortie = IntArray(w * h); val fond = FloatArray(w * h) { Float.MAX_VALUE }
        val s = g.sommets; val m = im.m
        val e = FloatArray(12)          // par sommet : x, y, z écran, 1/w
        val q = FloatArray(9)
        var t = 0
        while (t < g.nombre) {
            val o0 = t * Geometrie.PAS
            val nx = s[o0 + 3]; val ny = s[o0 + 4]; val nz = s[o0 + 5]; val teinte = s[o0 + 6]; val genre = s[o0 + 7].toInt()
            val f = s[o0 + 8] * im.vueX + s[o0 + 9] * im.vueY; val baisse = doux(.12f, .55f, f)
            var devant = true
            for (k in 0..2) {
                val o = o0 + k * Geometrie.PAS; var z = s[o + 2]
                if (genre == Geometrie.MUR && z > 30) z += (24 - z) * baisse
                if (genre == Geometrie.VOLET) { val hh = (g.hauteur - 4) + (24 - (g.hauteur - 4)) * baisse; z = max(24f, if (z > (g.hauteur + 22) / 2) hh else (hh - 1) + (26 - (hh - 1)) * (1 - im.volet)) }
                val x = s[o]; val y = s[o + 1]; q[k * 3] = x; q[k * 3 + 1] = y; q[k * 3 + 2] = z
                val cw = m[3] * x + m[7] * y + m[11] * z + m[15]; if (cw <= 0) devant = false
                e[k * 4] = ((m[0] * x + m[4] * y + m[8] * z + m[12]) / cw * .5f + .5f) * w; e[k * 4 + 1] = (.5f - (m[1] * x + m[5] * y + m[9] * z + m[13]) / cw * .5f) * h
                e[k * 4 + 2] = (m[2] * x + m[6] * y + m[10] * z + m[14]) / cw; e[k * 4 + 3] = 1 / cw
            }
            t += 3
            if (!devant) continue
            val aire = (e[4] - e[0]) * (e[9] - e[1]) - (e[8] - e[0]) * (e[5] - e[1]); if (aire == 0f) continue
            val x0 = max(0, floor(min(e[0], min(e[4], e[8]))).toInt()); val x1 = min(w - 1, max(e[0], max(e[4], e[8])).toInt() + 1)
            val y0 = max(0, floor(min(e[1], min(e[5], e[9]))).toInt()); val y1 = min(h - 1, max(e[1], max(e[5], e[9])).toInt() + 1)
            for (py in y0..y1) for (px in x0..x1) {
                val cx = px + .5f; val cy = py + .5f
                val b1 = ((cx - e[0]) * (e[9] - e[1]) - (e[8] - e[0]) * (cy - e[1])) / aire; val b2 = ((e[4] - e[0]) * (cy - e[1]) - (cx - e[0]) * (e[5] - e[1])) / aire; val b0 = 1 - b1 - b2
                if (b0 < 0 || b1 < 0 || b2 < 0) continue
                val z = b0 * e[2] + b1 * e[6] + b2 * e[10]; val i = py * w + px
                if (z >= fond[i]) continue
                fond[i] = z
                val a0 = b0 * e[3]; val a1 = b1 * e[7]; val a2 = b2 * e[11]; val ss = a0 + a1 + a2
                sortie[i] = point((a0 * q[0] + a1 * q[3] + a2 * q[6]) / ss, (a0 * q[1] + a1 * q[4] + a2 * q[7]) / ss, (a0 * q[2] + a1 * q[5] + a2 * q[8]) / ss, nx, ny, nz, teinte, genre, im, cuites)
            }
        }
        return sortie
    }

    private fun couleur(r: Float, v: Float, b: Float): Int {
        fun o(x: Float) = (x.coerceIn(0f, 1f) * 255 + .5f).toInt()
        return (255 shl 24) or (o(r) shl 16) or (o(v) shl 8) or o(b)
    }

    private fun point(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, t: Float, genre: Int, im: ImageMaquette, cuites: Map<String, ByteArray>): Int {
        if (genre >= Geometrie.VIF) { val c = if (genre == Geometrie.VIF) vif else vif2; val k = (.62f + .38f * max(nz, .35f)) * t; return couleur(c[0] * k, c[1] * k, c[2] * k) }
        val sol = genre == Geometrie.SOL
        val u = (x + nx * 9 + g.cx - l.gx) / l.gl; val v = (y + ny * 9 + g.cy - l.gy) / l.gh
        var jr = lit(jour, u, v); var ao = if (nz > .5f && !sol) 1f else lit(contact, u, v)
        if (!sol && nz < .5f) ao = .72f + .28f * (z / 70).coerceIn(0f, 1f)
        val des = genre == Geometrie.MUR && nz > .5f; val dessus = if (des) .55f else 1f
        var br: Float; var bv: Float; var bb: Float
        when (genre) { Geometrie.SOL -> { br = .15f; bv = .15f; bb = .15f }; Geometrie.MUR -> { br = .255f; bv = .255f; bb = .255f }; Geometrie.MEUBLE -> { br = .215f * t; bv = br; bb = br }; Geometrie.SOCLE -> { br = .105f; bv = br; bb = br }; else -> { br = .16f; bv = .27f; bb = .19f } }
        if (sol) { val f = x / 27; val r = kotlin.math.abs(f - floor(f) - .5f); val k = .97f + .05f * (1 - doux(.44f, .49f, r)); br *= k; bv *= k; bb *= k }
        val haut = (.62f + .38f * nz + .10f * nx - .12f * ny) * ao
        if (des) jr = quatre(jour, u, v)
        var lr = im.jr * jr; var lv = im.jv * jr; var lb = im.jb * jr
        for (a in im.lampes) {
            val c = cuites[a.id] ?: continue
            val e = if (des) quatre(c, u, v) else lit(c, u, v); if (e == 0f) continue
            val dx = a.x - x; val dy = a.y - y; val dz = a.z - z
            val k = e * if (sol) 1f else .25f + .75f * max(0f, (nx * dx + ny * dy + nz * dz) / sqrt(dx * dx + dy * dy + dz * dz))
            lr += a.r * k; lv += a.v * k; lb += a.b * k
        }
        if (genre == Geometrie.SOCLE) { val k = .115f * (.7f + .3f * nz); return expose(k, k, k) }
        if (genre == Geometrie.VOLET) { val f = z / 9; val k = (.7f + if (f - floor(f) >= .18f) .3f else 0f) * .9f; return expose(.30f * k, .36f * k, .42f * k) }
        val k = ao * dessus
        return expose(br * haut + (br * 3 + .03f) * lr * k, bv * haut + (bv * 3 + .03f) * lv * k, bb * haut + (bb * 3 + .03f) * lb * k)
    }
    private fun expose(r: Float, v: Float, b: Float): Int {
        fun x(c: Float) = 1 - kotlin.math.exp(-c * 1.55f)
        return couleur(x(r), x(v), x(b))
    }

    companion object {
        val VIF = floatArrayOf(.35f, .62f, .95f); val VIF2 = floatArrayOf(.9f, .2f, .24f)
    }
}
