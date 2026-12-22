package work.igor.commun.explorer

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/** La place prise par l'interface sur chaque bord de la carte (dp) : le tracé est cadré dans ce qui reste. */
data class MargesCadre(
    val haut: Int, val droite: Int, val bas: Int, val gauche: Int,
    /**
     * Déjà ajustées à l'écran par qui les donne (RechercheSurCarte.marges) : [Cadrage.camera] les prend telles
     * quelles, sans les réduire. Un panneau qui couvre la carte ne se rogne pas : une épingle finirait dessous.
     */
    val tenues: Boolean = false,
) {
    constructor(tout: Int) : this(tout, tout, tout, tout)
}

/**
 * Le cadrage d'un tracé (une séance de la montre) sur la carte : le centre et le zoom qui montrent tout le tracé dans
 * la place libre ([MargesCadre]), carte au nord, à plat ou penchée ([inclinaison], en degrés).
 *
 * Calculé ici plutôt que par `cameraForCoordinates` de Mapbox : celui-ci rend une caméra vide tant que la carte n'a
 * pas sa taille (défaut du 11 décembre 2026 : l'aperçu et Explorer restaient sur la France entière), ignore les
 * panneaux posés sur la carte et zoome au maximum sur un seul point. Les mesures sont en dp, comme le moteur de Mapbox
 * (tuiles de 512, projection de Mercator, champ de vision de 36,87°).
 */
object Cadrage {
    /** Le plus près pour un tracé très court ou d'un seul point : une rue et ses abords. */
    const val ZOOM_MAX = 16.0
    const val ZOOM_MIN = 1.0
    private const val TUILE = 512.0
    /** La distance de la caméra au centre, en hauteurs d'écran (champ de vision de Mapbox, 36,87°). */
    private const val RECUL = 1.5

    data class Camera(val centre: PointGeo, val zoom: Double)

    /** Une position utilisable : des nombres, sur le globe, et pas (0, 0), qu'une montre donne quand elle n'a pas de position. */
    fun valide(p: PointGeo): Boolean = p.lat.isFinite() && p.lon.isFinite() && p.lat in -85.0..85.0 && p.lon in -180.0..180.0 &&
        !(p.lat == 0.0 && p.lon == 0.0)

    /**
     * La caméra qui montre tous les [points] valides dans [largeur] × [hauteur] (dp) moins les [marges] ; null sans point
     * valide, ou tant que la carte n'a pas de taille. Des marges qui ne laisseraient presque rien sont réduites.
     */
    fun camera(points: List<PointGeo>, largeur: Double, hauteur: Double, marges: MargesCadre, inclinaison: Double = 0.0): Camera? {
        val ok = points.filter(::valide)
        if (ok.isEmpty() || largeur <= 0 || hauteur <= 0) return null
        val m = reduites(marges, largeur, hauteur)
        val mx = ok.map { x(it.lon) }; val my = ok.map { y(it.lat) }
        val boite = Boite(mx.min(), mx.max(), my.min(), my.max())
        // Le zoom le plus proche où tout tient (à chaque essai, le centre est replacé), par dichotomie.
        var bas = ZOOM_MIN; var haut = ZOOM_MAX
        val auMax = centre(ok, ZOOM_MAX, largeur, hauteur, m, inclinaison, boite)
        if (tient(ok, auMax, largeur, hauteur, m, inclinaison)) return auMax
        repeat(40) {
            val z = (bas + haut) / 2
            if (tient(ok, centre(ok, z, largeur, hauteur, m, inclinaison, boite), largeur, hauteur, m, inclinaison)) bas = z else haut = z
        }
        return centre(ok, bas, largeur, hauteur, m, inclinaison, boite)
    }

    /**
     * La caméra qui pose [p] au milieu de la place libre ([marges]) au [zoom] donné, carte à plat, tournée de [cap] : un lieu
     * montré au-dessus d'une feuille (RechercheSurCarte). Les marges sont prises telles quelles : même étroite, c'est
     * la place libre qui compte, le point ne doit pas finir sous la feuille.
     */
    fun pose(p: PointGeo, zoom: Double, largeur: Double, hauteur: Double, marges: MargesCadre, cap: Double = 0.0): Camera {
        if (!valide(p) || largeur <= 0 || hauteur <= 0) return Camera(p, zoom)
        val m = marges
        val monde = TUILE * 2.0.pow(zoom)
        // Le point doit tomber à (viseX, viseY) : le centre de la caméra est décalé d'autant, en sens inverse.
        val dx = (m.gauche + largeur - m.droite) / 2 - largeur / 2
        val dy = (m.haut + hauteur - m.bas) / 2 - hauteur / 2
        // Une carte tournée ([cap] : ce qui est en haut de l'écran) : le décalage de l'écran est ramené au sol.
        val t = Math.toRadians(cap)
        return Camera(PointGeo(lat(y(p.lat) - (dx * sin(t) + dy * cos(t)) / monde), lon(x(p.lon) - (dx * cos(t) - dy * sin(t)) / monde)), zoom)
    }

    /** Où [p] tombe sur l'écran (dp, depuis le coin en haut à gauche) ; null derrière l'horizon. */
    fun projette(p: PointGeo, cam: Camera, largeur: Double, hauteur: Double, inclinaison: Double = 0.0): Pair<Double, Double>? {
        val monde = TUILE * 2.0.pow(cam.zoom)
        val dx = (x(p.lon) - x(cam.centre.lon)) * monde
        val dy = (y(p.lat) - y(cam.centre.lat)) * monde
        val a = Math.toRadians(inclinaison)
        val d = RECUL * hauteur
        val profondeur = d - dy * sin(a)
        if (profondeur <= d * 0.05) return null
        val k = d / profondeur
        return (largeur / 2 + dx * k) to (hauteur / 2 + dy * cos(a) * k)
    }

    private data class Boite(val x0: Double, val x1: Double, val y0: Double, val y1: Double)

    private fun reduites(m: MargesCadre, l: Double, h: Double): MargesCadre {
        if (m.tenues) return m
        fun r(a: Int, b: Int, cote: Double): Pair<Int, Int> {
            val libre = cote * 0.4
            if (cote - a - b >= libre) return a to b
            val k = (cote - libre) / max(1, a + b)
            return (a * k).toInt() to (b * k).toInt()
        }
        val (g, d) = r(m.gauche, m.droite, l)
        val (hh, b) = r(m.haut, m.bas, h)
        return MargesCadre(hh, d, b, g)
    }

    /** Le centre qui place le tracé au milieu de la place libre, à ce zoom (quelques corrections suffisent). */
    private fun centre(ok: List<PointGeo>, zoom: Double, l: Double, h: Double, m: MargesCadre, inclinaison: Double, b: Boite): Camera {
        var cx = (b.x0 + b.x1) / 2; var cy = (b.y0 + b.y1) / 2
        val monde = TUILE * 2.0.pow(zoom)
        val viseX = (m.gauche + l - m.droite) / 2; val viseY = (m.haut + h - m.bas) / 2
        val penche = cos(Math.toRadians(inclinaison))
        repeat(6) {
            val cam = Camera(PointGeo(lat(cy), lon(cx)), zoom)
            val e = ok.mapNotNull { projette(it, cam, l, h, inclinaison) }
            if (e.size < ok.size) return cam
            val ex = (e.minOf { it.first } + e.maxOf { it.first }) / 2 - viseX
            val ey = (e.minOf { it.second } + e.maxOf { it.second }) / 2 - viseY
            if (kotlin.math.abs(ex) < 0.1 && kotlin.math.abs(ey) < 0.1) return cam
            cx += ex / monde
            cy += ey / (monde * penche)
        }
        return Camera(PointGeo(lat(cy), lon(cx)), zoom)
    }

    private fun tient(ok: List<PointGeo>, cam: Camera, l: Double, h: Double, m: MargesCadre, inclinaison: Double): Boolean = ok.all { p ->
        val e = projette(p, cam, l, h, inclinaison) ?: return@all false
        e.first >= m.gauche && e.first <= l - m.droite && e.second >= m.haut && e.second <= h - m.bas
    }

    // Mercator, de 0 à 1 (le monde entier), y vers le sud.
    private fun x(lon: Double) = (lon + 180.0) / 360.0
    private fun y(lat: Double) = (1 - ln(tan(PI / 4 + Math.toRadians(lat) / 2)) / PI) / 2
    private fun lon(x: Double) = x * 360.0 - 180.0
    private fun lat(y: Double) = Math.toDegrees(2 * atan(exp((1 - 2 * y) * PI)) - PI / 2)
}
