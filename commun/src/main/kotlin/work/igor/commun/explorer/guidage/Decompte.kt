package work.igor.commun.explorer.guidage

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min

/**
 * La distance de la manœuvre telle que le bandeau la montre en roulant (croquis 176) : sous le kilomètre, le mètre
 * entier, un par un (« 999 m », « 998 m » … « 1 m », « 0 m ») ; à partir du kilomètre, comme [Manoeuvres.metres]
 * (« 1 km », « 1,2 km », « 14 km »). Les annonces de la voix et les seuils gardent leurs distances arrondies.
 */
object DistanceFluide {
    fun texte(m: Double): String {
        if (m.isNaN()) return ""
        if (m >= 1000) return Manoeuvres.metres(m)
        return "${floor(m.coerceAtLeast(0.0)).toLong()} m"
    }
}

/** Ce que le guidage sait de la distance de la manœuvre [cle] à une position : [metres], à [vitesse] m/s (null : inconnue). */
data class DistanceVive(val cle: String, val metres: Double, val vitesse: Double?)

/**
 * Le décompte entre deux positions du GPS : la dernière distance connue avance à la vitesse connue, pour que le
 * bandeau descende mètre par mètre au lieu de sauter à chaque position (une par seconde, au mieux).
 *
 * - Tant que la manœuvre est la même ([releve], même clé), ce qui est montré ne remonte jamais et ne passe pas sous 0.
 * - Arrêtée (sous [VITESSE_MIN]), ou sans position depuis [VIEUX_MS], le décompte se fige.
 * - Une position qui dit un peu moins que ce qui est montré : l'écart est rattrapé en [RECALE_MS], sans saut ; un peu
 *   plus : on attend que la vraie distance repasse dessous.
 * - Un grand écart ([GRAND_ECART_M]), un nouvel itinéraire, une nouvelle manœuvre : la valeur du GPS, telle quelle.
 *
 * Sans Android ni horloge propre : les instants sont donnés (des millisecondes d'une horloge qui ne recule pas).
 */
class Decompte {
    private var cle: String? = null
    /** La dernière distance connue (m), sa vitesse (m/s) et son instant. */
    private var metres = Double.NaN
    private var vitesse = 0.0
    private var recuA = 0L
    /** Ce qui était montré à l'instant de cette position : l'écart avec elle se résorbe ensuite. */
    private var montreAuReleve = Double.NaN
    /** Le plus bas déjà montré pour cette manœuvre : on ne remonte pas au-dessus. */
    private var plancher = Double.NaN

    /**
     * Une position : [metres] jusqu'à la manœuvre [cle], à [vitesse] m/s (null : inconnue, elle se déduit alors des
     * distances reçues, comme sur l'autoradio), à l'[instant] donné.
     */
    fun releve(cle: String, metres: Double, vitesse: Double?, instant: Long) {
        val m = metres.coerceAtLeast(0.0)
        val meme = cle == this.cle && !this.metres.isNaN()
        val montre = if (meme) affichee(instant) else Double.NaN
        val v = when {
            vitesse != null -> vitesse
            !meme -> 0.0
            // La vitesse lue sur deux distances (bornée : un saut du GPS n'est pas une vitesse), lissée avec la précédente.
            instant > recuA -> ((this.metres - m) / ((instant - recuA) / 1000.0)).coerceIn(0.0, VITESSE_MAX).let { lue -> if (this.vitesse > 0) (lue + this.vitesse) / 2 else lue }
            else -> this.vitesse
        }
        val saute = !meme || abs(montre - m) > GRAND_ECART_M
        this.cle = cle
        this.metres = m
        this.vitesse = if (v < VITESSE_MIN) 0.0 else v
        this.recuA = instant
        this.montreAuReleve = if (saute) m else montre
        this.plancher = if (saute) m else montre
    }

    /** La distance à montrer à l'[instant] donné (m) ; NaN tant qu'aucune position n'est connue. */
    fun affichee(instant: Long): Double {
        if (metres.isNaN()) return Double.NaN
        val dt = (instant - recuA).coerceIn(0L, VIEUX_MS) / 1000.0
        val vraie = metres - vitesse * dt
        val ecart = montreAuReleve - metres
        val v = if (ecart >= 0) vraie + ecart * (1 - min(1.0, dt * 1000 / RECALE_MS)) else min(montreAuReleve, vraie)
        plancher = min(plancher, v.coerceAtLeast(0.0))
        return plancher
    }

    /** Vrai dès qu'une position a été donnée. */
    val suit: Boolean get() = !metres.isNaN()

    /** Vrai quand rien ne bougera avant la prochaine position : arrêtée et recalée, ou position trop vieille. */
    fun fige(instant: Long): Boolean {
        if (metres.isNaN()) return true
        val dt = instant - recuA
        return dt >= VIEUX_MS || (vitesse == 0.0 && (dt >= RECALE_MS || montreAuReleve <= metres))
    }

    companion object {
        /** Sans position depuis plus longtemps, le décompte se fige (tunnel, GPS perdu). */
        const val VIEUX_MS = 3_000L
        /** Un petit écart avec la position reçue est rattrapé en ce temps. */
        const val RECALE_MS = 1_000.0
        /** Au-delà, ce n'est plus un écart à lisser : la valeur reçue est prise telle quelle. */
        const val GRAND_ECART_M = 50.0
        /** En dessous (m/s), la voiture est arrêtée : le bruit du GPS ne fait pas décompter. */
        const val VITESSE_MIN = 0.5
        private const val VITESSE_MAX = 70.0
    }
}
