package work.igor.commun.explorer.guidage

import kotlin.math.abs
import kotlin.math.exp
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
 * Le décompte entre deux positions du GPS : la dernière distance connue avance à la vitesse de la voiture, et ce qui est
 * montré la suit comme une voiture suit la route : sans arrêt, sans saut, sans changement brusque d'allure.
 *
 * - L'allure vient de la vitesse : celle du compteur dès qu'elle est connue ([allure], plusieurs fois par seconde), sinon
 *   celle donnée avec la position (le GPS), sinon celle lue sur les deux dernières distances.
 * - Un écart avec la distance reçue se rattrape en roulant un peu plus vite ou un peu moins vite ([ECART_ALLURE], sauf grand écart),
 *   et l'allure elle-même ne change qu'en douceur ([DOUCEUR_S]). Ce qui est montré ne remonte pas.
 * - Arrêtée (sous [VITESSE_MIN]), ou sans position depuis [VIEUX_MS], le décompte se fige.
 * - Un grand écart ([GRAND_ECART_M]), une distance qui remonte franchement (demi-tour, nouvel itinéraire), une nouvelle
 *   manœuvre : la distance reçue, telle quelle.
 * - Sans vitesse, au freinage, on prolonge la décélération, et sans nouvelle distance le décompte s'arrête après un
 *   intervalle et quart (une voiture arrêtée renvoie la même trame : rien n'arrive).
 * - Une distance illisible (NaN, infinie) est ignorée ; une vitesse illisible vaut inconnue, et elle est bornée.
 *
 * Sans Android ni horloge propre : les instants sont donnés (des millisecondes d'une horloge qui ne recule pas).
 */
class Decompte {
    private var cle: String? = null
    /** La dernière distance reçue (m) et son instant. */
    private var recue = Double.NaN
    private var recuA = 0L
    /** Jusqu'à quand cette position vaut pour avancer (ms après elle). */
    private var horizonMs = VIEUX_MS
    /** La vitesse de la voiture (m/s, 0 à l'arrêt), et celle du compteur (null : inconnue). */
    private var vitesse = 0.0
    private var compteur: Double? = null
    /** Sans vitesse donnée : la dernière vitesse lue sur deux distances, ou NaN. */
    private var lue = Double.NaN
    /** À l'instant [a] : où est la voiture (la distance reçue, avancée), ce qui est montré, et l'allure à laquelle il descend. */
    private var a = 0L
    private var vraie = Double.NaN
    private var montree = Double.NaN
    private var allureMontree = 0.0

    /** La vitesse du compteur (m/s), dès qu'elle change ; null : inconnue, celle des positions reprend. */
    fun allure(vitesse: Double?, instant: Long) {
        if (suit) avance(instant)
        compteur = lisible(vitesse)
        compteur?.let { this.vitesse = roulante(it) }
    }

    /**
     * Une position : [metres] jusqu'à la manœuvre [cle] (négatifs une fois passée), à [vitesse] m/s (null : inconnue),
     * à l'[instant] donné.
     */
    fun releve(cle: String, metres: Double, vitesse: Double?, instant: Long) {
        if (metres.isNaN() || metres.isInfinite()) return
        val meme = cle == this.cle && suit
        if (meme) avance(instant)
        val dt = instant - recuA
        var horizon = VIEUX_MS
        val donnee = compteur ?: lisible(vitesse)
        val v = when {
            donnee != null -> { lue = Double.NaN; donnee }
            // Une nouvelle manœuvre ne change pas l'allure de la voiture.
            !meme -> this.vitesse
            dt <= 0 -> { horizon = horizonMs; this.vitesse }
            else -> {
                // La vitesse lue sur deux distances (bornée : un saut du GPS n'est pas une vitesse). Si elle baisse,
                // la voiture freine : on prolonge la baisse plutôt que la moyenne, pour ne pas prendre d'avance.
                val l = ((recue - metres) / (dt / 1000.0)).coerceIn(0.0, VITESSE_MAX)
                val prolongee = if (!lue.isNaN() && l < lue) max(0.0, 2 * l - lue) else l
                lue = l
                horizon = min(VIEUX_MS, dt + dt / 4)
                prolongee
            }
        }
        val saute = !meme || abs(montree - metres) > GRAND_ECART_M || metres > montree + max(REMONTE_M, REMONTE_S * v)
        this.cle = cle
        recue = metres; recuA = instant; horizonMs = horizon
        vraie = metres; this.vitesse = roulante(v)
        if (saute) { montree = metres; allureMontree = this.vitesse; a = instant }
    }

    /** La distance à montrer à l'[instant] donné (m), jamais sous 0 ; NaN tant qu'aucune position n'est connue. */
    fun affichee(instant: Long): Double = prolongee(instant).let { if (it.isNaN()) it else it.coerceAtLeast(0.0) }

    /** La même, qui continue sous zéro une fois la manœuvre passée : un dessin finit son virage au lieu de s'arrêter dedans. */
    fun prolongee(instant: Long): Double { if (suit) avance(instant); return montree }

    /** Vrai dès qu'une position a été donnée. */
    val suit: Boolean get() = !montree.isNaN()

    /** Vrai quand rien ne bougera avant la prochaine position : arrêtée et recalée, ou position trop vieille. */
    fun fige(instant: Long): Boolean {
        if (!suit) return true
        avance(instant)
        return (vitesse <= 0.0 || a - recuA >= horizonMs) && montree - vraie < RECALEE_M
    }

    /** Fait rouler la voiture et ce qui est montré jusqu'à [instant], par petits pas : le même chemin quel que soit le rythme des lectures. */
    private fun avance(instant: Long) {
        // Loin après la dernière position, plus rien ne bouge : inutile d'y aller pas à pas.
        val fin = min(instant, recuA + horizonMs + REPOS_MS)
        while (a < fin) {
            val ms = min(PAS_MS, fin - a)
            pas(ms / 1000.0, if (a - recuA < horizonMs) vitesse * min(ms, recuA + horizonMs - a) / ms else 0.0)
            a += ms
        }
        a = max(a, instant)
    }

    private fun pas(s: Double, v: Double) {
        val ecart = montree - vraie
        vraie -= v * s
        // À l'arrêt, ce qui manque se finit doucement ; ce qui est en avance attend.
        if (v <= 0.0 && ecart <= 0.0) { allureMontree = 0.0; return }
        val voulue = if (v <= 0.0) ecart / ARRET_S else {
            // Un petit écart se rattrape sans que l'œil le voie ; un grand, plus franchement.
            val part = ECART_ALLURE + ECART_ALLURE * 2 * ((abs(ecart) - PETIT_M) / GRAND_M).coerceIn(0.0, 1.0)
            (v + ecart / RATTRAPE_S).coerceIn(v * (1 - part), v * (1 + part))
        }
        allureMontree += (voulue - allureMontree) * (1 - exp(-s / DOUCEUR_S))
        montree -= allureMontree * s
        if (v <= 0.0 && montree < vraie) montree = vraie
    }

    private fun lisible(v: Double?): Double? = v?.takeIf { !it.isNaN() }?.coerceIn(0.0, VITESSE_MAX)
    private fun roulante(v: Double) = if (v < VITESSE_MIN) 0.0 else v

    companion object {
        /** Sans position depuis plus longtemps, le décompte se fige (tunnel, GPS perdu). */
        const val VIEUX_MS = 3_000L
        /** Au-delà, ce n'est plus un écart à lisser : la valeur reçue est prise telle quelle. */
        const val GRAND_ECART_M = 50.0
        /** En dessous (m/s), la voiture est arrêtée : le bruit du GPS ne fait pas décompter. */
        const val VITESSE_MIN = 0.5
        /** Au-dessus (m/s, 252 km/h), ce n'est pas une vitesse de voiture. */
        const val VITESSE_MAX = 70.0
        /** Une distance plus haute que ce qui est montré de plus que cela (m, ou s de route) est prise telle quelle. */
        const val REMONTE_M = 25.0
        const val REMONTE_S = 2.0
        /** Pour rattraper un écart, l'allure montrée s'éloigne de la vraie de cette part (le triple pour un écart de 25 m). */
        const val ECART_ALLURE = 0.2
        private const val PETIT_M = 5.0
        private const val GRAND_M = 20.0
        /** Un écart se rattrape en roulant en ce temps environ ; à l'arrêt, en celui-là. */
        const val RATTRAPE_S = 2.0
        const val ARRET_S = 0.4
        /** L'allure montrée passe d'une vitesse à l'autre en ce temps environ. */
        const val DOUCEUR_S = 0.3
        /** À l'arrêt, un écart plus petit que cela (m) n'est plus à rattraper. */
        const val RECALEE_M = 0.05
        private const val PAS_MS = 10L
        private const val REPOS_MS = 5_000L
    }
}
