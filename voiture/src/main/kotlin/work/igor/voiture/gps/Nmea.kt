package work.igor.voiture.gps

import java.util.Calendar
import java.util.TimeZone

/** Une position lue du récepteur GPS. */
data class PointGps(
    /** L'heure UTC de la position (celle du récepteur, en millisecondes), ou null s'il n'en a pas donné. */
    val heure: Long?,
    val latitude: Double,
    val longitude: Double,
    /** En mètres par seconde ; null si inconnue. */
    val vitesse: Double?,
    /** En degrés depuis le nord ; null si inconnu (à l'arrêt). */
    val cap: Double?,
    /** En mètres. */
    val altitude: Double?,
    val hdop: Double?,
    val satellites: Int?,
) {
    /** La précision horizontale comme Android l'attend (mètres, 68 %) : le HDOP × 5 m, valeur courante. */
    val precision: Double get() = ((hdop ?: 2.0) * 5.0).coerceIn(2.0, 200.0)

    /** Ce que la position fictive porte en plus du lieu. */
    val detail: DetailGps get() = DetailGps(precision = precision, vitesse = vitesse, cap = cap, altitude = altitude)
}

/**
 * Les phrases NMEA 0183 d'un récepteur GPS (tout émetteur : GP, GN, GL, GA, BD…). Seules RMC (position, vitesse, cap,
 * date) et GGA (altitude, satellites, HDOP) sont lues : assez pour la navigation d'une voiture. Une phrase dont la
 * somme de contrôle est fausse est ignorée, jamais lue à moitié. Porté d'obd2mqtt.
 */
object Nmea {
    /** « $GPRMC,…*hh » → ses champs sans le « $ » ni la somme de contrôle, ou null si elle est abîmée. */
    fun fields(line: String): List<String>? {
        val s = line.trim()
        if (!s.startsWith("$") || s.length < 7) return null
        val star = s.lastIndexOf('*')
        val body = if (star > 0) s.substring(1, star) else s.substring(1)
        if (star > 0) {
            val given = s.substring(star + 1).take(2).toIntOrNull(16) ?: return null
            var sum = 0
            for (c in body) sum = sum xor c.code
            if (sum != given) return null
        }
        return body.split(',')
    }

    /** « 4807.038 » et « N » → 48,1173 ; « 01131.000 » et « W » → −11,5166… */
    fun coordinate(value: String, hemisphere: String): Double? {
        if (value.isBlank()) return null
        val dot = value.indexOf('.').let { if (it < 0) value.length else it }
        if (dot < 3) return null
        val degrees = value.substring(0, dot - 2).toIntOrNull() ?: return null
        val minutes = value.substring(dot - 2).toDoubleOrNull() ?: return null
        val v = degrees + minutes / 60.0
        return when (hemisphere) {
            "S", "W" -> -v
            "N", "E" -> v
            else -> null
        }
    }

    /** « 230394 » (jjmmaa) et « 123519.00 » (hhmmss) → millisecondes depuis 1970, UTC. */
    fun utcMillis(date: String, time: String): Long? {
        if (date.length < 6 || time.length < 6) return null
        val d = date.substring(0, 2).toIntOrNull() ?: return null
        val mo = date.substring(2, 4).toIntOrNull() ?: return null
        val y = date.substring(4, 6).toIntOrNull() ?: return null
        val h = time.substring(0, 2).toIntOrNull() ?: return null
        val mi = time.substring(2, 4).toIntOrNull() ?: return null
        val sec = time.substring(4).toDoubleOrNull() ?: return null
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2000 + y, mo - 1, d, h, mi, sec.toInt())
            set(Calendar.MILLISECOND, ((sec - sec.toInt()) * 1000).toInt())
        }
        return cal.timeInMillis
    }
}

/**
 * Des lignes du récepteur aux positions : l'altitude, les satellites et le HDOP de GGA sont gardés, et chaque RMC valide
 * donne une position avec eux. Un seul lecteur à la fois (pas de verrou).
 */
class NmeaAccumulator {
    private var altitude: Double? = null
    private var hdop: Double? = null
    private var satellites: Int? = null

    /** Le nombre de phrases bien formées vues (de toute sorte) : il dit qu'un débit est le bon. */
    var sentences = 0
        private set

    // Les satellites en vue, par constellation (GPGSV, GLGSV, GAGSV, BDGSV…) : ce que le récepteur voit pendant qu'il cherche.
    private val inViewBy = HashMap<String, Int>()

    /** Les satellites en vue (toutes constellations) ; null tant qu'aucune phrase GSV n'est venue. */
    val inView: Int? get() = if (inViewBy.isEmpty()) null else inViewBy.values.sum()

    /** Les satellites utilisés pour la position (GGA) ; null tant qu'aucune phrase GGA n'est venue. */
    val used: Int? get() = satellites

    fun feed(line: String): PointGps? {
        val f = Nmea.fields(line) ?: return null
        sentences++
        when (f[0].takeLast(3)) {
            "GGA" -> if (f.size > 9) {
                val quality = f[6].toIntOrNull() ?: 0
                satellites = f[7].toIntOrNull()
                hdop = f[8].toDoubleOrNull()
                altitude = if (quality > 0) f[9].toDoubleOrNull() else null
            }
            "GSV" -> if (f.size > 3) f[3].toIntOrNull()?.let { n ->
                // Deux majuscules (GP, GL, GA, BD, GN…) et peu de clés : un récepteur déréglé ne remplit pas la mémoire.
                val emetteur = f[0].dropLast(3)
                if (EMETTEUR.matches(emetteur) && (emetteur in inViewBy || inViewBy.size < EMETTEURS_MAX)) inViewBy[emetteur] = n
            }
            "RMC" -> if (f.size > 9 && f[2] == "A") {
                val lat = Nmea.coordinate(f[3], f[4]) ?: return null
                val lon = Nmea.coordinate(f[5], f[6]) ?: return null
                // Un récepteur déréglé ne donne pas un lieu hors de la Terre à Android.
                if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
                val knots = f[7].toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
                val course = f[8].toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..360.0 }
                return PointGps(
                    heure = Nmea.utcMillis(f[9], f[1]),
                    latitude = lat,
                    longitude = lon,
                    vitesse = knots?.let { it * 0.514444 },
                    cap = course?.takeIf { (knots ?: 0.0) > 1.0 },
                    altitude = altitude,
                    hdop = hdop,
                    satellites = satellites,
                )
            }
        }
        return null
    }

    private companion object {
        val EMETTEUR = Regex("^[A-Z]{2}$")
        const val EMETTEURS_MAX = 8
    }
}

/** Des octets du récepteur aux lignes entières, où que les paquets USB aient coupé. */
class LineSplitter(private val onLine: (String) -> Unit) {
    private val buf = StringBuilder()

    fun feed(bytes: ByteArray, count: Int) {
        for (i in 0 until count) {
            val c = (bytes[i].toInt() and 0xFF).toChar()
            when (c) {
                '\n' -> { if (buf.isNotEmpty()) onLine(buf.toString()); buf.setLength(0) }
                '\r' -> {}
                else -> if (buf.length < 200) buf.append(c) else buf.setLength(0)  // pas de ligne : le bruit est jeté
            }
        }
    }
}
