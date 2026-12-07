package work.igor.commun.montre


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

    companion object {
        const val MAX_DEFAUT = 190
        val NOMS = listOf("repos", "léger", "modéré", "intense", "max")

        /** Le réglage s'il est plausible, sinon le plus haut pouls des 90 derniers jours, sinon [MAX_DEFAUT]. */
        fun de(reglage: Int?, plusHaut90j: Int?): Zones = Zones(
            reglage?.takeIf { it in 100..240 } ?: plusHaut90j?.takeIf { it in 100..240 } ?: MAX_DEFAUT,
        )
    }
}
