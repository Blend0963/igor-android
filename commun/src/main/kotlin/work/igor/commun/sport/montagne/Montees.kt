package work.igor.commun.sport.montagne

import kotlin.math.abs
import kotlin.math.roundToInt

/** Une montée d'un parcours : de [de] à [a] (parts de sa longueur), [metres] gagnés, sa pente moyenne. */
data class Montee(val de: Float, val a: Float, val metres: Int, val pentePct: Int)

/** Ce que le profil d'un parcours dit de ses pentes (croquis 213) : des altitudes à égale distance, un trou est sauté. */
object Montees {
    /** Une descente plus profonde termine la montée ; un gain plus petit n'en est pas une (m). */
    private const val CREUX_M = 45.0
    private const val GAIN_M = 90.0
    private const val AU_PLUS = 3

    fun de(profil: List<Double?>, km: Double): List<Montee> {
        val z = profil.withIndex().filter { it.value?.isFinite() == true }.map { it.index to it.value!! }
        if (z.size < 2 || km <= 0) return emptyList()
        val n = (profil.size - 1).toFloat(); val l = ArrayList<Montee>()
        var bas = z[0]; var haut = z[0]
        fun range() {
            val gain = haut.second - bas.second; val de = bas.first / n; val a = haut.first / n
            if (gain > GAIN_M && a > de) l += Montee(de, a, gain.roundToInt(), (gain / ((a - de) * km * 1000) * 100).roundToInt())
        }
        for (p in z) {
            if (p.second < bas.second) { if (haut.second - bas.second > GAIN_M) range(); bas = p; haut = p }
            if (p.second > haut.second) haut = p
            else if (haut.second - p.second > CREUX_M) { range(); bas = p; haut = p }
        }
        range()
        return l.sortedByDescending { it.metres }.take(AU_PLUS).sortedBy { it.de }
    }

    /** La pente la plus raide, montée ou descente, sur cent mètres au moins ; null : le profil ne la dit pas. */
    fun plusRaidePct(profil: List<Double?>, km: Double): Int? {
        if (profil.size < 2 || km <= 0) return null
        val pas = km * 1000 / (profil.size - 1); val n = (100 / pas).roundToInt().coerceIn(1, profil.size - 1)
        return (0 until profil.size - n).mapNotNull { i -> val a = profil[i]; val b = profil[i + n]; if (a == null || b == null) null else abs(b - a) / (n * pas) * 100 }.maxOrNull()?.roundToInt()
    }
}
