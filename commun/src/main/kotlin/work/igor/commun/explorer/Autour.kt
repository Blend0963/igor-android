package work.igor.commun.explorer

import kotlin.math.abs

/** Un lieu vu d'ici : sa distance, son cap, son écart à la direction regardée (-180 à gauche … 180 à droite). */
data class LieuVu(val lieu: Lieu, val distanceM: Double, val cap: Double, val ecart: Double)

/**
 * « Autour de moi » (gps-around-*.js) : les lieux proches (900 m, places/near), orientés par la boussole du téléphone.
 * Ce qui est devant (dans le champ) d'abord, puis le reste, chacun avec sa direction.
 */
object Autour {
    const val RAYON_M = 900
    const val NOMBRE = 150
    /** Le champ « devant vous » : ±35° (comme « devant » chez Igor). */
    const val DEMI_CHAMP = 35.0

    fun vus(lieux: List<Lieu>, ici: PointGeo, regard: Double?): List<LieuVu> = lieux.filter { it.nom.isNotBlank() }.map {
        val cap = Distance.cap(ici, it.position)
        LieuVu(it, Distance.metres(ici, it.position), cap, if (regard == null) 0.0 else Distance.ecart(cap, regard))
    }.sortedWith(compareBy({ regard != null && abs(it.ecart) > DEMI_CHAMP }, { it.distanceM }))

    /** « N », « NE »… (la bande de boussole). */
    fun cardinal(cap: Double): String = listOf("N", "NE", "E", "SE", "S", "SO", "O", "NO")[(((cap % 360) + 360) % 360 / 45 + 0.5).toInt() % 8]

    /** « devant », « à droite »… d'après l'écart. */
    fun direction(ecart: Double): String = when {
        abs(ecart) <= DEMI_CHAMP -> "devant"
        abs(ecart) >= 145 -> "derrière"
        ecart > 0 -> "à droite"
        else -> "à gauche"
    }
}
