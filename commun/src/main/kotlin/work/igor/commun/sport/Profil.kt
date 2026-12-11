package work.igor.commun.sport

import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.commun.montre.Formats
import work.igor.commun.montre.distances
import work.igor.commun.montre.pentes
import work.igor.commun.montre.trace
import work.igor.commun.montre.vitesses
import work.igor.connect.contrat.Flux
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * Un point du profil : sa distance depuis le départ [d] (m), son temps [tS] (s, celui du flux), sa position, ses
 * mesures (null si absentes) et sa [fraction] de la ligne dessinée (« line-progress » de Mapbox).
 */
data class PointProfil(
    val index: Int, val d: Double, val tS: Double, val lat: Double, val lon: Double,
    val alt: Double?, val bpm: Int?, val vitesse: Double?, val puissance: Int?, val pente: Double?, val fraction: Double,
)

/**
 * Le profil d'une séance (croquis 95, « profil relié ») : les points du tracé rangés par distance. Toucher le profil
 * donne un point de la carte ([aDistance]) ; toucher la carte donne une distance du profil ([plusProche]).
 */
class Profil private constructor(val points: List<PointProfil>) {
    val total: Double get() = points.last().d
    val altMin: Double? = points.mapNotNull { it.alt }.minOrNull()
    val altMax: Double? = points.mapNotNull { it.alt }.maxOrNull()

    /** Le point à [d] mètres du départ (borné au tracé), interpolé entre ses voisins. */
    fun aDistance(d: Double): PointProfil = interpole(d.coerceIn(0.0, total)) { it.d }

    /** Le point au temps [tS] du flux (borné à la séance). */
    fun aTemps(tS: Double): PointProfil = interpole(tS.coerceIn(points.first().tS, points.last().tS)) { it.tS }

    /** Le point du tracé le plus proche de (lat, lon), projeté sur le bon segment. */
    fun plusProche(lat: Double, lon: Double): PointProfil {
        val m = cos(Math.toRadians(lat))
        var meilleur = points.first()
        var dist2 = Double.MAX_VALUE
        for (k in 1 until points.size) {
            val a = points[k - 1]; val b = points[k]
            val ax = (a.lon - lon) * m; val ay = a.lat - lat
            val bx = (b.lon - lon) * m; val by = b.lat - lat
            val dx = bx - ax; val dy = by - ay
            val l2 = dx * dx + dy * dy
            val t = if (l2 > 0) (-(ax * dx + ay * dy) / l2).coerceIn(0.0, 1.0) else 0.0
            val x = ax + t * dx; val y = ay + t * dy
            val e = x * x + y * y
            if (e < dist2) { dist2 = e; meilleur = aDistance(a.d + t * (b.d - a.d)) }
        }
        return meilleur
    }

    /**
     * Le doigt posé en (lat, lon) touche-t-il le tracé ? Le point du tracé s'il est à moins de [seuilM] mètres, sinon
     * null (la carte calcule le seuil d'après le zoom : [Geo.metresParPixel]).
     */
    fun touche(lat: Double, lon: Double, seuilM: Double): PointProfil? {
        val q = plusProche(lat, lon)
        return q.takeIf { Geodesie.distance(PointGeo(lat, lon), PointGeo(it.lat, it.lon)) <= seuilM }
    }

    /** Les positions du tracé entre [de] et [a] mètres, bouts compris (une portion à dessiner ou à cadrer). */
    fun entre(de: Double, a: Double): List<PointGeo> {
        val p = aDistance(de); val q = aDistance(a)
        return listOf(PointGeo(p.lat, p.lon)) + points.filter { it.d > p.d && it.d < q.d }.map { PointGeo(it.lat, it.lon) } + PointGeo(q.lat, q.lon)
    }

    /** La bulle de la carte : « km 3,6 · 5'49"/km » puis « 146 bpm · 868 m · 8 % » (ce qui est mesuré seulement). */
    fun bulle(p: PointProfil, sport: String = "course"): String {
        val vitesse = if (sport in setOf("velo", "vtt")) p.vitesse?.let { "${(it * 3.6).roundToInt()} km/h" }
        else MesuresSport.allure(p.vitesse)?.let { "$it/km" }
        val l1 = listOfNotNull("km ${Formats.km(p.d)}", vitesse).joinToString(" · ")
        val l2 = listOfNotNull(p.bpm?.let { "$it bpm" }, p.alt?.let { "${Formats.entier(it.roundToInt())} m" },
            p.pente?.let { "${(it * 100).roundToInt()} %" }, p.puissance?.let { "$it W" }).joinToString(" · ")
        return if (l2.isEmpty()) l1 else "$l1\n$l2"
    }

    private fun interpole(x: Double, cle: (PointProfil) -> Double): PointProfil {
        var lo = 0; var hi = points.size - 1
        if (x <= cle(points[lo])) return points[lo]
        if (x >= cle(points[hi])) return points[hi]
        while (hi - lo > 1) { val mi = (lo + hi) / 2; if (cle(points[mi]) <= x) lo = mi else hi = mi }
        val a = points[lo]; val b = points[hi]
        val l = cle(b) - cle(a)
        val t = if (l > 0) (x - cle(a)) / l else 0.0
        fun m(u: Double, v: Double) = u + (v - u) * t
        fun mn(u: Double?, v: Double?) = if (u != null && v != null) m(u, v) else u ?: v
        val n = if (t < 0.5) a else b
        return PointProfil(n.index, m(a.d, b.d), m(a.tS, b.tS), m(a.lat, b.lat), m(a.lon, b.lon), mn(a.alt, b.alt),
            n.bpm, mn(a.vitesse, b.vitesse), n.puissance, n.pente, m(a.fraction, b.fraction))
    }

    companion object {
        /** Le profil d'un flux ; null sans tracé (salle, piscine). */
        fun de(flux: Flux): Profil? {
            val tr = trace(flux)
            if (tr.size < 2) return null
            val d = distances(flux)
            val v = vitesses(flux)
            val g = pentes(flux)
            fun <T> col(c: List<T?>, i: Int): T? = if (c.size == flux.t.size) c[i] else null
            val pts = tr.map { p ->
                val i = p.index
                PointProfil(i, d[i] ?: 0.0, flux.t[i].toDouble(), p.lat, p.lon, col(flux.alt, i), col(flux.bpm, i),
                    v.getOrNull(i), col(flux.puissance, i), g.getOrNull(i), p.fraction)
            }
            return Profil(pts)
        }
    }
}

/** Les angles de la caméra et du tracé. */
object Geo {
    fun cap(a: PointGeo, b: PointGeo): Double = Geodesie.cap(a, b)

    /** Les mètres que couvre un pixel de la carte (Web Mercator, tuiles de 512) à cette latitude et ce zoom. */
    fun metresParPixel(lat: Double, zoom: Double): Double = 78_271.517 * cos(Math.toRadians(lat)) / Math.pow(2.0, zoom)

    /** L'écart entre deux caps (0 à 180°). */
    fun ecartCap(a: Double, b: Double): Double = Geodesie.ecart(a, b)

    /** Le cap entre [a] et [b] à [t] (0 à 1), par le plus court chemin (350° → 10° passe par 0°). */
    fun interpoleCap(a: Double, b: Double, t: Double): Double {
        val diff = ((b - a + 540) % 360) - 180
        return ((a + diff * t) % 360 + 360) % 360
    }
}
