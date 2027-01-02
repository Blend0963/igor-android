package work.igor.voiture.trajet

import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.voiture.PositionVoiture
import work.igor.voiture.SourceGps

/**
 * Ce que le GPS de la voiture a vu rouler depuis la dernière vitesse lue par l'adaptateur. Il comble ses silences : les
 * kilomètres d'une coupure, ceux d'avant sa connexion, et la preuve que la voiture roule encore.
 */
internal class RouleGps {
    private var avant: PositionVoiture? = null
    /** Les kilomètres depuis [prend], et l'heure où la voiture s'est mise à rouler. */
    var km = 0.0
        private set
    var debut: Long? = null
        private set
    /** La dernière position en roulant franchement : à pied ou à l'arrêt, le GPS ne prouve rien. */
    var rouleA: Long? = null
        private set
    /** Une position a été suivie depuis [prend] : zéro kilomètre veut alors dire « arrêtée », pas « inconnu ». */
    var suivi = false
        private set

    fun recoit(p: PositionVoiture) {
        // Le téléphone peut ne plus être dans la voiture.
        if (p.source != SourceGps.Usb && p.source != SourceGps.Autoradio || !p.lat.isFinite() || !p.lon.isFinite()) return
        val q = avant
        if (q != null && p.a <= q.a) { if (q.a - p.a > PERDU_MS) avant = p; return }
        avant = p
        // Un peu plus que la pause : le trajet qui se ferme doit encore trouver ses kilomètres.
        if (rouleA?.let { p.a - it > SuiviTrajet.PAUSE_MS + 60_000L } == true) { km = 0.0; debut = null; rouleA = null }
        if (q == null || p.a - q.a > PERDU_MS) return
        val m = Geodesie.distance(PointGeo(q.lat, q.lon), PointGeo(p.lat, p.lon))
        val pas = m / ((p.a - q.a) / 1000.0)
        if (pas > VITESSE_MAX) return
        suivi = true
        // Une position par seconde tremble de quelques mètres à l'arrêt : la vitesse du GPS fait foi quand il la dit.
        if ((p.vitesse ?: pas) < BOUGE) return
        km += m / 1000
        if (debut == null) debut = q.a
        if ((p.vitesse ?: pas) >= ROULE) rouleA = p.a
    }

    /** Les kilomètres depuis la dernière fois, repris de zéro. */
    fun prend(): Double = km.also { km = 0.0; debut = null; suivi = false }

    /** L'horloge de l'autoradio vient d'être remise à l'heure. */
    fun decale(ms: Long) { avant = null; debut = debut?.plus(ms); rouleA = rouleA?.plus(ms) }

    companion object {
        /** Un tunnel : au-delà, la ligne droite ne dit plus la route. */
        const val PERDU_MS = 3 * 60_000L
        private const val VITESSE_MAX = 70.0
        private const val BOUGE = 1.5
        const val ROULE = 4.0
    }
}
