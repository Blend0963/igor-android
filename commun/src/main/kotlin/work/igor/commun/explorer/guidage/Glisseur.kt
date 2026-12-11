package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.PointGeo
import kotlin.math.max
import kotlin.math.min

/**
 * Ce que le repère doit rejoindre : une position (calée ou brute), sa vitesse (m/s), son heure, et, calée, la ligne de
 * la route retenue, orientée dans le sens de la marche ([CalageRoute] la donne).
 */
data class Cible(val point: PointGeo, val cap: Double?, val vitesse: Double, val instant: Long, val ligne: List<PointGeo>? = null)

/** Le repère à montrer à cette image. */
data class Glisse(val point: PointGeo, val cap: Double?)

/**
 * Le repère image par image (conception « GPS fluide » du 11 décembre 2026, dans l'atelier). Le GPS donne un point
 * par seconde ; le glisser en ligne droite d'un point à l'autre faisait des à-coups et coupait les ronds-points.
 *
 * - Calée (avec une ligne) : le repère avance LE LONG de la ligne, à la vitesse mesurée, avec un rattrapage doux vers
 *   la position du GPS prolongée ([PROLONGE_MS] au plus) ; il ne recule pas, sauf si le GPS le dit à plus de
 *   [RECUL_SAUT_M] en arrière (il saute). Il est donc toujours sur la route.
 * - Brute : il glisse vers la position prolongée en ligne droite ; au-delà de [SAUT_M] d'écart, il saute.
 * - Sans image depuis [ARRET_IMAGES_MS] (carte cachée), il reprend directement là où il doit être.
 *
 * Pur, sans Android : la carte l'appelle à chaque image.
 */
class Glisseur {
    private var cible: Cible? = null
    private var ligne: List<PointGeo>? = null
    private var cumuls: DoubleArray = DoubleArray(0)
    /** L'abscisse de la cible sur la ligne. */
    private var sCible = 0.0
    /** L'abscisse montrée (avec une ligne), ou le point montré (sans). */
    private var sVu: Double? = null
    private var pointVu: PointGeo? = null
    private var capVu: Double? = null
    private var image: Long? = null

    fun recoit(c: Cible) {
        val l = c.ligne?.takeIf { it.size >= 2 }
        val vu = vuActuel()
        cible = c
        if (l == null) {
            ligne = null; sVu = null
            pointVu = vu
            return
        }
        val cu = Geodesie.cumuls(l)
        val surC = Geodesie.surLigne(c.point, l) ?: return
        sCible = abscisse(l, cu, surC)
        // Le point montré, porté sur la nouvelle ligne s'il en est assez près ; sinon on part de la cible.
        val reprise = vu?.let { Geodesie.surLigne(it, l) }?.takeIf { it.distance < REPRISE_M }?.let { abscisse(l, cu, it) }
        ligne = l; cumuls = cu
        sVu = when {
            reprise == null -> sCible
            sCible < reprise - RECUL_SAUT_M -> sCible
            else -> reprise
        }
        pointVu = null
    }

    fun oublie() { cible = null; ligne = null; sVu = null; pointVu = null; capVu = null; image = null }

    fun position(maintenant: Long): Glisse? {
        val c = cible ?: return null
        val avant = image
        image = maintenant
        val dt = if (avant == null) null else (maintenant - avant).coerceAtLeast(0L)
        val saute = dt == null || dt > ARRET_IMAGES_MS
        val ecoule = (maintenant - c.instant).coerceIn(0L, PROLONGE_MS) / 1000.0
        val v = if (c.vitesse > ARRET_MS) c.vitesse else 0.0
        val l = ligne
        val point: PointGeo
        val capCible: Double?
        if (l != null) {
            // Au-delà du bout de la ligne (bord de tuile, petite voie), le repère continue tout droit au cap du dernier
            // morceau, jusqu'à la ligne suivante : il ne se fige pas.
            val cible = sCible + v * ecoule
            val s0 = sVu ?: cible
            val s = if (saute) cible else {
                val t = dt!! / 1000.0
                val pas = v * t + (cible - s0) * min(1.0, t / TAU_LIGNE_S)
                s0 + max(0.0, pas)
            }.let { x -> min(x, max(cumuls.last(), cible)) }  // hors de la ligne : pas plus loin que le GPS prolongé
            sVu = s
            val bout = cumuls.last()
            if (s > bout) {
                val capFin = Geodesie.cap(l[l.size - 2], l.last())
                point = Geodesie.projette(l.last(), capFin, s - bout)
                capCible = capFin
            } else {
                point = Geodesie.pointA(l, cumuls, s)
                capCible = capA(l, s)
            }
        } else {
            val but = if (v > 0 && c.cap != null) Geodesie.projette(c.point, c.cap, v * ecoule) else c.point
            val p0 = pointVu
            point = if (saute || p0 == null || Geodesie.distance(p0, but) > SAUT_M) but else {
                val f = min(1.0, dt!! / 1000.0 / TAU_BRUT_S)
                PointGeo(p0.lat + (but.lat - p0.lat) * f, p0.lon + (but.lon - p0.lon) * f)
            }
            pointVu = point
            capCible = c.cap
        }
        capVu = when {
            capCible == null -> capVu
            saute || capVu == null -> capCible
            else -> tourne(capVu!!, capCible, min(1.0, dt!! / 1000.0 / TAU_CAP_S))
        }
        return Glisse(point, capVu)
    }

    private fun vuActuel(): PointGeo? = pointVu ?: ligne?.let { l -> sVu?.let { s ->
        if (s > cumuls.last()) Geodesie.projette(l.last(), Geodesie.cap(l[l.size - 2], l.last()), s - cumuls.last()) else Geodesie.pointA(l, cumuls, s)
    } }

    private fun abscisse(l: List<PointGeo>, cu: DoubleArray, s: SurLigne): Double =
        cu[s.segment - 1] + Geodesie.distance(l[s.segment - 1], s.point)

    private fun capA(l: List<PointGeo>, s: Double): Double {
        var i = 1
        while (i < l.size - 1 && cumuls[i] < s) i++
        return Geodesie.cap(l[i - 1], l[i])
    }

    /** De [de] vers [vers] par le plus court, d'une part [f]. */
    private fun tourne(de: Double, vers: Double, f: Double): Double {
        val d = ((vers - de + 540) % 360) - 180
        return (de + d * f + 360) % 360
    }

    companion object {
        /**
         * La position du GPS est prolongée 2,5 s au plus après son heure : un relevé jeté (la carte en garde un par
         * seconde) laisse 2 s sans cible, le repère ne doit pas s'arrêter en route.
         */
        const val PROLONGE_MS = 2_500L
        const val RECUL_SAUT_M = 25.0
        const val SAUT_M = 80.0
        /** Le point montré, à moins de 15 m d'une nouvelle ligne, y continue. */
        const val REPRISE_M = 15.0
        const val ARRET_IMAGES_MS = 250L
        /** En dessous, la voiture est arrêtée : rien n'est prolongé. */
        const val ARRET_MS = 0.5
        private const val TAU_LIGNE_S = 0.8
        private const val TAU_BRUT_S = 0.3
        private const val TAU_CAP_S = 0.3
    }
}
