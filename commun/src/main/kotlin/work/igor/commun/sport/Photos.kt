package work.igor.commun.sport

import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.commun.montre.positionValide

/** Où une photo se pose : sa position, et sa distance [d] sur le tracé quand elle y est (null : loin du tracé). */
data class PlacePhoto(val photo: PhotoSeance, val lat: Double, val lon: Double, val d: Double?, val parPosition: Boolean)

object Placement {
    /** Une photo prise à plus de ça du tracé n'a pas de place sur le profil (elle reste sur la carte). */
    const val LOIN_M = 300.0
    /** Une photo prise un peu avant le départ ou après l'arrivée se pose au bout. */
    const val MARGE_S = 60.0

    /**
     * La place d'une photo (conception, § 1) : à sa position si elle en a une utilisable ; sinon à l'heure de la prise
     * sur le tracé ([debutMs] : le départ de la séance) ; sinon nulle part (null).
     */
    fun photo(ph: PhotoSeance, p: Profil, debutMs: Long): PlacePhoto? {
        if (positionValide(ph.lat, ph.lon)) {
            val q = p.plusProche(ph.lat!!, ph.lon!!)
            val loin = Geodesie.distance(PointGeo(ph.lat, ph.lon), PointGeo(q.lat, q.lon))
            return PlacePhoto(ph, ph.lat, ph.lon, if (loin <= LOIN_M) q.d else null, true)
        }
        val t = ph.t ?: return null
        val rel = (t - debutMs) / 1000.0
        if (rel < p.points.first().tS - MARGE_S || rel > p.points.last().tS + MARGE_S) return null
        val q = p.aTemps(rel)
        return PlacePhoto(ph, q.lat, q.lon, q.d, false)
    }
}
