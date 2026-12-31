package work.igor.telephone.voiture

import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.commun.meteo.MeteoComplete
import work.igor.telephone.meteo.Ciel
import work.igor.voiture.PositionVoiture
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * La météo du bandeau, là où la voiture se trouve vraiment (31 décembre 2026) : l'autoradio la demande lui-même avec sa
 * position, sans passer par celle que le serveur connaît (parfois ancienne, ou la maison). Relue toutes les [TOUS_LES_MS],
 * et dès [DEPLACE_M] parcourus ; un échec se retente après [ENTRE_DEUX_MS]. Pur : l'appel est fait par [Autoradio].
 */
internal class MeteoDirecte {
    private var lue: MeteoComplete? = null
    private var lueA = 0L
    private var lueOu: PointGeo? = null
    private var demandeeA: Long? = null
    private var demandeeOu: PointGeo? = null
    private var ici: PointGeo? = null
    private var iciA = 0L
    private var enCours = false
    private var echouee = false
    private var refus = false

    /** L'endroit où demander la météo maintenant ; null : rien à demander. */
    @Synchronized fun aDemander(p: PositionVoiture?, maintenant: Long): PointGeo? {
        if (p != null && maintenant - p.a <= POSITION_MAX_MS) { ici = PointGeo(p.lat, p.lon); iciA = p.a }
        val ou = ici?.takeIf { suitLaVoiture(maintenant) } ?: return null
        if (enCours) return null
        val avant = demandeeA
        if (avant != null) {
            val depuis = maintenant - avant
            val loin = demandeeOu?.let { Geodesie.distance(it, ou) >= DEPLACE_M } ?: true
            // Une horloge remise à l'heure en arrière (depuis < 0) ne bloque pas la suite.
            if (depuis in 0 until ENTRE_DEUX_MS || (depuis in 0 until TOUS_LES_MS && !loin && !echouee)) return null
        }
        demandeeA = maintenant; demandeeOu = ou; enCours = true
        return ou
    }

    @Synchronized fun recue(m: MeteoComplete, maintenant: Long) { lue = m; lueA = maintenant; lueOu = demandeeOu; enCours = false; echouee = false }
    @Synchronized fun echec() { enCours = false; echouee = true }
    /** Le site n'offre pas cette météo à l'autoradio (trop ancien, droit manquant) : celle du carnet sert. */
    @Synchronized fun refusee() { enCours = false; refus = true }
    /** L'autoradio a changé de site. */
    @Synchronized fun oublie() { lue = null; lueOu = null; demandeeA = null; demandeeOu = null; enCours = false; echouee = false; refus = false }

    /** La position est connue : seule la météo de cet endroit peut se montrer. */
    @Synchronized fun suitLaVoiture(maintenant: Long): Boolean = !refus && ici != null && maintenant - iciA <= POSITION_MAX_MS

    /** « 12 °C · couvert · pluie vers 15 h » ; null : rien de sûr à montrer. */
    @Synchronized fun texte(maintenant: Long, zone: ZoneId = ZoneId.systemDefault()): String? {
        val m = lue ?: return null
        if (maintenant - lueA !in -ENTRE_DEUX_MS..MONTREE_MS) return null
        val ou = lueOu; val la = ici
        if (ou != null && la != null && Geodesie.distance(ou, la) > LOIN_M) return null
        val present = listOfNotNull(m.maintenant.temp?.let { "${it.roundToInt()} °C" }, Ciel.texte(m.maintenant.code, m.maintenant.jour)?.lowercase())
        if (present.isEmpty()) return null
        return (present + listOfNotNull(bientot(m, maintenant, zone))).joinToString(" · ")
    }

    /** Pluie, neige ou orage probables dans les deux heures ; null s'il en tombe déjà. */
    private fun bientot(m: MeteoComplete, maintenant: Long, zone: ZoneId): String? {
        fun tombe(code: Int?) = Ciel.pluvieux(code) || Ciel.neigeux(code)
        if (tombe(m.maintenant.code)) return null
        val h = m.heures.firstOrNull { it.t > maintenant && it.t - maintenant <= BIENTOT_MS && tombe(it.code) && (it.pluieProba ?: 0) >= 50 } ?: return null
        val quoi = when { Ciel.neigeux(h.code) -> "neige"; (h.code ?: 0) >= 95 -> "orage"; else -> "pluie" }
        return "$quoi vers ${Instant.ofEpochMilli(h.t).atZone(zone).hour} h"
    }

    companion object {
        const val TOUS_LES_MS = 5 * 60_000L
        const val ENTRE_DEUX_MS = 60_000L
        const val DEPLACE_M = 2_000.0
        /** Au-delà, la météo lue n'est plus celle d'ici. */
        const val LOIN_M = 15_000.0
        const val MONTREE_MS = 20 * 60_000L
        /** Voiture arrêtée sous un toit : sa dernière position vaut encore. */
        const val POSITION_MAX_MS = 30 * 60_000L
        const val BIENTOT_MS = 2 * 60 * 60_000L
    }
}
