package work.igor.commun.montre

import java.util.Locale
import kotlin.math.roundToInt

/** Les chiffres des pages Santé et Sport écrits à la française (virgule, espace des milliers, « 7 h 12 »). */
object Formats {
    /** « 52:40 », « 1:48:10 ». */
    fun duree(s: Int): String {
        val h = s / 3600; val m = s % 3600 / 60; val x = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, x) else "%d:%02d".format(m, x)
    }

    /** « 7 h 12 », « 35 min ». */
    fun heures(s: Int): String {
        val h = s / 3600; val m = s % 3600 / 60
        return if (h > 0) "$h h %02d".format(m) else "$m min"
    }

    /** L'allure en minutes par kilomètre, « 5:04 » ; null sans distance. */
    fun allure(distanceM: Double?, dureeS: Int): String? {
        if (distanceM == null || distanceM < 50 || dureeS <= 0) return null
        val sParKm = (dureeS / (distanceM / 1000)).roundToInt()
        return "%d:%02d".format(sParKm / 60, sParKm % 60)
    }

    /** L'allure d'une vitesse (m/s), « 5:04 » ; null à l'arrêt. */
    fun allureDe(vitesse: Double?): String? {
        if (vitesse == null || vitesse < 0.3) return null
        val s = (1000 / vitesse).roundToInt()
        return "%d:%02d".format(s / 60, s % 60)
    }

    /** Des kilomètres avec une décimale : « 10,4 ». */
    fun km(m: Double): String = String.format(Locale.FRANCE, "%.1f", m / 1000)

    /** « 8 412 » (espace fine insécable des milliers, écrite en espace simple pour toutes les polices). */
    fun entier(n: Int): String = String.format(Locale.FRANCE, "%,d", n).replace(' ', ' ').replace(' ', ' ')

    /** Le nom d'un sport du contrat. */
    fun sport(s: String): String = when (s) {
        "course" -> "Course"
        "trail" -> "Trail"
        "marche" -> "Marche"
        "randonnee" -> "Randonnée"
        "velo" -> "Vélo"
        "vtt" -> "VTT"
        "natation" -> "Natation"
        "salle" -> "Renforcement"
        else -> "Activité"
    }
}
