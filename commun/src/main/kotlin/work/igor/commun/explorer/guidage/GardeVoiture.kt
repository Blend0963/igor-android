package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.PointGeo
import kotlin.math.max
import kotlin.math.min

/** Ce que la garde a fait d'un relevé : pris (calé), tenu (arrêt : la position montrée ne bouge pas), ou jeté (impossible). */
enum class SorteGarde { PRISE, TENUE, JETEE }

/**
 * La garde de la voiture, en amont du calage (défaut du 11 décembre 2026 : à l'arrêt, la flèche sautait dans la rue
 * d'à côté, faisait demi-tour, changeait de rue). Une voiture ne se téléporte pas. Pur, sans Android ; seulement en
 * voiture (à pied et à vélo, le Caleur garde la position brute).
 *
 * - À l'arrêt (vitesse au plus [V_ARRET] : celle de la prise OBD si elle est connue, sinon celle du GPS), la position
 *   et le cap montrés sont FIGÉS sur la dernière position calée : ni demi-tour, ni autre rue, ni cap du GPS (faux à
 *   l'arrêt). La voiture repart au-dessus de [V_REPART] (deux relevés de suite au GPS, un seul avec l'OBD). Au pas
 *   (bouchon), la flèche n'avance que le long de sa rue, vers l'avant, quand la moyenne de [RAMPE_N] relevés est
 *   devant elle d'au moins [RAMPE_M] (ou de la précision du GPS) et que le GPS dit rouler ([V_RAMPE]).
 * - En roulant, un relevé est jeté s'il est trop loin du précédent pour une voiture ([plausible]) ou s'il retourne le
 *   cap de plus de [DEMI_TOUR] en moins de [DEMI_TOUR_MS] sans s'être arrêtée.
 * - Jamais bloquée : après [PERTE_MS] sans relevé (tunnel, application rouverte), le premier relevé est repris d'où il
 *   est ; et [SUITE_N] relevés jetés mais cohérents entre eux (le GPS qui se recale) sont repris.
 */
class GardeVoiture {
    /** La dernière position montrée (calée, tenue ou estimée). */
    private var montre: Calage? = null
    /** Le dernier relevé admis, à sa vitesse retenue : les sauts se mesurent depuis lui. À l'arrêt, au point tenu. */
    private var reference: Releve? = null
    private var etat = EtatCalage()
    private var arret = false
    private var rapides = 0
    private val jetes = mutableListOf<Releve>()
    private val lents = mutableListOf<Releve>()

    /**
     * Un relevé [r] ; [vitesseObd] : la vitesse lue sur la prise (m/s), null si inconnue. [itineraire], [marge] et
     * [routes] : ceux de [CalageRoute.cale]. Rend la position à montrer, avec sa [Calage.sorte].
     */
    fun recoit(
        r: Releve, vitesseObd: Double? = null, itineraire: List<PointGeo>? = null, marge: Double = CalageRoute.TROP_LOIN_M,
        routes: List<RouteProche> = emptyList(),
    ): Calage {
        val v = vitesseObd ?: r.vitesse
        val ref = reference
        val vu = montre
        if (ref == null || vu == null || r.instant - ref.instant > PERTE_MS) return repart(r, v, itineraire, marge, routes)

        val demiTour = !arret && ref.vitesse > V_REPART && v > V_REPART && r.instant - ref.instant <= DEMI_TOUR_MS &&
            ref.cap != null && r.cap != null && Geodesie.ecart(ref.cap, r.cap) > DEMI_TOUR
        if (demiTour || !plausible(ref, r, v)) {
            // Le GPS se recale (des relevés jetés, mais cohérents entre eux) : repris au bout de SUITE_N.
            val dernier = jetes.lastOrNull()
            if (dernier == null || !plausible(dernier, r, v)) jetes.clear()
            jetes += r.copy(vitesse = v)
            if (jetes.size < SUITE_N) return vu.copy(sorte = SorteGarde.JETEE)
            return repart(r, v, itineraire, marge, routes)
        }
        jetes.clear()

        if (arret) {
            rapides = if (v > V_REPART) rapides + 1 else 0
            if (rapides < (if (vitesseObd != null) 1 else 2)) return tiens(r, v)
            arret = false
            rapides = 0
        } else if (v <= V_ARRET) {
            arret = true
            rapides = 0
            lents.clear()
            // Arrêtée loin de la position montrée (rien de calé encore) : la brute, avec le cap montré.
            if (Geodesie.distance(vu.point, r.point) > max(TENUE_M, 3 * (r.precision ?: 0.0))) montre = vu.copy(point = r.point, ligne = null, route = null, cale = false)
            return tiens(r, v)
        }
        val c = CalageRoute.cale(r.copy(vitesse = v), itineraire, marge, routes, etat, enVoiture = true)
        etat = c.etat
        // Lente et sans route : le cap de la position montrée, pas celui du GPS.
        val pris = (if (!c.cale && v < CAP_FIABLE) c.copy(cap = vu.cap ?: c.cap) else c).copy(sorte = SorteGarde.PRISE)
        montre = pris
        reference = r.copy(vitesse = v)
        return pris
    }

    /** La position estimée dans un tunnel (sans GPS) : c'est elle que la voiture tient si elle s'arrête à la sortie. */
    fun estimee(c: Calage) {
        montre = c.copy(sorte = SorteGarde.PRISE)
        // Les sauts se mesurent toujours depuis le dernier vrai relevé (l'entrée du tunnel, avec le temps passé dedans) :
        // l'estime peut être en retard sur la voiture, le premier relevé de la sortie ne doit pas être jeté.
    }

    fun oublie() {
        montre = null; reference = null; etat = EtatCalage(); arret = false; rapides = 0; jetes.clear(); lents.clear()
    }

    /** Tout repris de [r] : le premier relevé, après une absence, ou quand le GPS s'est recalé. */
    private fun repart(r: Releve, v: Double, itineraire: List<PointGeo>?, marge: Double, routes: List<RouteProche>): Calage {
        jetes.clear(); lents.clear(); rapides = 0
        etat = EtatCalage()
        reference = r.copy(vitesse = v)
        arret = v <= V_ARRET
        val c = if (arret) Calage(r.point, null, null, false, etat, sorte = SorteGarde.TENUE)
        else CalageRoute.cale(r.copy(vitesse = v), itineraire, marge, routes, etat, enVoiture = true).let { k ->
            etat = k.etat
            (if (!k.cale && v < CAP_FIABLE) k.copy(cap = null) else k).copy(sorte = SorteGarde.PRISE)
        }
        montre = c
        return c
    }

    /** À l'arrêt : la position montrée, avancée le long de sa rue seulement au pas (bouchon). */
    private fun tiens(r: Releve, v: Double): Calage {
        val vu = montre!!
        reference = Releve(vu.point, vu.cap, v, r.precision, r.instant)
        val l = vu.ligne
        if (l != null && l.size >= 2) {
            lents += r.copy(vitesse = v)
            if (lents.size >= RAMPE_N) {
                val n = lents.size
                val moyen = PointGeo(lents.sumOf { it.point.lat } / n, lents.sumOf { it.point.lon } / n)
                val vMoy = lents.sumOf { it.vitesse } / n
                val seuil = max(RAMPE_M, r.precision ?: 0.0)
                lents.clear()
                val cu = Geodesie.cumuls(l)
                val ici = Geodesie.surLigne(vu.point, l)
                val la = Geodesie.surLigne(moyen, l)
                if (ici != null && la != null && vMoy >= V_RAMPE && la.distance <= CalageRoute.TROP_LOIN_M &&
                    abscisse(l, cu, la) - abscisse(l, cu, ici) > seuil) {
                    montre = vu.copy(point = la.point, cap = la.cap)
                    reference = reference!!.copy(point = la.point)
                }
            }
        }
        return montre!!.copy(sorte = SorteGarde.TENUE)
    }

    private fun abscisse(l: List<PointGeo>, cu: DoubleArray, s: SurLigne) = cu[s.segment - 1] + Geodesie.distance(l[s.segment - 1], s.point)

    /**
     * De [de] à [r], une voiture a-t-elle pu le faire ? Sa vitesse au plus : la plus grande des deux, celle du relevé
     * bornée par une accélération de voiture ([ACCEL]) ; plus la précision des deux relevés (15 m au moins chacun).
     */
    private fun plausible(de: Releve, r: Releve, v: Double): Boolean {
        val dt = max(0.0, (r.instant - de.instant) / 1000.0)
        val vMax = min(V_MAX, max(de.vitesse, min(v, de.vitesse + ACCEL * max(dt, 1.0))))
        val marge = max(PRECISION_MIN, de.precision ?: 0.0) + max(PRECISION_MIN, r.precision ?: 0.0)
        return Geodesie.distance(de.point, r.point) <= (vMax * 1.5 + 8.0) * max(dt, 1.0) + marge
    }

    companion object {
        /** Au plus 2 m/s (7 km/h) : arrêtée (le seuil du calage : en dessous, il n'y a plus de cap à croire). */
        const val V_ARRET = CalageRoute.VITESSE_MIN
        /** Au-dessus de 2,5 m/s (9 km/h) : repartie. */
        const val V_REPART = 2.5
        /** En dessous de 5 m/s, sans route, le cap du GPS n'est pas sûr. */
        const val CAP_FIABLE = 5.0
        const val V_MAX = 70.0
        const val ACCEL = 5.0
        const val PRECISION_MIN = 15.0
        const val DEMI_TOUR = 120.0
        const val DEMI_TOUR_MS = 3_000L
        const val PERTE_MS = 20_000L
        const val SUITE_N = 5
        const val TENUE_M = 50.0
        const val RAMPE_N = 5
        const val RAMPE_M = 10.0
        const val V_RAMPE = 1.0
    }
}
