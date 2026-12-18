package work.igor.commun.guidage

/**
 * Le guidage en voiture quand le téléphone quitte la voiture (croquis 144, n° 3 et 4, validés le 18 décembre 2026).
 *
 * - Vu dans la voiture pendant ce guidage, puis hors de la voiture depuis [delaiMs] en allant au pas (moins de
 *   [VITESSE_PIETON] m/s) : PAUSE (le moteur coupe son GPS, se tait et n'envoie plus rien ; la destination reste).
 * - En pause, de retour dans la voiture : REPRISE (le moteur recalcule d'où l'on est et rouvre la carte).
 * - En pause depuis plus de [abandonMs] : ABANDON (le guidage s'arrête : on ne repart pas le lendemain vers hier).
 * - Un guidage jamais vu dans la voiture (sans autoradio) n'est jamais mis en pause ; un Bluetooth qui saute en roulant
 *   non plus. Pur : les heures sont celles données.
 */
class HorsVoiture(private val delaiMs: Long = DELAI_MS, private val abandonMs: Long = ABANDON_MS) {
    enum class Suite { RIEN, PAUSE, REPRISE, ABANDON }

    var enPause = false
        private set
    private var vuEnVoiture = false
    private var dehorsDepuis: Long? = null
    private var pauseDepuis = 0L

    fun tic(t: Long, guidageVoiture: Boolean, enVoiture: Boolean, vitesseMs: Double?): Suite {
        if (!guidageVoiture) { oublie(); return Suite.RIEN }
        if (enPause) {
            if (enVoiture) { enPause = false; dehorsDepuis = null; return Suite.REPRISE }
            if (t - pauseDepuis >= abandonMs || t < pauseDepuis) { oublie(); return Suite.ABANDON }
            return Suite.RIEN
        }
        if (enVoiture) { vuEnVoiture = true; dehorsDepuis = null; return Suite.RIEN }
        if (!vuEnVoiture) return Suite.RIEN
        if ((vitesseMs ?: 0.0) >= VITESSE_PIETON) { dehorsDepuis = null; return Suite.RIEN }
        val d = dehorsDepuis ?: t.also { dehorsDepuis = it }
        if (t - d >= delaiMs) { enPause = true; pauseDepuis = t; dehorsDepuis = null; return Suite.PAUSE }
        return Suite.RIEN
    }

    private fun oublie() { enPause = false; vuEnVoiture = false; dehorsDepuis = null }

    companion object {
        const val DELAI_MS = 2 * 60_000L
        const val ABANDON_MS = 12 * 3_600_000L
        /** Au-dessus (≈ 14 km/h), on roule encore : pas de pause. */
        const val VITESSE_PIETON = 4.0
    }
}
