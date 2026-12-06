package work.igor.commun.explorer.guidage

/**
 * Quand relire la météo du trajet en guidage (croquis 79) : au départ, à chaque nouvel itinéraire (les anciennes zones,
 * mesurées le long de l'ancien tracé, ne valent plus), puis toutes les 15 min ou tous les 20 km parcourus. Bornée :
 * jamais deux lectures à moins d'une minute, et 12 par heure au plus (une lecture = un appel à route_weather).
 */
class RelectureMeteo(
    private val periodeMs: Long = 15 * 60_000L,
    private val distanceM: Double = 20_000.0,
    private val ecartMinMs: Long = 60_000L,
    private val plafondHeure: Int = PLAFOND_HEURE,
) {
    private var luA: Long? = null
    private var luAuM = 0.0
    private var aRelire = true
    private val appels = ArrayDeque<Long>()

    /** Un nouvel itinéraire (départ ou recalcul) : à relire dès que possible. */
    fun nouveauParcours() { aRelire = true }

    /** La lecture a échoué : à refaire (au plus tôt une minute après). */
    fun echec() { aRelire = true }

    /** Faut-il lire maintenant, à [aM] mètres du départ du parcours ? Oui : la lecture est comptée. */
    fun doitLire(maintenant: Long, aM: Double): Boolean {
        while (appels.isNotEmpty() && maintenant - appels.first() >= HEURE_MS) appels.removeFirst()
        val du = luA
        val besoin = aRelire || du == null || maintenant - du >= periodeMs || aM - luAuM >= distanceM
        if (!besoin) return false
        if (du != null && maintenant - du < ecartMinMs) return false
        if (appels.size >= plafondHeure) return false
        luA = maintenant; luAuM = aM; aRelire = false
        appels.addLast(maintenant)
        return true
    }

    companion object {
        const val PLAFOND_HEURE = 12
        private const val HEURE_MS = 3_600_000L
    }
}
