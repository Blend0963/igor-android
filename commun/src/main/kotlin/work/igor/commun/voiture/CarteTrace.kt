package work.igor.commun.voiture

import work.igor.commun.BinaryAnswer
import work.igor.commun.explorer.PointGeo
import java.util.Locale

/**
 * La carte du tracé, grande image de la notification de fin de trajet (croquis 147, B) : igor-geo `POST
 * /geo/trace.png` (par la porte signée du site) dessine le tracé sur le fond sombre de Mapbox, jeton côté serveur. Ici,
 * le corps (les points seuls) et la lecture stricte de la réponse ; sans image, le téléphone dessine le tracé lui-même.
 */
object CarteTrace {
    const val CHEMIN = "/site/app/geo/trace.png"
    /** Ce qu'igor-geo lit au plus (il en garde 300 pour Mapbox). */
    const val POINTS_MAX = 2_000
    const val IMAGE_MAX = 2 * 1024 * 1024
    private val PNG = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

    /** `{"points":[[lat,lon],…]}`, 5 décimales ; null : moins de deux points valables. */
    fun corps(trace: List<PointGeo>): ByteArray? {
        val pts = trace.filter { it.lat.isFinite() && it.lon.isFinite() && it.lat in -90.0..90.0 && it.lon in -180.0..180.0 }
        if (pts.size < 2) return null
        val gardes = if (pts.size <= POINTS_MAX) pts else {
            val pas = (pts.size - 1).toDouble() / (POINTS_MAX - 1)
            List(POINTS_MAX) { i -> pts[Math.round(i * pas).toInt().coerceAtMost(pts.lastIndex)] }
        }
        return gardes.joinToString(",", "{\"points\":[", "]}") { "[${cinq(it.lat)},${cinq(it.lon)}]" }.encodeToByteArray()
    }

    /** L'image si c'en est une (200, image/png, signature PNG, 2 Mo au plus) ; null sinon. */
    fun image(a: BinaryAnswer): ByteArray? {
        if (a.status != 200) return null
        if (a.type?.substringBefore(';')?.trim()?.lowercase() != "image/png") return null
        if (a.bytes.size > IMAGE_MAX || a.bytes.size < PNG.size) return null
        if (!a.bytes.copyOfRange(0, PNG.size).contentEquals(PNG)) return null
        return a.bytes
    }

    private fun cinq(v: Double) = String.format(Locale.ROOT, "%.5f", v)
}
