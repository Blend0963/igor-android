package work.igor.explorer.ecrans.bloc

import java.nio.ByteBuffer
import kotlin.math.hypot
import kotlin.math.pow
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.bloc.CleTuile
import work.igor.commun.explorer.bloc.FormeBloc
import work.igor.commun.explorer.bloc.MaillageBatiments
import work.igor.commun.explorer.bloc.Mercator
import work.igor.commun.explorer.bloc.TuileBatiments
import work.igor.commun.explorer.bloc.TuilesUtiles

/** Ce que le bloc montre à une image ; remplacé d'un coup par le fil principal, lu par celui qui dessine. */
data class AspectBloc(
    val forme: FormeBloc,
    /** Les lieux qui éclairent leur coin de rue, huit au plus, et leur couleur (0 à 255). */
    val lieux: List<PointGeo> = emptyList(), val rouge: Int = 0, val vert: Int = 0, val bleu: Int = 0,
)

/** La caméra que le moteur de carte donne à la couche (documentation de Mapbox, « CustomLayerRenderParameters »). */
class CameraCouche(
    /** Du monde (est, sud en points à ce zoom ; hauteur en mètres) à l'écran, colonne par colonne. */
    val matrice: DoubleArray, val lat: Double, val lon: Double, val zoom: Double, val cap: Double, val pente: Double, val largeur: Double, val hauteur: Double)

/**
 * Le bloc de ville (croquis 200), dessiné dans la carte de Mapbox : hors du carré, la carte est peinte de la couleur du
 * fond ; puis l'ombre, les tranches, la lumière des lieux et les bâtiments. Plein écran, le carré est plus grand que
 * l'écran et il ne reste que les bâtiments. Rien n'est recalculé quand la carte glisse : seule la matrice change.
 *
 * Tout se passe sur le fil qui dessine la carte. Un pilote qui refuse lève une exception : la couche se retire (CoucheBloc).
 */
class DessinBloc(
    private val gl: Gl, private val tuiles: TuilesPretes,
    /** Le côté du bloc fermé et sa tranche (dp) : plus petits dans la fiche d'un lieu. */
    private val coteFerme: Double = FormeBloc.COTE, private val epaisseur: Double = FormeBloc.EPAISSEUR,
    /** Posé dans une fiche : autour du bloc, rien (la fiche se voit derrière), au lieu de la couleur du fond. */
    private val transparent: Boolean = false,
    private val horloge: () -> Long = { android.os.SystemClock.uptimeMillis() },
) {
    /** Les bâtiments montés, prêts à passer à la carte graphique. */
    interface TuilesPretes {
        /** Un maillage arrivé depuis le dernier appel, ou rien. */
        fun prochain(): Pair<CleTuile, ByteBuffer>?
        /** Ces tuiles servent à cette vue ; les autres peuvent partir. */
        fun utiles(cles: List<CleTuile>)
    }

    private class Tuile(val s: Gl.Sommets?, val n: Int, val nee: Long)

    private var programme = 0
    private var u = IntArray(0)
    private var loin = Gl.Sommets(0, 0); private var ombre = loin; private var dessus = loin; private var cotes = loin
    private val montees = LinkedHashMap<CleTuile, Tuile>(16, 0.75f, true)
    /** Les triangles de la dernière image (les essais). */
    var triangles = 0; private set

    fun prepare() {
        programme = gl.programme(SOMMETS, COULEURS)
        u = IntArray(NOMS.size) { gl.uniforme(programme, NOMS[it]) }
        fun plat(r: Double, h: Double) = pose(face(p(-r, -r, h), p(r, -r, h), p(r, r, h), p(-r, r, h), p(0.0, 0.0, 1.0)))
        val q = coteFerme / 2; val b = -epaisseur
        loin = plat(6000.0, 0.0); ombre = plat(coteFerme, b); dessus = plat(q, 0.0)
        cotes = pose(listOf(p(-q, -q, 0.0) to p(q, -q, 0.0) to p(0.0, -1.0, 0.0), p(q, -q, 0.0) to p(q, q, 0.0) to p(1.0, 0.0, 0.0), p(q, q, 0.0) to p(-q, q, 0.0) to p(0.0, 1.0, 0.0), p(-q, q, 0.0) to p(-q, -q, 0.0) to p(-1.0, 0.0, 0.0))
            .flatMap { (c, n) -> face(c.first, c.second, p(c.second[0], c.second[1], b), p(c.first[0], c.first[1], b), n) })
    }

    private fun p(x: Double, y: Double, z: Double) = doubleArrayOf(x, y, z)
    private fun face(a: DoubleArray, b: DoubleArray, c: DoubleArray, d: DoubleArray, n: DoubleArray): List<Double> = listOf(a, b, c, a, c, d).flatMap { it.toList() + n.toList() + 0.0 }
    private fun pose(t: List<Double>): Gl.Sommets {
        val o = Gl.octets(t.size * 4); t.forEach { o.putFloat(it.toFloat()) }; o.flip()
        return gl.sommets(o, 28, listOf(Gl.Attribut(gl.attribut(programme, "p"), 3, Gl.REEL, false, 0), Gl.Attribut(gl.attribut(programme, "n"), 3, Gl.REEL, false, 12), Gl.Attribut(gl.attribut(programme, "t"), 1, Gl.REEL, false, 24)))
    }

    /** Une image. Vrai : une autre est utile (des bâtiments sortent du sol, une tuile attend). */
    fun dessine(c: CameraCouche, aspect: AspectBloc): Boolean {
        triangles = 0
        // Au-dessus de ce zoom la carte est plate ; en dessous, c'est la Terre : rien à dessiner ici.
        if (c.zoom < 6) return false
        require(c.matrice.size == 16 && c.matrice.all { it.isFinite() } && c.largeur > 0 && c.hauteur > 0) { "caméra illisible" }
        val f = aspect.forme; val part = f.part; val plein = f.sansBord
        val grand = f.cote(c.largeur, c.hauteur); val cote = coteFerme + (grand - FormeBloc.COTE).coerceAtLeast(0.0)
        val ox = Mercator.x(c.lon); val oy = Mercator.y(c.lat); val monde = Mercator.TUILE * 2.0.pow(c.zoom)
        val point = 1 / monde; val metre = Mercator.metre(c.lat); val pointsParMetre = metre / point
        val m = c.matrice
        // La matrice, autour du centre de la vue : des nombres petits, donc sans tremblement.
        fun autour(unite: Double) = FloatArray(16).also { r -> for (i in 0..3) {
            r[i] = (m[i] * monde * unite).toFloat(); r[4 + i] = (m[4 + i] * monde * unite).toFloat(); r[8 + i] = (m[8 + i] * unite / metre).toFloat()
            r[12 + i] = (m[i] * monde * ox + m[4 + i] * monde * oy + m[12 + i]).toFloat() } }
        val ecran = autour(point)
        val devant = ecran[15].toDouble(); check(devant > 0) { "centre derrière la caméra" }
        val milieuY = (1 - ecran[13] / devant) / 2 * c.hauteur

        fun regle(mode: Int, unite: Double) {
            gl.entier(u[MODE], mode); gl.reels(u[C], if (plein) 1e6f else (cote / 2 / unite).toFloat()); gl.reels(u[EP], (epaisseur * (1 - part)).toFloat().coerceAtLeast(0.01f)); gl.reels(u[BRUME], part.toFloat())
            gl.reels(u[HT], 1f); gl.reels(u[SC], 1f, 1f); gl.reels(u[DEC], 0f, 0f); gl.reels(u[POUSSE], 1f); gl.reels(u[M], if (unite == 1.0) pointsParMetre.coerceIn(0.4, 2.4).toFloat() else 1f)
            val l = aspect.lieux.take(8); val t = FloatArray(16)
            l.forEachIndexed { i, q -> t[2 * i] = ((Mercator.x(q.lon) - ox) / point / unite).toFloat(); t[2 * i + 1] = ((Mercator.y(q.lat) - oy) / point / unite).toFloat() }
            gl.entier(u[NL], l.size); gl.points(u[L], t); gl.reels(u[LUM], aspect.rouge / 255f, aspect.vert / 255f, aspect.bleu / 255f)
        }
        fun carre(mode: Int, v: Gl.Sommets, n: Int, large: Double = 1.0, haut: Double = 1.0) { regle(mode, 1.0); gl.reels(u[SC], large.toFloat(), haut.toFloat()); gl.matrice(u[MAT], ecran); gl.dessine(v, n) }
        val agrandi = cote / coteFerme; val mince = 1 - part

        gl.utilise(programme); gl.active(Gl.POCHOIR, false); gl.active(Gl.CISEAUX, false); gl.active(Gl.FACES, false); gl.active(Gl.MELANGE, true); gl.faces(Gl.DIRECT, Gl.DERRIERE)
        gl.ecritCouleur(true); gl.videProfondeur(); gl.active(Gl.PROFONDEUR, true); gl.melange(Gl.UN, Gl.RESTE)
        if (!plein) {
            // Le dessus du bloc retient sa place, le fond couvre le reste de la carte, l'ombre tombe derrière le bloc seulement.
            gl.ecritCouleur(false); gl.profondeur(true, Gl.TOUJOURS); carre(DESSUS, dessus, 6, agrandi)
            gl.ecritCouleur(true); gl.profondeur(false, Gl.TOUJOURS); if (transparent) gl.melange(Gl.ZERO, Gl.ZERO); carre(DEHORS, loin, 6); gl.melange(Gl.UN, Gl.RESTE)
            gl.profondeur(false, Gl.PLUS_PRES); carre(OMBRE, ombre, 6, agrandi, mince)
            gl.videProfondeur(); gl.profondeur(true, Gl.PLUS_PRES)
            gl.active(Gl.FACES, true); carre(TRANCHE, cotes, 24, agrandi, mince); gl.active(Gl.FACES, false)
        }
        if (aspect.lieux.isNotEmpty()) { gl.active(Gl.PROFONDEUR, false); gl.melange(Gl.UN, Gl.UN); carre(LUEUR, dessus, 6, agrandi); gl.active(Gl.PROFONDEUR, true); gl.melange(Gl.UN, Gl.RESTE) }
        gl.profondeur(true, Gl.PLUS_PRES)

        val haut = ((c.zoom - TuilesUtiles.ZOOM_MIN) / 1.1).coerceIn(0.0, 1.0) * f.releve
        val encore = if (haut > 0.004) batiments(c, haut, autour(metre), part, cote, plein, ox, oy, metre, pointsParMetre, milieuY) { regle(BATIMENTS, pointsParMetre) } else false
        // La carte pose ensuite ses épingles par-dessus : la profondeur ne doit rien leur cacher.
        gl.videProfondeur(); gl.rends()
        return encore
    }

    private fun batiments(c: CameraCouche, haut: Double, mat: FloatArray, part: Double, cote: Double, plein: Boolean, ox: Double, oy: Double, metre: Double, ppm: Double, milieuY: Double, regle: () -> Unit): Boolean {
        val portee = if (plein) TuilesUtiles.PORTEE_M else minOf(TuilesUtiles.PORTEE_M, cote / ppm * 0.75)
        val vues = TuilesUtiles.autour(PointGeo(c.lat, c.lon), portee); tuiles.utiles(vues)
        // Une seule tuile par image passe à la carte graphique : le doigt ne le sent pas.
        val neuve = tuiles.prochain(); val t = horloge()
        if (neuve != null) monte(neuve.first, neuve.second, t)
        regle(); gl.matrice(u[MAT], mat); gl.reels(u[HT], 0.1f)
        val n = (1 shl TuileBatiments.ZOOM).toDouble(); val large = 1 / n / metre
        gl.reels(u[SC], (large / TuileBatiments.GRAIN).toFloat(), 1f)
        var encore = neuve != null
        for (k in vues) {
            val q = montees[k] ?: continue; val s = q.s ?: continue
            val dx = (k.x / n - ox) / metre; val dy = (k.y / n - oy) / metre
            if (hypot(maxOf(dx, 0.0, -dx - large), maxOf(dy, 0.0, -dy - large)) > portee) continue
            if (part > 0.3 && !TuilesUtiles.devant((dx + large / 2) * ppm, (dy + large / 2) * ppm, large * ppm, c.cap, c.pente, c.largeur, c.hauteur, milieuY)) continue
            // Une tuile qui arrive : ses bâtiments sortent du sol.
            val leve = ((t - q.nee) / 500.0).coerceIn(0.0, 1.0); if (leve < 1) encore = true
            gl.reels(u[POUSSE], (0.125 * haut * leve * (2 - leve)).toFloat()); gl.reels(u[DEC], dx.toFloat(), dy.toFloat())
            gl.dessine(s, q.n); triangles += q.n / 3
        }
        return encore
    }

    private fun monte(k: CleTuile, o: ByteBuffer, t: Long) {
        montees.remove(k)?.s?.let(gl::oublie)
        val n = o.remaining() / MaillageBatiments.OCTETS
        montees[k] = Tuile(if (n == 0) null else gl.sommets(o, MaillageBatiments.OCTETS, listOf(Gl.Attribut(gl.attribut(programme, "p"), 3, Gl.COURT, false, 0), Gl.Attribut(gl.attribut(programme, "n"), 3, Gl.OCTET, true, 8), Gl.Attribut(gl.attribut(programme, "t"), 1, Gl.COURT, false, 6))), n, t)
        while (montees.size > TUILES_MAX) { val (_, v) = montees.entries.first().also { montees.remove(it.key) }; v.s?.let(gl::oublie) }
    }

    /** La carte s'en va : tout est rendu à la carte graphique. */
    fun libere() { for (t in montees.values) t.s?.let(gl::oublie); if (programme != 0) { listOf(loin, ombre, dessus, cotes).forEach(gl::oublie); gl.oublieProgramme(programme) }; perdu() }
    /** Le contexte graphique a été perdu : plus rien n'existe, il n'y a rien à rendre. */
    fun perdu() { montees.clear(); programme = 0 }

    companion object {
        /** Le plus de tuiles gardées dans la carte graphique (toute la portée en demande vingt-cinq au plus). */
        const val TUILES_MAX = 32
        private const val DEHORS = 0; private const val OMBRE = 1; private const val TRANCHE = 2; private const val LUEUR = 3; private const val BATIMENTS = 4; private const val DESSUS = 5
        private val NOMS = listOf("M", "pousse", "ht", "mode", "c", "ep", "m", "lum", "nl", "L", "dec", "sc", "brume")
        private const val MAT = 0; private const val POUSSE = 1; private const val HT = 2; private const val MODE = 3; private const val C = 4; private const val EP = 5; private const val M = 6
        private const val LUM = 7; private const val NL = 8; private const val L = 9; private const val DEC = 10; private const val SC = 11; private const val BRUME = 12

        private const val SOMMETS = """#version 300 es
in vec3 p;in vec3 n;in float t;uniform mat4 M;uniform float pousse,ht;uniform vec2 dec,sc;out vec3 vp;out vec3 vn;out float vt;out float vz;
void main(){vec3 q=vec3(p.xy*sc.x+dec,p.z>0.?p.z*pousse:p.z*sc.y);vp=q;vn=n;vt=t*ht;vz=p.z*(p.z>0.?pousse:1.);gl_Position=M*vec4(q,1.);}"""

        // Les mêmes gris et les mêmes lumières que le croquis, de nuit. Une seule différence : hors du carré on peint le fond
        // (#202020), au lieu d'effacer, parce que la carte d'Android est une surface opaque.
        private const val COULEURS = """#version 300 es
precision highp float;precision highp int;in vec3 vp;in vec3 vn;in float vt;in float vz;uniform int mode;uniform float c,ep,m,brume;uniform vec3 lum;uniform int nl;uniform vec2 L[8];out vec4 o;
float lampe(vec3 q){float s=0.;for(int i=0;i<8;i++){if(i>=nl)break;float d=length(q-vec3(L[i],14.*m))/m;s+=1./(1.+d*d/1500.)*(1.-smoothstep(40.,230.,d));}return min(s,1.4);}
void main(){vec2 a=abs(vp.xy);
if(mode==5){o=vec4(0.);return;}
if(mode==0){if(max(a.x,a.y)<c)discard;o=vec4(vec3(32./255.),1.);return;}
if(mode==1){float d=length(max(a-c,0.))/c;o=vec4(0,0,0,.62*pow(max(0.,1.-d/.42),2.));return;}
if(mode==2){float h=max(0.,-vp.z/ep);float f=vn.x<-.5?.9:vn.x>.5?.62:vn.y>.5?.76:.5;vec3 b=mix(vec3(.235,.23,.222),vec3(.105,.103,.1),pow(h,.7))*(f+.35);b+=vec3(.2,.19,.175)*(1.-smoothstep(0.,.035,h));b*=1.-.12*step(.5,fract(h*3.2+.1));b+=lum*lampe(vec3(vp.xy,0.))*.22*exp(-h*5.);o=vec4(b,1.);return;}
if(max(a.x,a.y)>c)discard;
if(mode==3){float s=lampe(vec3(vp.xy,2.*m));o=vec4(lum*s*.5,0.);return;}
if(!gl_FrontFacing){o=vec4(.125,.122,.118,1.);return;}
vec3 N=normalize(vn);vec3 nuit=mix(vec3(.33,.32,.305),vec3(.62,.6,.57),smoothstep(0.,48.,vt));
float di=max(0.,dot(N,normalize(vec3(-.55,.42,.72)))),s=.5+.42*di+.16*N.z,ao=N.z>.5?1.:mix(.5,1.,smoothstep(0.,14.,vz));
vec3 q=nuit*s*ao;float e=lampe(vp);q=q*(1.-.35*min(e,1.))+lum*e*(N.z>.5?.62:.85);
float br=brume*smoothstep(520.,1050.,length(vp.xy));q=mix(q,vec3(.17,.168,.164),br);o=vec4(q,1.);}"""
    }
}
