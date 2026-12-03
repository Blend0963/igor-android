package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.Destination
import work.igor.commun.explorer.PointGeo
import java.util.Locale

/**
 * La destination écrite pour l'autoradio (car_set what=destination), au format du site (gpsFormatDest et
 * gpsParseDest) : « lat,lon;Nom|lat,lon;Étape…#mtf », 120 caractères au plus ; m, t, f : éviter autoroutes, péages,
 * ferries. Les noms sont raccourcis pour tenir.
 */
object DestinationTexte {
    private val EVITE = mapOf("motorways" to 'm', "tollRoads" to 't', "ferries" to 'f')

    fun ecris(d: Destination): String {
        val pts = listOf(d) + d.etapes
        val coords = pts.map { "%.6f,%.6f".format(Locale.ROOT, it.position.lat, it.position.lon) }
        val place = 120 - coords.sumOf { it.length + 1 } - (pts.size - 1)
        val chacun = maxOf(0, place / pts.size)
        val drapeaux = d.eviter.mapNotNull { EVITE[it] }.joinToString("")
        return pts.mapIndexed { i, p ->
            val n = p.nom.replace(Regex("[|;#]"), " ").take(maxOf(0, chacun - 2)).trim()
            if (n.isNotEmpty()) "${coords[i]};$n" else coords[i]
        }.joinToString("|").take(116) + if (drapeaux.isNotEmpty()) "#$drapeaux" else ""
    }

    private val POINT = Regex("^(-?\\d+(?:\\.\\d+)?)\\s*,\\s*(-?\\d+(?:\\.\\d+)?)(?:\\s*;\\s*(.*))?$")

    fun lis(texte: String?): Destination? {
        val coupe = texte.orEmpty().split("#")
        val parts = coupe[0].split("|").filter { it.isNotBlank() }
        val d = parts.firstOrNull()?.let(::point) ?: return null
        val evite = coupe.getOrNull(1).orEmpty().mapNotNull { c -> EVITE.entries.firstOrNull { it.value == c }?.key }
        return d.copy(etapes = parts.drop(1).mapNotNull(::point), eviter = evite)
    }

    private fun point(v: String): Destination? {
        val m = POINT.matchEntire(v.trim()) ?: return null
        val lat = m.groupValues[1].toDouble(); val lon = m.groupValues[2].toDouble()
        if (kotlin.math.abs(lat) > 90 || kotlin.math.abs(lon) > 180) return null
        return Destination(PointGeo(lat, lon), m.groupValues[3].trim().ifEmpty { "destination" }, emptyList(), emptyList())
    }
}
