package work.igor.explorer.ecrans.sport.montagne

import work.igor.commun.sport.montagne.CameraMontagne
import work.igor.commun.sport.montagne.CasesTerritoire
import work.igor.commun.sport.montagne.ImageMontagne
import work.igor.commun.sport.montagne.Teinte
import work.igor.commun.sport.montagne.Terrain
import work.igor.commun.sport.montagne.Trace
import work.igor.explorer.ecrans.bloc.Gl
import java.nio.ByteBuffer
import java.util.IdentityHashMap
import kotlin.math.sqrt

/** Les ordres d'OpenGL en plus de ceux du bloc d'Explorer : des images, un maillage, une bande qui change. */
interface GlMontagne : Gl {
    data class Maillage(val tableau: Int, val sommets: Int, val triangles: Int, val nombre: Int)
    /** Une image de [l] × [h], quatre octets par point ; [proche] : sans adoucir entre deux points. */
    fun image(l: Int, h: Int, octets: ByteBuffer, proche: Boolean): Int
    fun oublieImage(i: Int)
    fun lie(place: Int, image: Int)
    fun maillage(sommets: ByteBuffer, triangles: ByteBuffer): Maillage
    fun dessine(m: Maillage)
    fun oublie(m: Maillage)
    /** Remplace le contenu d'un tableau de trois réels par sommet et le dessine en bande. */
    fun bande(s: Gl.Sommets, octets: ByteBuffer, nombre: Int)
    fun ecritProfondeur(oui: Boolean)
    fun efface(l: Int, h: Int)
}

/**
 * La montagne d'Igor Sport, dessinée comme sur le croquis 207 (montagne.js : mêmes programmes, mêmes nombres). Tout sur le
 * fil du dessin. Les images d'un terrain ou d'une trace sont envoyées une fois et oubliées quand elles ne servent plus.
 */
class DessinMontagne(private val gl: GlMontagne) {
    private class Programme(val gl: Gl, val p: Int) { private val u = HashMap<String, Int>(); operator fun get(n: String) = u.getOrPut(n) { gl.uniforme(p, n) } }
    private class TerrainGl(val m: GlMontagne.Maillage, val n: Int)
    private class TraceGl(val s: Gl.Sommets, val d: Int, val v: Int)

    private lateinit var pT: Programme; private lateinit var pL: Programme; private lateinit var pO: Programme
    private lateinit var murs: Gl.Sommets; private lateinit var sol: Gl.Sommets
    private var vide = 0
    private val terrains = IdentityHashMap<Terrain, TerrainGl>(); private val traces = IdentityHashMap<Trace, TraceGl>(); private val cases = IdentityHashMap<ByteArray, Int>()

    /** Lève une exception si l'appareil refuse : la carte d'avant reste alors. */
    fun prepare() {
        pT = Programme(gl, gl.programme(TERRAIN_S, TERRAIN_C)); pL = Programme(gl, gl.programme(LIGNE_S, LIGNE_C)); pO = Programme(gl, gl.programme(SOL_S, SOL_C))
        murs = gl.sommets(reels(FloatArray(3)), 12, trois); sol = gl.sommets(reels(floatArrayOf(-9f, -9f, 0f, 9f, -9f, 0f, 9f, 9f, 0f, -9f, -9f, 0f, 9f, 9f, 0f, -9f, 9f, 0f)), 12, trois)
        vide = gl.image(1, 1, octets(byteArrayOf(-1, 0, 0, -1)), false)
    }

    /** [l] × [h] : la surface en pixels ; [densite] : ses pixels par dp (le trait garde sa largeur). */
    fun dessine(i: ImageMontagne, l: Int, h: Int, densite: Float) {
        if (l < 2 || h < 2) return
        range(i)
        val t = i.terrain; val v = i.vue; val c = CameraMontagne(t, v, l.toFloat(), h.toFloat()); val tg = terrain(t); val tr = i.trace?.trace?.takeIf { it.sommets > 0 }; val trg = tr?.let(::trace); val m = c.enKm()
        gl.ecritProfondeur(true); gl.efface(l, h); gl.active(Gl.MELANGE, true); gl.melange(Gl.UN, Gl.RESTE); gl.active(Gl.FACES, false); gl.active(Gl.PROFONDEUR, false)
        if (v.plein < .98f) { gl.utilise(pO.p); gl.matrice(pO["M"], c.auSol()); gl.reels(pO["demi"], 1f); gl.dessine(sol, 6) }
        gl.active(Gl.PROFONDEUR, true); gl.utilise(pT.p)
        gl.matrice(pT["M"], m); gl.reels(pT["c"], v.x, v.y); gl.reels(pT["K"], c.k); gl.reels(pT["tk"], 1 / t.km); gl.reels(pT["lev"], v.lev); gl.reels(pT["demi"], 1f); gl.reels(pT["plein"], v.plein)
        gl.reels(pT["cont"], i.cont); gl.reels(pT["eq"], if (t.km <= 24) 100f else 500f); gl.reels(pT["ter"], i.ter); gl.reels(pT["mn"], t.min); gl.reels(pT["rev"], i.rev); gl.reels(pT["prog"], i.prog)
        gl.reels(pT["vivT"], if (tr != null) i.viv else 0f); gl.reels(pT["teinte"], i.teinte.r, i.teinte.v, i.teinte.b)
        val ter = i.cases?.image?.let { o -> cases.getOrPut(o) { gl.image(CasesTerritoire.N, CasesTerritoire.N, octets(o), true) } } ?: vide
        for ((n, p) in listOf("N" to tg.n, "D" to (trg?.d ?: vide), "T" to ter).withIndex()) { gl.lie(n, p.second); gl.entier(pT[p.first], n) }
        gl.entier(pT["mode"], 0); gl.reels(pT["cot"], 0f); gl.dessine(tg.m)
        if (v.plein < .99f) {
            gl.entier(pT["mode"], 1)
            for (f in MURS) {
                val o = Gl.octets((TRANCHES + 1) * 24)
                for (k in 0..TRANCHES) { val x = v.x + (f[0] + 2 * f[2] * k / TRANCHES) * v.demi; val y = v.y + (f[1] + 2 * f[3] * k / TRANCHES) * v.demi; o.putFloat(x).putFloat(y).putFloat(c.sol).putFloat(x).putFloat(y).putFloat(t.hauteur(x, y)) }
                o.flip(); gl.reels(pT["cot"], f[4]); gl.bande(murs, o, (TRANCHES + 1) * 2)
            }
        }
        for ((a, k) in i.autres) if (a.trace.sommets > 0) ligne(a.trace, trace(a.trace), k, 2.1f, .95f, 1f, 0f, m, c, l, h, densite)
        if (tr != null && trg != null) ligne(tr, trg, i.teinte, 2.2f, i.viv, i.prog, i.rev, m, c, l, h, densite)
        gl.rends()
    }

    private fun ligne(t: Trace, g: TraceGl, k: Teinte, large: Float, force: Float, prog: Float, rev: Float, m: FloatArray, c: CameraMontagne, l: Int, h: Int, densite: Float) {
        gl.utilise(pL.p); gl.matrice(pL["M"], m); gl.reels(pL["c"], c.v.x, c.v.y); gl.reels(pL["ec"], l / densite, h / densite); gl.reels(pL["K"], c.k); gl.reels(pL["lev"], c.v.lev); gl.reels(pL["demi"], 1f)
        gl.reels(pL["plein"], c.v.plein); gl.reels(pL["prog"], prog); gl.reels(pL["rev"], rev); gl.reels(pL["teinte"], k.r, k.v, k.b); gl.lie(0, g.v); gl.entier(pL["V"], 0)
        gl.ecritProfondeur(false); gl.reels(pL["l"], large); gl.reels(pL["force"], force); gl.dessine(g.s, t.sommets); gl.ecritProfondeur(true)
    }

    private fun terrain(t: Terrain) = terrains.getOrPut(t) { TerrainGl(gl.maillage(reels(t.sommets), Gl.octets(t.triangles.size * 4).also { it.asIntBuffer().put(t.triangles) }), gl.image(t.n, t.n, octets(t.image), false)) }
    private fun trace(t: Trace) = traces.getOrPut(t) { TraceGl(gl.sommets(reels(t.ruban), 40, listOf(Gl.Attribut(0, 3, Gl.REEL, false, 0), Gl.Attribut(1, 3, Gl.REEL, false, 12), Gl.Attribut(2, 4, Gl.REEL, false, 24))), gl.image(Trace.G, Trace.G, octets(t.lueur), false), gl.image(Trace.LARGEUR_BARRE, 1, octets(t.barre), false)) }

    /** Ce qui n'est plus montré est oublié, quand il y en a trop. */
    private fun range(i: ImageMontagne) {
        if (terrains.size > 2) for (t in terrains.keys.filter { it !== i.terrain }) terrains.remove(t)?.let { gl.oublie(it.m); gl.oublieImage(it.n) }
        if (traces.size > 24) { val la = IdentityHashMap<Trace, Boolean>(); i.trace?.let { la[it.trace] = true }; i.autres.forEach { la[it.first.trace] = true }; for (t in traces.keys.filter { it !in la }) traces.remove(t)?.let { gl.oublie(it.s); gl.oublieImage(it.d); gl.oublieImage(it.v) } }
        if (cases.size > 2) for (o in cases.keys.filter { it !== i.cases?.image }) cases.remove(o)?.let(gl::oublieImage)
    }

    companion object {
        private const val TRANCHES = 90
        private val trois = listOf(Gl.Attribut(0, 3, Gl.REEL, false, 0))
        /** Les quatre côtés : le coin, le sens, la lumière. */
        private val MURS = listOf(floatArrayOf(-1f, -1f, 1f, 0f, .25f), floatArrayOf(-1f, 1f, 1f, 0f, .62f), floatArrayOf(-1f, -1f, 0f, 1f, .95f), floatArrayOf(1f, -1f, 0f, 1f, .4f))
        private fun reels(f: FloatArray) = Gl.octets(f.size * 4).also { it.asFloatBuffer().put(f) }
        private fun octets(b: ByteArray) = Gl.octets(b.size).also { it.put(b); it.flip() }

        private const val RAMPE = """vec3 rampe(float t){vec3 a=vec3(.384,.714,.918),b=vec3(.31,.784,.741),d=vec3(.886,.663,.29),e=vec3(1.,.42,.17);return t<.33?mix(a,b,t*3.):t<.66?mix(b,d,t*3.-1.):mix(d,e,t*3.-2.);}"""
        const val TERRAIN_S = """#version 300 es
precision highp float;layout(location=0)in vec3 p;uniform mat4 M;uniform vec2 c;uniform float K,lev;out vec3 q;void main(){q=p;gl_Position=M*vec4((p.x-c.x)*K,(p.y-c.y)*K,p.z>=0.?p.z*lev:p.z,1.);}"""
        const val TERRAIN_C = """#version 300 es
precision highp float;in vec3 q;uniform vec2 c;uniform float K,tk,demi,plein,cont,eq,rev,vivT,mn,ter,cot,prog;uniform vec3 teinte;uniform sampler2D N,D,T;uniform int mode;out vec4 o;
const vec3 nuit=vec3(.094,.125,.2);
$RAMPE
void main(){vec2 m=(q.xy-c)*K;float bord=max(abs(m.x),abs(m.y));
if(mode==1){float h=q.z;float f=.42+.5*cot;vec3 b=mix(vec3(.05,.07,.12),vec3(.13,.175,.28),smoothstep(-.55,1.4,h))*f*1.5;float s=abs(fract(h*5.)-.5);b*=.93+.07*smoothstep(.0,.07,s);
 float g=texture(D,q.xy*tk).r;b+=mix(teinte,rampe(texture(D,q.xy*tk).b),rev)*pow(max(0.,1.-g*9.),2.)*.35*vivT*smoothstep(-.5,1.,h);if(plein>.99)discard;o=vec4(b,1.);return;}
if(bord>demi)discard;
vec4 n=texture(N,q.xy*tk);vec3 no=normalize(vec3(n.xy*2.-1.,.0)+vec3(0.,0.,sqrt(max(.02,1.-dot(n.xy*2.-1.,n.xy*2.-1.)))*.8));float omb=n.z,ao=n.w;
float d=max(0.,dot(no,normalize(vec3(-.62,-.45,.62)))),r=max(0.,dot(no,normalize(vec3(.7,.5,.35))));
float al=clamp(q.z/2.2,0.,1.);
vec3 base=mix(vec3(.15,.195,.31),vec3(.42,.49,.64),smoothstep(.1,.95,al));base=mix(base,vec3(.74,.79,.88),smoothstep(.78,1.,al)*smoothstep(.55,.9,no.z)*.7);
vec3 b=base*(.30*ao*ao+d*omb*.82+r*.16)+vec3(.035,.05,.10)*ao;
if(cont>.01){float a=(q.z/1.35*1000.+mn)/eq,w=max(fwidth(a),1e-5),l=1.-smoothstep(0.,1.3,abs(fract(a-.5)-.5)/w);float a5=a/5.,w5=max(fwidth(a5),1e-5),l5=1.-smoothstep(0.,1.5,abs(fract(a5-.5)-.5)/w5);b+=vec3(.6,.72,1.)*(l*.07+l5*.13)*cont;}
if(ter>.01){float t=texture(T,q.xy*tk).r;vec2 g=abs(fract(q.xy*tk*vec2(48.))-.5);float jo=(1.-smoothstep(.44,.5,max(g.x,g.y)));b=mix(b,b*.72,ter);b+=vec3(.31,.784,.741)*t*(.10+.34*jo)*ter*(.5+.6*d);}
vec2 g=texture(D,q.xy*tk).rg;float vu=1.-smoothstep(prog-.015,prog+.015,g.g);if(prog>.995)vu=1.;vec3 lu=mix(teinte,rampe(texture(D,q.xy*tk).b),rev);
b+=lu*(pow(max(0.,1.-g.r*8.),2.4)*.34+pow(max(0.,1.-g.r*30.),2.)*.30)*vivT*vu*(.35+.6*ao+.35*d);
float fo=plein*smoothstep(demi*.5,demi*.98,length(m));b=mix(b,nuit,fo);
float ar=smoothstep(demi-.02,demi,bord)*(1.-plein);b+=vec3(.3,.36,.5)*ar*.6;
o=vec4(b,1.)*(1.-plein*smoothstep(demi*.9,demi,length(m)));}"""
        const val LIGNE_S = """#version 300 es
precision highp float;layout(location=0)in vec3 a;layout(location=1)in vec3 b;layout(location=2)in vec4 e;uniform mat4 M;uniform vec2 c,ec;uniform float K,l,lev;out vec4 v;out vec2 m;
vec4 P(vec3 p){return M*vec4((p.xy-c)*K,p.z*lev+.02,1.);}void main(){vec4 A=P(a),B=P(b),Q=e.x<.5?A:B;vec2 d=normalize((B.xy/B.w-A.xy/A.w)*ec+1e-6),n=vec2(-d.y,d.x);vec2 f=(n*e.y+d*(e.x*2.-1.))*l;Q.xy+=f/ec*2.*Q.w;Q.z-=.0045*Q.w;gl_Position=Q;v=vec4(e.x<.5?e.z:e.w,e.y,0.,0.);m=(a.xy-c)*K;}"""
        const val LIGNE_C = """#version 300 es
precision highp float;in vec4 v;in vec2 m;uniform vec3 teinte;uniform float demi,prog,rev,force,plein;uniform sampler2D V;out vec4 o;
$RAMPE
void main(){if(max(abs(m.x),abs(m.y))>demi||v.x>prog)discard;vec3 k=mix(teinte,rampe(texture(V,vec2(v.x,.5)).r),rev);float a=(1.-smoothstep(.72,1.,abs(v.y)))*force*(1.-plein*smoothstep(demi*.5,demi*.9,length(m)));o=vec4(k*a,a);}"""
        const val SOL_S = """#version 300 es
precision highp float;layout(location=0)in vec3 p;uniform mat4 M;out vec3 q;void main(){q=p;gl_Position=M*vec4(p,1.);}"""
        const val SOL_C = """#version 300 es
precision highp float;in vec3 q;uniform float demi;out vec4 o;void main(){float d=length(max(abs(q.xy)-demi*.86,0.))/demi;o=vec4(0.,0.,0.,.62*pow(max(0.,1.-d/.62),2.));}"""
    }
}
