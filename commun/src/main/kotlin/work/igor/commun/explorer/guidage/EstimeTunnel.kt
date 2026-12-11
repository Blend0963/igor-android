package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.PointGeo

/**
 * La position estimée le long de l'itinéraire quand le GPS se tait (un tunnel ; conception « GPS fluide » du
 * 11 décembre 2026). Après [silenceMs] sans point GPS, alors que la voiture était sur l'itinéraire, `pas` rend chaque
 * seconde l'abscisse estimée : la dernière, plus le chemin fait à la vitesse réelle (OBD) si on la connaît, sinon à la
 * dernière vitesse du GPS. Bornée à la fin du trajet ; plus rien après [maxMs] sans GPS. Pur, sans Android.
 */
class EstimeTunnel(private val silenceMs: Long = 3_000, private val maxMs: Long = 15 * 60_000L, private val sansReelleMaxMs: Long = 2 * 60_000L) {
    private var aGps: Double? = null
    private var vGps = 0.0
    private var tGps = 0L
    private var aEst: Double? = null
    private var tPas = 0L
    /** La dernière vitesse OBD vue pendant ce silence : un hoquet de la mesure ne ramène pas la vitesse d'avant. */
    private var derniereReelle: Double? = null

    /** Un vrai point GPS : [a] son abscisse sur l'itinéraire (null : hors de l'itinéraire), [vitesse] en m/s. */
    fun gps(a: Double?, vitesse: Double, instant: Long) {
        aGps = a; vGps = vitesse; tGps = instant; aEst = null; derniereReelle = null
    }

    fun oublie() { aGps = null; aEst = null; derniereReelle = null }

    fun actif(maintenant: Long): Boolean = aEst != null && maintenant - tGps <= maxMs

    /** L'abscisse estimée, ou null quand il n'y a rien à estimer. [vitesseReelle] en m/s (OBD), null si inconnue. */
    fun pas(maintenant: Long, vitesseReelle: Double?, total: Double): Double? {
        val a0 = aGps ?: return null
        val silence = maintenant - tGps
        if (silence < silenceMs || silence > maxMs) { if (silence > maxMs) aEst = null; return null }
        if (vitesseReelle != null) derniereReelle = vitesseReelle
        val reelle = derniereReelle
        // Sans vitesse réelle, la dernière du GPS ne vaut que 2 min : la flèche reste où elle est (estime toujours active).
        if (reelle == null && silence > sansReelleMaxMs) return null
        val v = (reelle ?: vGps).coerceAtLeast(0.0)
        val depuis = aEst ?: a0
        val t0 = if (aEst == null) tGps else tPas
        val a = minOf(total, depuis + v * (maintenant - t0).coerceAtLeast(0L) / 1000.0)
        aEst = a; tPas = maintenant
        return a
    }

    /** Le repère estimé : son point, le cap de la route à cet endroit, et la route de 100 m derrière à 400 m devant. */
    data class Estimee(val point: PointGeo, val cap: Double, val ligne: List<PointGeo>)

    companion object {
        fun sur(parcours: Parcours, a: Double): Estimee {
            val t = parcours.trace; val cu = parcours.cumuls
            val x = a.coerceIn(0.0, parcours.total)
            val p = Geodesie.pointA(t, cu, x)
            val de = maxOf(0.0, x - 1.0); val vers = minOf(parcours.total, x + 1.0)
            val cap = Geodesie.cap(Geodesie.pointA(t, cu, de), Geodesie.pointA(t, cu, vers))
            val ligne = Geodesie.morceau(t, cu, maxOf(0.0, x - 100.0), minOf(parcours.total, x + 400.0)).takeIf { it.size >= 2 } ?: t
            return Estimee(p, cap, ligne)
        }
    }
}
