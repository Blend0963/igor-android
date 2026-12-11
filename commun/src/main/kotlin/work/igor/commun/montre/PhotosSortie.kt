package work.igor.commun.montre

import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Une photo du téléphone (MediaStore) : son identifiant et l'heure de la prise (ms). */
data class PhotoTelephone(val mediaId: Long, val t: Long)

/**
 * Les photos de la sortie, sans Android (conception du 11 décembre 2026, § 1 et § 3) : quelles photos proposer, à
 * quelle taille les réduire, sous quel identifiant et à quelle adresse les envoyer. Rien ne part sans que la personne
 * coche : ces règles ne font que préparer le choix et l'envoi.
 */
object PhotosSortie {
    /** Les photos prises de 5 min avant le début à 5 min après la fin. */
    const val MARGE_MS = 5 * 60_000L

    /** 1 600 px de côté au plus, JPEG qualité 85, ré-encodé (donc sans métadonnées). */
    const val COTE_MAX = 1600
    const val QUALITE = 85

    /** Le corps de l'envoi : 3 Mo au plus (au-delà, le site répond 413). */
    const val OCTETS_MAX = 3 * 1024 * 1024

    /** Le site en garde 50 par séance (au-delà, 409 « trop de photos »). */
    const val PAR_SEANCE_MAX = 50

    /** La règle du site pour l'identifiant d'une photo. */
    val PID = Regex("^[a-z0-9_-]{1,40}$")

    fun fenetre(debut: Long, dureeS: Int): LongRange = (debut - MARGE_MS)..(debut + dureeS * 1000L + MARGE_MS)

    /** L'heure de la prise (`DATE_TAKEN`, ms), sinon celle de l'ajout au téléphone (`DATE_ADDED`, s), sinon null. */
    fun heure(dateTakenMs: Long?, dateAjoutS: Long?): Long? = when {
        dateTakenMs != null && dateTakenMs > 0 -> dateTakenMs
        dateAjoutS != null && dateAjoutS > 0 -> dateAjoutS * 1000
        else -> null
    }

    /** Les photos prises pendant la séance (à [MARGE_MS] près), dans l'ordre de la prise, chacune une fois. */
    fun choisir(photos: List<PhotoTelephone>, debut: Long, dureeS: Int): List<PhotoTelephone> {
        if (dureeS < 0) return emptyList()
        val f = fenetre(debut, dureeS)
        return photos.filter { it.mediaId >= 0 && it.t in f }.distinctBy { it.mediaId }.sortedWith(compareBy({ it.t }, { it.mediaId }))
    }

    /** L'identifiant d'une photo pour le site, tiré de celui de MediaStore : le renvoi de la même photo ne la double pas. */
    fun pid(mediaId: Long): String? = if (mediaId < 0) null else "ms-$mediaId"

    /** La taille réduite (largeur, hauteur) : [max] de côté au plus, les proportions gardées, jamais agrandie. */
    fun taille(l: Int, h: Int, max: Int = COTE_MAX): Pair<Int, Int>? {
        if (l <= 0 || h <= 0 || max <= 0) return null
        val grand = maxOf(l, h)
        if (grand <= max) return l to h
        val r = max.toDouble() / grand
        return maxOf(1, (l * r).roundToInt()).coerceAtMost(max) to maxOf(1, (h * r).roundToInt()).coerceAtMost(max)
    }

    /** L'échantillonnage du décodage (`inSampleSize`) : la plus grande puissance de 2 qui garde au moins [max] de côté. */
    fun echantillon(l: Int, h: Int, max: Int = COTE_MAX): Int {
        val grand = maxOf(l, h)
        if (grand <= 0 || max <= 0) return 1
        var s = 1
        while (grand / (s * 2) >= max) s *= 2
        return s
    }

    /**
     * Le quart de tour à appliquer aux pixels selon l'orientation EXIF (le ré-encodage perd l'EXIF : la photo doit
     * être tournée avant). Les orientations en miroir (2, 4, 5, 7) prennent le quart de tour sans le miroir.
     */
    fun rotation(orientationExif: Int): Int = when (orientationExif) {
        3, 4 -> 180
        5, 6 -> 90
        7, 8 -> 270
        else -> 0
    }

    /** La position d'une photo, si elle est sûre ; (0, 0) est ce qu'Android donne quand il la cache : absente. */
    fun position(lat: Double?, lon: Double?): Pair<Double, Double>? = when {
        lat == null || lon == null || !lat.isFinite() || !lon.isFinite() -> null
        lat !in -90.0..90.0 || lon !in -180.0..180.0 -> null
        lat == 0.0 && lon == 0.0 -> null
        else -> lat to lon
    }

    /** 5 décimales, point décimal, jamais « -0 ». */
    fun cinq(v: Double): String {
        val r = (v * 100_000).roundToLong() / 100_000.0
        return String.format(Locale.ROOT, "%.5f", if (r == 0.0) 0.0 else r)
    }

    /**
     * L'adresse de l'envoi : `PUT montre/seance/:id/photo/:pid?t=&lat=&lon=` ; l'heure et la position voyagent ici,
     * jamais dans le JPEG. Null si un identifiant ne peut pas entrer dans une adresse.
     */
    fun chemin(seanceId: String, pid: String, t: Long?, lat: Double?, lon: Double?): String? {
        if (!ClientMontre.ID.matches(seanceId) || !PID.matches(pid)) return null
        val q = buildList {
            if (t != null && t > 0) add("t=$t")
            position(lat, lon)?.let { (a, o) -> add("lat=${cinq(a)}"); add("lon=${cinq(o)}") }
        }
        return base(seanceId, pid) + if (q.isEmpty()) "" else "?" + q.joinToString("&")
    }

    internal fun base(seanceId: String, pid: String) = "${ClientMontre.BASE}/seance/$seanceId/photo/$pid"

    fun estJpeg(o: ByteArray): Boolean = o.size >= 3 && o[0] == 0xFF.toByte() && o[1] == 0xD8.toByte() && o[2] == 0xFF.toByte()

    /**
     * Les permissions à demander, au premier usage seulement, selon `Build.VERSION.SDK_INT` (jamais la version
     * affichée : l'autoradio montre un faux « Android 13 » sur Android 10 ou 11). La position des photos
     * (`ACCESS_MEDIA_LOCATION`, Android 10 et plus) est demandée avec, mais n'est pas indispensable.
     */
    fun permissions(sdk: Int): List<String> = listOfNotNull(permissionLecture(sdk), if (sdk >= 29) "android.permission.ACCESS_MEDIA_LOCATION" else null)

    fun permissionLecture(sdk: Int): String = if (sdk >= 33) "android.permission.READ_MEDIA_IMAGES" else "android.permission.READ_EXTERNAL_STORAGE"
}
