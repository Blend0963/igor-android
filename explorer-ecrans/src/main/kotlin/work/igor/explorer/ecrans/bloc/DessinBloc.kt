package work.igor.explorer.ecrans.bloc

import kotlin.math.pow
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.bloc.FormeBloc
import work.igor.commun.explorer.bloc.Mercator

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
 * Le bloc de ville (croquis 200), découpé dans la carte de Mapbox. La ville est toute à Mapbox (StyleBloc) ; ici, seulement ce
 * qui l'entoure : le fond de l'écran sur tout ce qui n'est pas le carré, son ombre, ses tranches, et la lumière des lieux.
 * Plein écran, il n'en reste que la lumière. Rien n'est recalculé quand la carte glisse : seule la matrice change.
 *
 * Au fond du bloc, les bâtiments dépassent son bord : ceux du carré restent entiers, ceux d'à côté disparaissent (croquis 209).
 * Derrière le bloc, chaque regard sort du carré quelque part ; ce que la ville a dessiné plus loin que ce point n'est pas sur
 * le bloc. Mapbox partage sa profondeur avec les couches comme celle-ci ; on le vérifie sur l'appareil ([sonde]), et tant
 * qu'on n'en est pas sûr on laisse voir [TOITS] mètres au-dessus du bord, quoi qu'il y ait là.
 *
 * Tout se passe sur le fil qui dessine la carte. Un pilote qui refuse lève une exception : la couche se retire (CoucheBloc).
 */
class DessinBloc(
    private val gl: Gl,
    /** Le côté du bloc fermé et sa tranche (dp) : plus petits dans la fiche d'un lieu. */
    private val coteFerme: Double = FormeBloc.COTE, private val epaisseur: Double = FormeBloc.EPAISSEUR,
    /** Posé dans une fiche : autour du bloc, rien (la fiche se voit derrière), au lieu de la couleur du fond. */
    private val transparent: Boolean = false,
) {
    private var programme = 0
    private var u = IntArray(0)
    /** Deux questions à la carte graphique : la ville a-t-elle laissé sa profondeur ? puis (vrai) la réponse est oui. */
    private var questions = IntArray(0); private var demandees = false; @Volatile private var profonde = false
    /** On ne sait pas encore si la ville donne sa profondeur : une image de plus peut l'apprendre. */
    val incertain: Boolean get() = !profonde
    private var loin = Gl.Sommets(0, 0); private var cotes = loin

    fun prepare() {
        programme = gl.programme(SOMMETS, COULEURS)
        u = IntArray(NOMS.size) { gl.uniforme(programme, NOMS[it]) }
        questions = IntArray(2) { gl.question() }; demandees = false; profonde = false
        fun plat(r: Double) = pose(face(p(-r, -r, 0.0), p(r, -r, 0.0), p(r, r, 0.0), p(-r, r, 0.0), p(0.0, 0.0, 1.0)))
        val q = coteFerme / 2; val b = -epaisseur
        loin = plat(6000.0)
        cotes = pose(listOf(p(-q, -q, 0.0) to p(q, -q, 0.0) to p(0.0, -1.0, 0.0), p(q, -q, 0.0) to p(q, q, 0.0) to p(1.0, 0.0, 0.0), p(q, q, 0.0) to p(-q, q, 0.0) to p(0.0, 1.0, 0.0), p(-q, q, 0.0) to p(-q, -q, 0.0) to p(-1.0, 0.0, 0.0))
            .flatMap { (c, n) -> face(c.first, c.second, p(c.second[0], c.second[1], b), p(c.first[0], c.first[1], b), n) })
    }

    private fun p(x: Double, y: Double, z: Double) = doubleArrayOf(x, y, z)
    private fun face(a: DoubleArray, b: DoubleArray, c: DoubleArray, d: DoubleArray, n: DoubleArray): List<Double> = listOf(a, b, c, a, c, d).flatMap { it.toList() + n.toList() }
    private fun pose(t: List<Double>): Gl.Sommets {
        val o = Gl.octets(t.size * 4); t.forEach { o.putFloat(it.toFloat()) }; o.flip()
        return gl.sommets(o, 24, listOf(Gl.Attribut(gl.attribut(programme, "p"), 3, Gl.REEL, false, 0), Gl.Attribut(gl.attribut(programme, "n"), 3, Gl.REEL, false, 12)))
    }

    /** Une image. */
    fun dessine(c: CameraCouche, aspect: AspectBloc) {
        // Au-dessus de ce zoom la carte est plate ; en dessous, c'est la Terre : rien à dessiner ici.
        if (c.zoom < 6) return
        require(c.matrice.size == 16 && c.matrice.all { it.isFinite() } && c.largeur > 0 && c.hauteur > 0) { "caméra illisible" }
        val f = aspect.forme; val part = f.part; val plein = f.sansBord
        if (plein && aspect.lieux.isEmpty()) return
        val grand = f.cote(c.largeur, c.hauteur); val cote = coteFerme * f.taille + (grand - FormeBloc.COTE * f.taille).coerceAtLeast(0.0)
        val ox = Mercator.x(c.lon); val oy = Mercator.y(c.lat); val monde = Mercator.TUILE * 2.0.pow(c.zoom)
        val point = 1 / monde; val metre = Mercator.metre(c.lat); val pointsParMetre = metre / point
        val m = c.matrice
        // La matrice, autour du centre de la vue : des nombres petits, donc sans tremblement.
        val ecran = DoubleArray(16).also { r -> for (i in 0..3) { r[i] = m[i]; r[4 + i] = m[4 + i]; r[8 + i] = m[8 + i] * point / metre; r[12 + i] = m[i] * monde * ox + m[4 + i] * monde * oy + m[12 + i] } }
        check(ecran[15] > 0) { "centre derrière la caméra" }
        val oeil = oeil(ecran); check(oeil[2] > 0) { "caméra sous le sol" }
        val matrice = FloatArray(16) { ecran[it].toFloat() }

        fun carre(mode: Int, v: Gl.Sommets, n: Int, large: Double = 1.0, haut: Double = 1.0) {
            gl.entier(u[MODE], mode); gl.reels(u[C], if (plein) 1e6f else (cote / 2).toFloat()); gl.reels(u[EP], (epaisseur * f.taille * (1 - part)).toFloat().coerceAtLeast(0.01f)); gl.reels(u[M], pointsParMetre.coerceIn(0.4, 2.4).toFloat())
            gl.reels(u[TOIT], if (profonde) 0f else (TOITS * pointsParMetre).toFloat()); gl.reels(u[OEIL], oeil[0].toFloat(), oeil[1].toFloat(), oeil[2].toFloat())
            val l = aspect.lieux.take(8); val t = FloatArray(16)
            l.forEachIndexed { i, q -> t[2 * i] = ((Mercator.x(q.lon) - ox) / point).toFloat(); t[2 * i + 1] = ((Mercator.y(q.lat) - oy) / point).toFloat() }
            gl.entier(u[NL], l.size); gl.points(u[L], t); gl.reels(u[LUM], aspect.rouge / 255f, aspect.vert / 255f, aspect.bleu / 255f)
            gl.reels(u[SC], large.toFloat(), haut.toFloat()); gl.matrice(u[MAT], matrice); gl.dessine(v, n)
        }
        val agrandi = cote / coteFerme

        // Tout se pose par-dessus la ville, dans l'ordre : sa profondeur est lue pour la coupe, jamais écrite.
        gl.utilise(programme); gl.active(Gl.POCHOIR, false); gl.active(Gl.CISEAUX, false); gl.active(Gl.FACES, false); gl.active(Gl.PROFONDEUR, false); gl.profondeur(Gl.PAS_PLUS_LOIN, false); gl.active(Gl.MELANGE, true); gl.faces(Gl.DIRECT, Gl.DERRIERE)
        if (!plein && !profonde) sonde { mode -> carre(mode, loin, 6) }
        gl.ecritCouleur(true)
        if (aspect.lieux.isNotEmpty()) { gl.melange(Gl.UN, Gl.UN); carre(LUEUR, loin, 6) }
        gl.melange(Gl.UN, Gl.RESTE)
        if (!plein) {
            gl.active(Gl.PROFONDEUR, profonde)
            if (transparent) gl.melange(Gl.ZERO, Gl.RESTE); carre(DEHORS, loin, 6); gl.melange(Gl.UN, Gl.RESTE)
            if (transparent) carre(OMBRE, loin, 6)
            gl.active(Gl.PROFONDEUR, false)
            // Le bloc est convexe : ses seules faces tournées vers nous ne se couvrent jamais.
            gl.active(Gl.FACES, true); carre(TRANCHE, cotes, 24, agrandi, (1 - part) * f.taille); gl.active(Gl.FACES, false)
        }
        gl.profondeur(Gl.PAS_PLUS_LOIN, true)
        gl.rends()
    }

    /**
     * La ville a-t-elle laissé sa profondeur ? Un voile invisible posé très loin est caché quelque part par un bâtiment (la
     * première question passe), et collé à l'œil il n'est derrière rien (la seconde ne passe que sans profondeur). Une fois
     * sûrs, on ne demande plus.
     */
    private fun sonde(voile: (Int) -> Unit) {
        if (demandees) {
            val batie = gl.reponse(questions[0]); val vide = gl.reponse(questions[1])
            if (batie == null || vide == null) return
            demandees = false
            if (batie && !vide) { profonde = true; return }
        }
        gl.ecritCouleur(false); gl.active(Gl.PROFONDEUR, true); gl.profondeur(Gl.PLUS_LOIN, false)
        gl.demande(questions[0]) { voile(VOILE) }; gl.demande(questions[1]) { voile(CONTRE) }
        gl.profondeur(Gl.PAS_PLUS_LOIN, false); gl.active(Gl.PROFONDEUR, false); demandees = true
    }

    /** Où est la caméra : le seul point que la matrice envoie nulle part (x, y et la profondeur nuls ensemble). */
    private fun oeil(m: DoubleArray): DoubleArray {
        val l = listOf(0, 1, 3).map { i -> doubleArrayOf(m[i], m[4 + i], m[8 + i], -m[12 + i]) }
        fun det(a: Int, b: Int, c: Int) = l[0][a] * (l[1][b] * l[2][c] - l[1][c] * l[2][b]) - l[0][b] * (l[1][a] * l[2][c] - l[1][c] * l[2][a]) + l[0][c] * (l[1][a] * l[2][b] - l[1][b] * l[2][a])
        val d = det(0, 1, 2); check(d != 0.0 && d.isFinite()) { "caméra illisible" }
        return doubleArrayOf(det(3, 1, 2) / d, det(0, 3, 2) / d, det(0, 1, 3) / d)
    }

    /** La carte s'en va : tout est rendu à la carte graphique. */
    fun libere() { if (programme != 0) { listOf(loin, cotes).forEach(gl::oublie); questions.forEach(gl::oublieQuestion); gl.oublieProgramme(programme) }; perdu() }
    /** Le contexte graphique a été perdu : plus rien n'existe, il n'y a rien à rendre. */
    fun perdu() { programme = 0; questions = IntArray(0); demandees = false; profonde = false }

    companion object {
        /** Sans la profondeur de la ville, ce qu'on laisse voir au-dessus du bord du fond (m) : les immeubles ordinaires. */
        const val TOITS = 30.0
        private const val DEHORS = 0; private const val OMBRE = 1; private const val TRANCHE = 2; private const val LUEUR = 3; private const val VOILE = 4; private const val CONTRE = 5
        private val NOMS = listOf("M", "mode", "c", "ep", "m", "lum", "nl", "L", "sc", "toit", "oeil")
        private const val MAT = 0; private const val MODE = 1; private const val C = 2; private const val EP = 3; private const val M = 4
        private const val LUM = 5; private const val NL = 6; private const val L = 7; private const val SC = 8; private const val TOIT = 9; private const val OEIL = 10

        private const val SOMMETS = """#version 300 es
in vec3 p;in vec3 n;uniform mat4 M;uniform vec2 sc;out vec3 vp;out vec3 vn;
void main(){vec3 q=vec3(p.xy*sc.x,p.z*sc.y);vp=q;vn=n;gl_Position=M*vec4(q,1.);}"""

        // Les mêmes gris que le croquis, de nuit. Hors du carré on peint le fond (#202020) au lieu d'effacer, parce que la carte
        // d'Android est une surface opaque ; l'ombre du bloc tombe sur ce fond, 60 dp plus bas que la ville.
        // coupe() : où le regard sort du carré, au-dessus du sol. Toujours le même volume, donc aucune encoche aux coins ; sans
        // profondeur (toit > 0) on garde ce qui sort sous cette hauteur, avec elle on peint ce qui est plus loin que la sortie.
        private const val COULEURS = """#version 300 es
precision highp float;precision highp int;in vec3 vp;in vec3 vn;uniform int mode;uniform float c,ep,m,toit;uniform mat4 M;uniform vec3 lum,oeil;uniform int nl;uniform vec2 L[8];out vec4 o;
float bord(vec2 q){vec2 a=abs(q);return max(a.x,a.y)-c;}
float ombre(){vec2 q=vp.xy+(vp.xy-oeil.xy)*(ep/oeil.z);float d=length(max(abs(q)-c,0.))/c;return .62*pow(max(0.,1.-d/.42),2.);}
float lampe(vec3 q){float s=0.;for(int i=0;i<8;i++){if(i>=nl)break;float d=length(q-vec3(L[i],14.*m))/m;s+=1./(1.+d*d/1500.)*(1.-smoothstep(40.,230.,d));}return min(s,1.4);}
float coupe(){vec2 r=vp.xy-oeil.xy;r+=vec2(lessThan(abs(r),vec2(1e-4)))*1e-3;vec2 a=(-c-oeil.xy)/r,b=(c-oeil.xy)/r,x=min(a,b),y=max(a,b);float e=max(x.x,x.y),s=min(y.x,y.y);
if(e>=s||s<=0.||s>=1.)return gl_DepthRange.near;vec3 q=mix(oeil,vec3(vp.xy,0.),s);if(toit>0.&&q.z<toit)discard;
vec4 k=M*vec4(q,1.);return .5*(gl_DepthRange.diff*k.z/k.w+gl_DepthRange.near+gl_DepthRange.far);}
void main(){gl_FragDepth=gl_FragCoord.z;
if(mode>3){gl_FragDepth=mode==4?.9999:0.;o=vec4(0.);return;}
if(mode==0||mode==1){float d=bord(vp.xy);float a=clamp(d/max(fwidth(d),1e-4)+.5,0.,1.);if(a<=0.)discard;gl_FragDepth=coupe();
if(mode==1){o=vec4(0.,0.,0.,ombre()*a);return;}
o=vec4(vec3(32./255.)*(1.-ombre()),1.)*a;return;}
if(mode==2){float h=max(0.,-vp.z/ep);float f=vn.x<-.5?.9:vn.x>.5?.62:vn.y>.5?.76:.5;vec3 b=mix(vec3(.235,.23,.222),vec3(.105,.103,.1),pow(h,.7))*(f+.35);b+=vec3(.2,.19,.175)*(1.-smoothstep(0.,.035,h));b*=1.-.12*step(.5,fract(h*3.2+.1));b+=lum*lampe(vec3(vp.xy,0.))*.22*exp(-h*5.);o=vec4(b,1.);return;}
float s=lampe(vec3(vp.xy,2.*m));o=vec4(lum*s*.5,0.);}"""
    }
}
