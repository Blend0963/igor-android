package work.igor.commun.montre

import work.igor.connect.contrat.Flux

/**
 * Les cinq zones de pouls d'une personne, d'après son pouls maximum [max] : 1 repos (< 60 %), 2 léger (60–70 %),
 * 3 modéré (70–80 %), 4 intense (80–90 %), 5 max (≥ 90 %). Un repère d'entraînement, jamais un diagnostic.
 */
data class Zones(val max: Int) {
    fun zone(bpm: Int): Int {
        val p = bpm * 100 / max.coerceAtLeast(1)
        return when {
            p < 60 -> 1
            p < 70 -> 2
            p < 80 -> 3
            p < 90 -> 4
            else -> 5
        }
    }

    /**
     * Les secondes passées dans chaque zone (indices 0 à 4) : chaque intervalle entre deux mesures compte pour la zone
     * de la première ; un intervalle de plus de [PAUSE_S] secondes (montre en pause) ne compte pas.
     */
    fun tempsParZone(flux: Flux): IntArray {
        val out = IntArray(5)
        if (flux.bpm.size != flux.t.size) return out
        for (i in 0 until flux.t.size - 1) {
            val b = flux.bpm[i] ?: continue
            val dt = flux.t[i + 1] - flux.t[i]
            if (dt in 1..PAUSE_S) out[zone(b) - 1] += dt
        }
        return out
    }

    companion object {
        const val MAX_DEFAUT = 190
        const val PAUSE_S = 30
        val NOMS = listOf("repos", "léger", "modéré", "intense", "max")

        /** Le réglage s'il est plausible, sinon le plus haut pouls des 90 derniers jours, sinon [MAX_DEFAUT]. */
        fun de(reglage: Int?, plusHaut90j: Int?): Zones = Zones(
            reglage?.takeIf { it in 100..240 } ?: plusHaut90j?.takeIf { it in 100..240 } ?: MAX_DEFAUT,
        )
    }
}
