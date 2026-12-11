package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Calage
import work.igor.commun.explorer.guidage.CalageRoute
import work.igor.commun.explorer.guidage.EtatCalage
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.commun.explorer.guidage.Releve
import work.igor.commun.explorer.guidage.RouteProche
import work.igor.explorer.ecrans.carte.Carte
import work.igor.explorer.ecrans.carte.PositionCarte

/**
 * Le calage sur la route, relevé après relevé (CalageRoute) : les routes autour sont lues dans la carte
 * ([Carte.routesAutour], [LECTURE_M] autour, relues après [RELIRE_M] de route), la position calée va au repère
 * ([Carte.positionCalee]) ; sans calage, le repère reprend la position brute (dit une fois).
 */
class Caleur(private val carte: Carte) {
    private var etat = EtatCalage()
    private var routes: List<RouteProche> = emptyList()
    private var lues: PointGeo? = null
    private var enLecture = false
    private var calee = false

    fun cale(p: PositionCarte, vitesse: Double, itineraire: List<PointGeo>?, marge: Double, enVoiture: Boolean, portee: CoroutineScope): Calage {
        if (enVoiture && vitesse > CalageRoute.VITESSE_MIN && !enLecture && lues.let { it == null || Geodesie.distance(it, p.point) > RELIRE_M }) {
            enLecture = true
            val ici = p.point
            portee.launch {
                try { routes = carte.routesAutour(ici, LECTURE_M); lues = ici } finally { enLecture = false }
            }
        }
        val c = CalageRoute.cale(Releve(p.point, p.cap, vitesse, p.precision, p.instant), itineraire, marge, routes, etat, enVoiture)
        etat = c.etat
        if (c.cale) carte.positionCalee(PositionCarte(c.point, c.cap, vitesse, p.precision, p.instant, c.ligne))
        else if (calee) carte.positionCalee(null)
        calee = c.cale
        return c
    }

    companion object {
        /** Assez large pour garder 40 m de candidates autour de la voiture jusqu'à la lecture suivante. */
        const val LECTURE_M = 90
        const val RELIRE_M = 30.0
    }
}
