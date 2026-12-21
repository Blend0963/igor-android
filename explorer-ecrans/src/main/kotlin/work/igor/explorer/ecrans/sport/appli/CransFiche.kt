package work.igor.explorer.ecrans.sport.appli

import work.igor.commun.explorer.MargesCadre

/** Les crans du volet d'une séance (croquis 164, planche B), du plus bas au plus haut. */
enum class CranFiche { BARRE, BASSE, MOYENNE, HAUTE }

/** La règle des crans, sans Compose (CransFicheTest). Les hauteurs sont en dp, [disponible] au-dessus des onglets. */
object CransFiche {
    private const val BARRE_DP = 64f
    private const val BASSE_DP = 150f
    private const val PART_MOYENNE = 0.55f
    /** Ce qui reste de carte au-dessus de la fiche haute : la place de l'en-tête. */
    private const val EN_TETE_DP = 112f
    /** Au-delà de cette vitesse (dp/s) au lâcher, on va au cran suivant dans le sens du geste. */
    private const val ELAN = 400f

    /** La hauteur de chaque cran, dans l'ordre de [CranFiche] ; sur un écran bas ils se rejoignent sans se croiser. */
    fun hauteurs(disponible: Float): List<Float> {
        val haute = (disponible - EN_TETE_DP).coerceAtLeast(BARRE_DP)
        val basse = BASSE_DP.coerceAtMost(haute)
        return listOf(BARRE_DP, basse, (disponible * PART_MOYENNE).coerceIn(basse, haute), haute)
    }

    fun hauteur(cran: CranFiche, disponible: Float): Float = hauteurs(disponible)[cran.ordinal]

    /** Le cran où se poser quand le doigt lâche à [hauteur] avec [vitesse] (dp/s, positive vers le bas). */
    fun auLacher(hauteur: Float, vitesse: Float, hauteurs: List<Float>): CranFiche = when {
        vitesse < -ELAN -> CranFiche.entries.firstOrNull { hauteurs[it.ordinal] > hauteur + 0.5f } ?: CranFiche.HAUTE
        vitesse > ELAN -> CranFiche.entries.lastOrNull { hauteurs[it.ordinal] < hauteur - 0.5f } ?: CranFiche.BARRE
        else -> CranFiche.entries.minBy { kotlin.math.abs(hauteurs[it.ordinal] - hauteur) }
    }

    /** La place libre pour cadrer le tracé : au-dessus de la fiche ; sur un écran [large] elle est à côté de la carte. */
    fun marges(cran: CranFiche, disponible: Int, large: Boolean): MargesCadre =
        if (large) MargesCadre(120, 40, 48, 40) else MargesCadre(120, 32, hauteur(cran, disponible.toFloat()).toInt() + 24, 32)
}
