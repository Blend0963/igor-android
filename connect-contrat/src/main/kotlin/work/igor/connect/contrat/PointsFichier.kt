package work.igor.connect.contrat

import java.nio.ByteBuffer

/**
 * Les points d'un parcours, d'Igor vers Connect ([EnvoyerParcours]) : par point, 12 octets en gros-boutiste,
 * latitude × 1e7 (Int), longitude × 1e7 (Int), altitude en cm (Int, [SANS_ALTITUDE] = sans). 200 000 points pèsent
 * 2,4 Mo. La lecture refuse (null) une taille fausse, trop de points, ou une valeur hors bornes.
 */
object PointsFichier {
    const val OCTETS = 12
    const val SANS_ALTITUDE = Int.MIN_VALUE
    /** −500 m à 9 000 m, en cm. */
    private val ALTITUDES = -50_000..900_000

    fun ecris(lat: DoubleArray, lon: DoubleArray, ele: DoubleArray): ByteArray {
        require(lat.size == lon.size && lon.size == ele.size)
        val b = ByteBuffer.allocate(lat.size * OCTETS)
        for (i in lat.indices) {
            b.putInt(Math.round(lat[i] * 1e7).toInt())
            b.putInt(Math.round(lon[i] * 1e7).toInt())
            b.putInt(if (ele[i].isNaN()) SANS_ALTITUDE else Math.round(ele[i] * 100).toInt().coerceIn(ALTITUDES))
        }
        return b.array()
    }

    fun lis(octets: ByteArray, attendus: Int): Triple<DoubleArray, DoubleArray, DoubleArray>? {
        if (attendus !in 2..EnvoyerParcours.POINTS_MAX || octets.size.toLong() != attendus.toLong() * OCTETS) return null
        val b = ByteBuffer.wrap(octets)
        val lat = DoubleArray(attendus); val lon = DoubleArray(attendus); val ele = DoubleArray(attendus)
        for (i in 0 until attendus) {
            val la = b.int; val lo = b.int; val e = b.int
            if (la !in -900_000_000..900_000_000 || lo !in -1_800_000_000..1_800_000_000) return null
            if (e != SANS_ALTITUDE && e !in ALTITUDES) return null
            lat[i] = la / 1e7; lon[i] = lo / 1e7; ele[i] = if (e == SANS_ALTITUDE) Double.NaN else e / 100.0
        }
        return Triple(lat, lon, ele)
    }
}
