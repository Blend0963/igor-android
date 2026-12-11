package work.igor.explorer.ecrans.carte

import work.igor.commun.explorer.PointGeo
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * Le cadrage du zoom de jonction (croquis 86 ; capture du 10 décembre 2026 : à 60 m d'un rond-point, la flèche était
 * sortie de l'écran et le rond-point collé en bas, parce que la caméra se posait sur la jonction à un zoom tiré de la
 * seule distance, sans rien savoir des panneaux ni du format de l'écran).
 *
 * La règle : à chaque relevé, la caméra cadre la jonction (avec l'anneau et 40 m de la sortie) et la voiture dans la
 * zone que les panneaux laissent voir (l'écran moins le bandeau, la vitesse, les boutons, le panneau du bas, un panneau
 * ouvert), moins une marge de sécurité ([CadrageJonction.MARGE_DP]). La jonction est au milieu de cette zone ; le zoom
 * est le plus fort qui l'y garde avec tout le reste ([CadrageJonction.zoomCible]), borné. Si même le zoom le plus
 * large ne suffit pas (une sortie d'autoroute prise de loin), la voiture reste dans la zone et la jonction s'en
 * approche autant qu'elle peut ([CadrageJonction.cadre]). Le lissage (zoom qui ne fait que se resserrer, doucement)
 * est l'affaire de ZoomCarrefour. Pur : ni Android, ni moteur de carte ; toutes les mesures en dp.
 */

/** Un rectangle de l'écran, en dp (y vers le bas). */
data class RectDp(val gauche: Double, val haut: Double, val droite: Double, val bas: Double) {
    val largeur: Double get() = droite - gauche
    val hauteur: Double get() = bas - haut

    /** Les deux rectangles se recouvrent (se toucher par un bord ne compte pas). */
    fun croise(o: RectDp): Boolean = o.gauche < droite && o.droite > gauche && o.haut < bas && o.bas > haut

    fun decale(dx: Double, dy: Double) = RectDp(gauche + dx, haut + dy, droite + dx, bas + dy)
}

/** La carte ([largeurDp] × [hauteurDp]) et ce qui la masque, mesuré dans la mise en page ([obstacles], dans le repère de la carte). */
data class ZoneVisible(val largeurDp: Double, val hauteurDp: Double, val obstacles: List<RectDp>) {
    /**
     * La zone libre : le plus grand rectangle (en surface) qu'aucun obstacle ne recouvre. Ses bords ne peuvent être que
     * ceux de l'écran ou des obstacles : on les essaie tous (quelques obstacles, quelques milliers d'essais). Si les
     * panneaux ne laissent rien d'utile (moins de [MIN_COTE_DP] de côté), tout l'écran.
     */
    fun libre(): RectDp {
        val ecran = RectDp(0.0, 0.0, largeurDp, hauteurDp)
        val obs = obstacles.mapNotNull { o ->
            RectDp(max(0.0, o.gauche), max(0.0, o.haut), min(largeurDp, o.droite), min(hauteurDp, o.bas)).takeIf { it.largeur > 0 && it.hauteur > 0 }
        }
        val gauches = (listOf(0.0) + obs.map { it.droite }).distinct()
        val droites = (listOf(largeurDp) + obs.map { it.gauche }).distinct()
        val hauts = (listOf(0.0) + obs.map { it.bas }).distinct()
        val bas = (listOf(hauteurDp) + obs.map { it.haut }).distinct()
        var mieux: RectDp? = null
        var surface = 0.0
        for (g in gauches) for (d in droites) {
            if (d - g <= 0) continue
            for (h in hauts) for (b in bas) {
                val s = (d - g) * (b - h)
                if (b - h <= 0 || s <= surface) continue
                val r = RectDp(g, h, d, b)
                if (obs.none { r.croise(it) }) { mieux = r; surface = s }
            }
        }
        val m = mieux
        return if (m == null || m.largeur < min(MIN_COTE_DP, largeurDp) || m.hauteur < min(MIN_COTE_DP, hauteurDp)) ecran else m
    }

    companion object {
        const val MIN_COTE_DP = 160.0

        /** Avant toute mesure (et dans les essais) : un téléphone en portrait, bandeau en haut, panneau en bas, boutons à droite. */
        val DEFAUT = ZoneVisible(411.0, 900.0, listOf(RectDp(0.0, 0.0, 411.0, 200.0), RectDp(350.0, 360.0, 411.0, 540.0), RectDp(0.0, 740.0, 411.0, 900.0)))
    }
}

/**
 * Ce qui masque la carte, tel que la mise en page le mesure (EcranGuidage, la feuille ouverte) : chaque morceau se
 * pose sous un nom et s'en va quand il quitte l'écran. Écrit par l'interface, lu par le moteur à chaque relevé.
 */
class ObstaclesCarte {
    private val rects = ConcurrentHashMap<String, RectDp>()
    @Volatile private var carte: RectDp? = null

    /** Appelé à chaque mesure (les essais des captures y lisent la zone avant que l'écran ne s'en aille). */
    @Volatile var aChaqueMesure: (() -> Unit)? = null

    /** Où est la carte (dans le même repère que les obstacles : celui de la fenêtre). */
    fun carte(r: RectDp?) { carte = r; if (r != null) aChaqueMesure?.invoke() }
    fun pose(cle: String, r: RectDp) { rects[cle] = r; aChaqueMesure?.invoke() }
    fun retire(cle: String) { rects.remove(cle) }

    /** La zone de la carte et ses obstacles, dans le repère de la carte ; null tant que la carte n'est pas mesurée. */
    fun zone(): ZoneVisible? {
        val c = carte?.takeIf { it.largeur > 0 && it.hauteur > 0 } ?: return null
        return ZoneVisible(c.largeur, c.hauteur, rects.values.filter { it.largeur > 0 && it.hauteur > 0 }.map { it.decale(-c.gauche, -c.haut) })
    }
}

object CadrageJonction {
    /**
     * Les bornes du zoom. 17,5 au plus : un rond-point de 30 à 60 m et le départ de ses branches tiennent dans un
     * téléphone plié (≈ 0,3 m par dp à Paris) ; plus près, on ne voit plus où mènent les branches. 15 au moins en ville
     * (≈ 1,6 m par dp : les 250 m de la fenêtre, l'anneau et la sortie tiennent dans 300 dp), 14,5 sur l'autoroute
     * (la fenêtre s'ouvre jusqu'à 500 m) ; plus large, la jonction n'est plus lisible.
     */
    const val ZOOM_MAX = 17.5
    const val ZOOM_MIN_VILLE = 15.0
    const val ZOOM_MIN_AUTOROUTE = 14.5
    /** La marge de sécurité autour de la zone libre : la moitié de la flèche et un peu d'air. */
    const val MARGE_DP = 28.0
    /** Le zoom se resserre de 0,4 par seconde au plus (pas de saut). */
    const val VITESSE_ZOOM = 0.4

    private const val R = 6_378_137.0
    private const val CIRCONFERENCE = 40_075_016.686

    /** Les dp par mètre au sol à [zoom], à la latitude [lat] (512 dp pour le monde au zoom 0, comme Mapbox). */
    fun dpParMetre(zoom: Double, lat: Double): Double = 512 * Math.pow(2.0, zoom) / (CIRCONFERENCE * cos(Math.toRadians(lat)))

    private fun zoomDe(dpParMetre: Double, lat: Double): Double = ln(dpParMetre * CIRCONFERENCE * cos(Math.toRadians(lat)) / 512) / ln(2.0)

    /** [p] vu de [o] : mètres vers l'est, vers le nord (plan tangent : moins d'un kilomètre). */
    private fun metres(o: PointGeo, p: PointGeo): Pair<Double, Double> =
        Math.toRadians(p.lon - o.lon) * R * cos(Math.toRadians(o.lat)) to Math.toRadians(p.lat - o.lat) * R

    /** Mètres (est, nord) → mètres à l'écran (droite, haut) pour une carte tournée de [cap] degrés. */
    private fun versEcranM(est: Double, nord: Double, cap: Double): Pair<Double, Double> {
        val b = Math.toRadians(cap)
        return est * cos(b) - nord * sin(b) to est * sin(b) + nord * cos(b)
    }

    /** Où [p] tombe à l'écran (dp, y vers le bas), pour une caméra à plat posée sur [centre] à [zoom], tournée de [cap]. */
    fun versEcran(centre: PointGeo, zoom: Double, cap: Double, largeur: Double, hauteur: Double, p: PointGeo): Pair<Double, Double> {
        val s = dpParMetre(zoom, centre.lat)
        val (e, n) = metres(centre, p)
        val (u, v) = versEcranM(e, n, cap)
        return largeur / 2 + u * s to hauteur / 2 - v * s
    }

    /** La zone où tout doit tomber : la zone libre moins la marge (centre, demi-largeur, demi-hauteur). */
    private data class Cible(val cx: Double, val cy: Double, val hx: Double, val hy: Double)

    private fun cible(zone: ZoneVisible): Cible {
        val l = zone.libre()
        return Cible((l.gauche + l.droite) / 2, (l.haut + l.bas) / 2, max(1.0, l.largeur / 2 - MARGE_DP), max(1.0, l.hauteur / 2 - MARGE_DP))
    }

    /**
     * Le zoom le plus fort qui garde, la jonction [jonction] au milieu de la zone libre, la voiture [voiture] et
     * [autres] (l'anneau, la sortie, la route jusqu'à la voiture) dans cette zone ; borné entre [zMin] et [zMax].
     */
    fun zoomCible(jonction: PointGeo, autres: List<PointGeo>, voiture: PointGeo, cap: Double, zone: ZoneVisible, zMin: Double, zMax: Double): Double {
        val c = cible(zone)
        var ru = 1.0; var rv = 1.0
        for (p in autres + voiture) {
            val (e, n) = metres(jonction, p)
            val (u, v) = versEcranM(e, n, cap)
            ru = max(ru, abs(u)); rv = max(rv, abs(v))
        }
        return zoomDe(min(c.hx / ru, c.hy / rv), jonction.lat).coerceIn(zMin, zMax)
    }

    /** Le cadre : [centre] le point de la carte au milieu de l'écran ; [tout] : tout tient ; [voiture] : la voiture au moins. */
    data class Cadre(val centre: PointGeo, val zoom: Double, val tout: Boolean, val voiture: Boolean, val jonctionAuCentre: Boolean)

    /**
     * Le cadre à [zoom] : la jonction au plus près du milieu de la zone libre, avec, par ordre de priorité, tout dans la
     * zone, sinon la voiture et la jonction, sinon la voiture seule.
     */
    fun cadre(jonction: PointGeo, autres: List<PointGeo>, voiture: PointGeo, cap: Double, zone: ZoneVisible, zoom: Double): Cadre {
        val c = cible(zone)
        val s = dpParMetre(zoom, jonction.lat)
        // Chaque point, en dp depuis la jonction (x à droite, y vers le bas).
        fun dp(p: PointGeo): Pair<Double, Double> { val (e, n) = metres(jonction, p); val (u, v) = versEcranM(e, n, cap); return u * s to -v * s }
        val pv = dp(voiture)
        val tous = autres.map(::dp) + pv + (0.0 to 0.0)
        // Le décalage de la jonction depuis le milieu de la zone, pour que chaque point de [pts] y tienne.
        fun intervalle(pts: List<Pair<Double, Double>>): Pair<Double, Double>? {
            var gx = -Double.MAX_VALUE; var dx = Double.MAX_VALUE; var gy = -Double.MAX_VALUE; var dy = Double.MAX_VALUE
            for ((x, y) in pts) { gx = max(gx, -c.hx - x); dx = min(dx, c.hx - x); gy = max(gy, -c.hy - y); dy = min(dy, c.hy - y) }
            return if (gx <= dx && gy <= dy) 0.0.coerceIn(gx, dx) to 0.0.coerceIn(gy, dy) else null
        }
        val tout = intervalle(tous)
        val dec = tout ?: intervalle(listOf(pv, 0.0 to 0.0)) ?: intervalle(listOf(pv))
        val (ox, oy) = dec ?: (0.0 to 0.0)
        // Du point de la jonction à l'écran jusqu'au milieu de l'écran, en mètres, puis vers l'est et le nord.
        val du = (zone.largeurDp / 2 - (c.cx + ox)) / s
        val dv = -(zone.hauteurDp / 2 - (c.cy + oy)) / s
        val b = Math.toRadians(cap)
        val est = du * cos(b) + dv * sin(b)
        val nord = -du * sin(b) + dv * cos(b)
        val centre = PointGeo(jonction.lat + Math.toDegrees(nord / R), jonction.lon + Math.toDegrees(est / (R * cos(Math.toRadians(jonction.lat)))))
        return Cadre(centre, zoom, tout != null, dec != null, abs(ox) < 0.5 && abs(oy) < 0.5)
    }
}
