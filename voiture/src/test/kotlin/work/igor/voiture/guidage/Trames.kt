package work.igor.voiture.guidage

import work.igor.commun.guidage.DestinationTrame
import work.igor.commun.guidage.MeteoArriveeTrame
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.ResteTrame
import work.igor.commun.guidage.TrameGuidage
import work.igor.commun.guidage.VirageTrame
import java.time.ZoneOffset

/** Des trames inventées pour les essais (lieux neutres). */
internal object Trames {
    val UTC: ZoneOffset = ZoneOffset.UTC
    /** 18:27 UTC, le 1er janvier 1970. */
    const val A_18H27 = 18 * 3_600_000L + 27 * 60_000L
    val MAISON = DestinationTrame("Maison", 48.9, 2.3)

    fun battement(seq: Long) = TrameGuidage(seq = seq, a = 1_000, guide = false)

    fun guidee(
        seq: Long, m: Int = 300, resteM: Int = 14_200, devant: List<PointDevant> = emptyList(), virage: VirageTrame? = VirageTrame("arrow-right-top", m, "Tournez à droite", puis = "puis tournez à gauche", puisM = 150),
        destination: DestinationTrame? = MAISON,
    ) = TrameGuidage(seq = seq, a = 1_000, guide = true, destination = destination, virage = virage,
        reste = ResteTrame(resteM, 1320, A_18H27, bouchonsMin = 6), devant = devant, meteoArrivee = MeteoArriveeTrame(7, "Pluie", "rainy"))
}
