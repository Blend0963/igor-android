package work.igor.commun.explorer

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Les nombres d'Explorer, en français : « 350 m », « 21,7 km », « 2 h 05 », « 18:42 », « 1,79 € ». */
object Formats {
    fun distance(metres: Double): String {
        val m = metres.coerceAtLeast(0.0)
        val arrondi = if (m < 100) (m / 5).roundToLong() * 5 else (m / 10).roundToLong() * 10
        if (arrondi < 1000) return "$arrondi m"
        val km = m / 1000
        return if (km < 100) "${virgule((km * 10).roundToLong() / 10.0)} km" else "${km.roundToLong()} km"
    }

    fun duree(secondes: Double): String {
        val min = (secondes / 60).roundToLong()
        if (min < 1) return "moins d'une minute"
        if (min < 60) return "$min min"
        val h = min / 60
        val reste = min % 60
        if (h >= 24) return "${h / 24} j" + if (h % 24 > 0) " ${h % 24} h" else ""
        return if (reste == 0L) "$h h" else "$h h ${reste.toString().padStart(2, '0')}"
    }

    private val HEURE = DateTimeFormatter.ofPattern("HH:mm")

    fun heure(instantMs: Long, zone: ZoneId = ZoneId.systemDefault()): String = HEURE.format(Instant.ofEpochMilli(instantMs).atZone(zone))

    fun prix(euros: Double): String = "%.2f €".format(java.util.Locale.FRANCE, euros).replace(' ', ' ').replace(' ', ' ')

    /** Le retard dû aux bouchons, « +6 min », ou rien sous la minute. */
    fun retard(secondes: Double): String = (secondes / 60).roundToInt().let { if (it < 1) "" else "+$it min" }

    /** Une vitesse en m/s, dite en km/h (sans l'unité). */
    fun vitesse(metresParSeconde: Double): String = (metresParSeconde * 3.6).roundToInt().coerceAtLeast(0).toString()

    private fun virgule(x: Double): String = if (x == Math.floor(x)) x.toLong().toString() else x.toString().replace('.', ',')
}
