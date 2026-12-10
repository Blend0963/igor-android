package work.igor.explorer.ecrans.carte

import work.igor.commun.explorer.PointGeo

/**
 * Le zoom de jonction (croquis 86 et 88) : la carte quitte le suivi de la voiture, se met à plat sur l'intersection,
 * tournée dans le sens d'arrivée ; la voiture avance dans le cadre. [zoom] ne fait que se resserrer pendant une même
 * jonction ([cle] : le point de la manœuvre, en mètres sur l'itinéraire) ; [depuis] : l'heure de la bascule (une
 * carte recréée au pli du Fold reprend le zoom sans animation s'il est déjà commencé).
 */
data class ZoomJonction(
    val cle: Double,
    val centre: PointGeo,
    /** Le cap d'arrivée (degrés, 0 : nord). */
    val cap: Double,
    val zoom: Double,
    val autoroute: Boolean,
    val depuis: Long,
    /** Prise à la suite d'une autre, sans revenir en 3D : le cadre glisse. */
    val enchainee: Boolean = false,
) {
    companion object {
        /** La bascule et le retour, en millisecondes (croquis 86). */
        const val ALLER_MS = 1_200L
        const val RETOUR_MS = 1_500L
        /** Le cadre qui glisse d'une jonction à la suivante, et le resserrement du zoom. */
        const val GLISSE_MS = 1_200L
        const val RESSERRE_MS = 600L

        /**
         * Les couches dont les épingles se cachent pendant le zoom : les lieux, pas les alertes de la route, les
         * radars, l'étape ou l'arrivée, ni la voiture. Les lieux du fond de carte (Mapbox) se cachent aussi.
         */
        val COUCHES_MASQUEES: Set<Couche> = setOf(
            Couche.SOUVENIRS, Couche.LIEUX, Couche.CATEGORIES, Couche.STATIONS, Couche.TRANSPORTS_ARRETS,
            Couche.LIEUX_IGOR, Couche.MAISON, Couche.LIEU_CHOISI,
        )
    }
}
