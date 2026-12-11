package work.igor.commun.sport

/**
 * Une photo de la sortie gardée par le site (conception du 11 décembre 2026, § 1 et § 3) : [id] est son `pid`,
 * [t] l'heure de la prise (ms), [lat] / [lon] sa position (5 décimales) ; chacun peut manquer. Sur la carte, elle se
 * place à sa position, sinon à l'heure de la prise sur le tracé.
 */
data class PhotoSeance(val id: String, val t: Long?, val lat: Double?, val lon: Double?)

/** Les photos d'une séance, pour la carte Sport : la liste, puis les octets (JPEG) de chacune. */
interface PhotosSeance {
    /** Les photos de la séance ; vide si elle n'en a pas (ou si le site est trop ancien). Lève hors ligne. */
    suspend fun liste(seanceId: String): List<PhotoSeance>

    /** Le JPEG d'une photo d'une liste lue par [liste] ; null si elle n'existe pas (ou plus). Lève hors ligne. */
    suspend fun octets(id: String): ByteArray?
}
