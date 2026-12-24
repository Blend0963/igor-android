package work.igor.commun.explorer.guidage

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * La distance de la manœuvre telle que le bandeau la montre en roulant (croquis 176) : sous le kilomètre, le mètre
 * entier, un par un (« 999 m », « 998 m » … « 1 m », « 0 m ») ; à partir du kilomètre, comme [Manoeuvres.metres]
 * (« 1 km », « 1,2 km », « 14 km »). Les annonces de la voix et les seuils gardent leurs distances arrondies.
 */
object DistanceFluide {
    /** Jamais vide : une distance illisible (NaN) s'écrit « 0 m ». */
    fun texte(m: Double): String {
        if (m.isNaN()) return "0 m"
        if (m >= 1000) return Manoeuvres.metres(m)
        return "${floor(m.coerceAtLeast(0.0)).toLong()} m"
    }

    /**
     * Le cran de [m] : un nombre qui ne change que quand [texte] change. L'écran le compare à chaque image, sans
     * fabriquer de chaîne tant que le mètre montré est le même.
     */
    fun cran(m: Double): Long = when {
        m.isNaN() || m <= 0 -> 0L
        m < 1000 -> floor(m).toLong()
        m < 10_000 -> 1_000_000L + (m / 100).roundToLong()
        else -> 2_000_000L + min(m / 1000, 1e9).roundToLong()
    }
}

/** Ce que le guidage sait de la distance de la manœuvre [cle] à une position : [metres], à [vitesse] m/s (null : inconnue). */
data class DistanceVive(val cle: String, val metres: Double, val vitesse: Double?)

/**
 * Le décompte entre deux positions du GPS : la dernière distance connue avance à la vitesse connue, pour que le
 * bandeau descende mètre par mètre au lieu de sauter à chaque position (une par seconde, au mieux).
 *
 * - Tant que la manœuvre est la même ([releve], même clé), ce qui est montré ne remonte pas et ne passe pas sous 0.
 * - Arrêtée (sous [VITESSE_MIN]), ou sans position depuis [VIEUX_MS], le décompte se fige.
 * - Une position qui dit un peu moins que ce qui est montré : l'écart est rattrapé en [RECALE_MS], sans saut ; un peu
 *   plus : on attend que la vraie distance repasse dessous.
 * - Un grand écart ([GRAND_ECART_M]), un nouvel itinéraire, une nouvelle manœuvre : la valeur du GPS, telle quelle.
 * - Un demi-tour, une erreur : deux positions de suite qui s'éloignent, et l'on suit la distance réelle, qui remonte,
 *   sans décompter à rebours ; le décompte reprend quand la voiture revient vers la manœuvre.
 * - Sans vitesse (l'autoradio ne reçoit que des distances), elle se lit sur les deux dernières distances ; au
 *   freinage on prolonge la décélération, et sans nouvelle distance le décompte s'arrête après un intervalle et quart
 *   (une voiture arrêtée renvoie la même trame : rien n'arrive).
 * - Une distance illisible (NaN, infinie) est ignorée ; une vitesse illisible vaut inconnue, et elle est bornée.
 *
 * [souple] (l'autoradio, dont les distances arrivent par le réseau, en retard un coup sur deux) : ce qui est montré ne
 * s'arrête jamais tant que la voiture roule. Un peu trop bas, il ralentit au lieu d'attendre ; une distance qui remonte un
 * peu n'est pas un demi-tour.
 *
 * Sans Android ni horloge propre : les instants sont donnés (des millisecondes d'une horloge qui ne recule pas).
 */
class Decompte(private val souple: Boolean = false) {
    private var cle: String? = null
    /** La dernière distance connue (m), la vitesse à laquelle on la fait avancer (m/s) et son instant. */
    private var metres = Double.NaN
    private var vitesse = 0.0
    private var recuA = 0L
    /** Jusqu'à quand cette position vaut pour avancer (ms après elle). */
    private var horizonMs = VIEUX_MS
    /** Ce qui était montré à l'instant de cette position : l'écart avec elle se résorbe ensuite. */
    private var montreAuReleve = Double.NaN
    /** Le plus bas déjà montré pour cette manœuvre : on ne remonte pas au-dessus. */
    private var plancher = Double.NaN
    /** Sans vitesse donnée : la dernière vitesse lue sur deux distances, ou NaN. */
    private var lue = Double.NaN
    /** Le nombre de positions de suite qui s'éloignent de la manœuvre. */
    private var eloigne = 0

    /**
     * Une position : [metres] jusqu'à la manœuvre [cle], à [vitesse] m/s (null : inconnue, elle se déduit alors des
     * distances reçues, comme sur l'autoradio), à l'[instant] donné.
     */
    fun releve(cle: String, metres: Double, vitesse: Double?, instant: Long) {
        if (metres.isNaN() || metres.isInfinite()) return
        // [souple] : négative une fois la manœuvre passée, pour le dessin ([prolongee]) ; le chiffre, lui, s'arrête à 0.
        val m = if (souple) metres else metres.coerceAtLeast(0.0)
        val meme = cle == this.cle && suit
        val montre = if (meme) suivie(instant) else Double.NaN
        val dt = instant - recuA
        val recule = !souple && meme && m > this.metres + RECUL_M
        eloigne = if (recule) eloigne + 1 else 0
        var horizon = VIEUX_MS
        val donnee = vitesse?.takeIf { !it.isNaN() }
        val v = when {
            donnee != null -> { lue = Double.NaN; donnee.coerceIn(0.0, VITESSE_MAX) }
            !meme -> { lue = Double.NaN; 0.0 }
            dt <= 0 -> { horizon = horizonMs; this.vitesse }
            else -> {
                // La vitesse lue sur deux distances (bornée : un saut du GPS n'est pas une vitesse). Si elle baisse,
                // la voiture freine : on prolonge la baisse plutôt que la moyenne, pour ne pas prendre d'avance.
                val l = ((this.metres - m) / (dt / 1000.0)).coerceIn(0.0, VITESSE_MAX)
                val prolongee = if (!lue.isNaN() && l < lue) max(0.0, 2 * l - lue) else l
                lue = l
                horizon = min(VIEUX_MS, dt + dt / 4)
                prolongee
            }
        }
        val saute = !meme || abs(montre - m) > GRAND_ECART_M || (eloigne >= 2 && m > montre + RECUL_M) ||
            // Une distance qui remonte franchement : la voiture s'éloigne, ou l'itinéraire a changé.
            (souple && m > montre + max(REMONTE_M, REMONTE_S * v))
        this.cle = cle
        this.metres = m
        // Une position qui s'éloigne ne fait pas décompter.
        this.vitesse = if (recule || v < VITESSE_MIN) 0.0 else v
        this.recuA = instant
        this.horizonMs = horizon
        this.montreAuReleve = if (saute) m else montre
        this.plancher = if (saute) m else montre
    }

    /** La distance à montrer à l'[instant] donné (m) ; NaN tant qu'aucune position n'est connue. */
    fun affichee(instant: Long): Double = suivie(instant).let { if (it.isNaN()) it else it.coerceAtLeast(0.0) }

    /** La même ; pour un décompte [souple], elle continue sous zéro une fois la manœuvre passée : un dessin finit son virage au lieu de s'arrêter dedans. */
    fun prolongee(instant: Long): Double = suivie(instant)

    private fun suivie(instant: Long): Double {
        if (!suit) return Double.NaN
        val ecoule = (instant - recuA).coerceAtLeast(0L)
        val vraie = metres - vitesse * min(ecoule, horizonMs) / 1000.0
        val ecart = montreAuReleve - metres
        val v = if (ecart >= 0) vraie + ecart * (1 - min(1.0, ecoule / RECALE_MS)) else min(montreAuReleve - (if (souple) RALENTI * (metres - vraie) else 0.0), vraie)
        plancher = min(plancher, if (souple) v else v.coerceAtLeast(0.0))
        return plancher
    }

    /** Vrai dès qu'une position a été donnée. */
    val suit: Boolean get() = !metres.isNaN()

    /** Vrai quand rien ne bougera avant la prochaine position : arrêtée et recalée, ou position trop vieille. */
    fun fige(instant: Long): Boolean {
        if (!suit) return true
        val dt = instant - recuA
        val avance = vitesse > 0.0 && dt < horizonMs
        val recale = montreAuReleve > metres && dt < RECALE_MS
        return !avance && !recale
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
        /** Au-dessus (m/s, 252 km/h), ce n'est pas une vitesse de voiture. */
        const val VITESSE_MAX = 70.0
        /** Une distance qui remonte de plus que cela (m) : la voiture s'éloigne de la manœuvre. */
        const val RECUL_M = 2.0
        /** [souple] : trop bas, il descend à cette part de la vitesse, le temps que la vraie distance le rejoigne. */
        const val RALENTI = 0.6
        /** [souple] : une distance plus haute que ce qui est montré de plus que cela (m, ou s de route) est prise telle quelle. */
        const val REMONTE_M = 25.0
        const val REMONTE_S = 2.0
    }
}
