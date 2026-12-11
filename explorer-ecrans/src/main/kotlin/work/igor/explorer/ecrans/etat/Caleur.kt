package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Calage
import work.igor.commun.explorer.guidage.CalageRoute
import work.igor.commun.explorer.guidage.EtatCalage
import work.igor.commun.explorer.guidage.GardeVoiture
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.commun.explorer.guidage.Releve
import work.igor.commun.explorer.guidage.RouteProche
import work.igor.commun.explorer.guidage.SorteGarde
import work.igor.explorer.ecrans.carte.Carte
import work.igor.explorer.ecrans.carte.PositionCarte

/**
 * Le calage sur la route, relevé après relevé (CalageRoute) : les routes autour sont lues dans la carte
 * ([Carte.routesAutour], [LECTURE_M] autour, relues après [RELIRE_M] de route), la position calée va au repère
 * ([Carte.positionCalee]) ; sans calage, le repère reprend la position brute (dit une fois). En voiture, la garde
 * ([GardeVoiture]) passe d'abord : arrêtée, la voiture ne se téléporte pas, ne fait pas demi-tour, ne change pas de rue.
 */
class Caleur(private val carte: Carte) {
    private var etat = EtatCalage()
    private var routes: List<RouteProche> = emptyList()
    private var lues: PointGeo? = null
    private var enLecture = false
    private var calee = false
    /** En voiture, la garde (GardeVoiture) : à l'arrêt la flèche est tenue, un relevé impossible est jeté. */
    private val garde = GardeVoiture()
    private var envoyeA = Long.MIN_VALUE

    /**
     * [vitesseObd] : la vitesse lue sur la prise (m/s) si elle est connue, plus sûre que celle du GPS pour dire l'arrêt.
     * En voiture, le repère reçoit toujours la position gardée (jamais la brute, qui ne passe pas la garde) ; à pied
     * et à vélo, rien ne change : la position brute.
     */
    fun cale(
        p: PositionCarte, vitesse: Double, itineraire: List<PointGeo>?, marge: Double, enVoiture: Boolean, portee: CoroutineScope,
        vitesseObd: Double? = null,
    ): Calage {
        val v = vitesseObd ?: vitesse
        if (enVoiture && v > CalageRoute.VITESSE_MIN && !enLecture && lues.let { it == null || Geodesie.distance(it, p.point) > RELIRE_M }) {
            enLecture = true
            val ici = p.point
            portee.launch {
                try { routes = carte.routesAutour(ici, LECTURE_M); lues = ici } finally { enLecture = false }
            }
        }
        val r = Releve(p.point, p.cap, vitesse, p.precision, p.instant)
        if (!enVoiture) {
            garde.oublie()
            val c = CalageRoute.cale(r, itineraire, marge, routes, etat, false)
            etat = c.etat
            if (calee) carte.positionCalee(null)
            calee = false
            return c
        }
        val c = garde.recoit(r, vitesseObd, itineraire, marge, routes)
        // Tenue, la flèche ne prolonge rien (vitesse nulle). Jetée, la position montrée est seulement rafraîchie
        // (le repère reprendrait la brute après 3 s sans position calée), sans l'avancer.
        val tenue = c.sorte != SorteGarde.PRISE
        if (c.sorte != SorteGarde.JETEE || p.instant - envoyeA >= RAFRAICHIR_MS) {
            carte.positionCalee(PositionCarte(c.point, c.cap, if (tenue) 0.0 else v, p.precision, p.instant, c.ligne))
            envoyeA = p.instant
        }
        calee = true
        return c
    }

    /** La position estimée dans un tunnel (sans GPS) : la garde la tient si la voiture s'arrête à la sortie. */
    fun estimee(p: PositionCarte) {
        garde.estimee(Calage(p.point, p.cap, CalageRoute.ITINERAIRE, true, EtatCalage(), p.ligne))
        envoyeA = p.instant
    }

    companion object {
        /** Assez large pour garder 40 m de candidates autour de la voiture jusqu'à la lecture suivante. */
        const val LECTURE_M = 90
        const val RELIRE_M = 30.0
        /** Des relevés jetés de suite : la position montrée est redonnée au repère toutes les 2 s. */
        const val RAFRAICHIR_MS = 2_000L
    }
}
