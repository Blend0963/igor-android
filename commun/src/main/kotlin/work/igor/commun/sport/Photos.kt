package work.igor.commun.sport

import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.commun.montre.ClientMontre
import work.igor.commun.montre.positionValide

/**
 * Une photo de la sortie gardée par le site (conception du 11 décembre 2026, § 3) : son identifiant, l'heure de la
 * prise [t] (ms) et sa position, chacune facultative, et sa taille en octets.
 */
data class PhotoSeance(val id: String, val t: Long?, val lat: Double?, val lon: Double?, val octets: Int?)

/**
 * Les photos d'une séance, pour la carte Sport. Branchée sur le site par [PhotosSite] (routes
 * `GET montre/seance/:id/photos` et `GET montre/seance/:id/photo/:pid`). La sélection et l'envoi des photos sont
 * ailleurs (« Ajouter les photos de la sortie ») : la carte ne fait que les montrer.
 */
interface PhotosSeance {
    /** Les photos de la séance ; vide s'il n'y en a pas. Lève hors ligne ou si le site refuse. */
    suspend fun liste(seanceId: String): List<PhotoSeance>

    /** Les octets JPEG d'une photo ; null si elle n'est pas lisible. */
    suspend fun octets(seanceId: String, photoId: String): ByteArray?

    companion object {
        /** L'identifiant d'une photo, règle du site : `^[a-z0-9_-]{1,40}$`. */
        val ID = Regex("^[a-z0-9_-]{1,40}$")
    }
}

/** Les photos lues au site : la liste par [ClientMontre.photos], les octets par [lire] (la porte binaire du client du site). */
class PhotosSite(private val client: ClientMontre, private val lire: suspend (seanceId: String, photoId: String) -> ByteArray?) : PhotosSeance {
    override suspend fun liste(seanceId: String): List<PhotoSeance> = client.photos(seanceId)

    override suspend fun octets(seanceId: String, photoId: String): ByteArray? {
        if (!ClientMontre.ID.matches(seanceId) || !PhotosSeance.ID.matches(photoId)) return null
        return lire(seanceId, photoId)
    }
}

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
