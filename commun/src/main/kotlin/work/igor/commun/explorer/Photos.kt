package work.igor.commun.explorer

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

/** Des photos proches, montrées en une bulle (le site : cluster, rayon 46 px, jusqu'au zoom 17). */
data class Grappe(val id: String, val position: PointGeo, val photos: List<Souvenir>)

/** Les souvenirs (inventaire § 18) : les photos de Nextcloud là où elles ont été prises, par igor-geo (souvenirs?bbox=). */
object Photos {
    const val ZOOM_SEUL = 17.0
    const val RAYON_DP = 46.0
    const val VOISINES_M = 150.0
    const val MINIATURE = 128
    const val GRANDE = 1024

    /** Regroupées sur une grille de 2 × [RAYON_DP] ; au-delà du zoom 17, chacune seule. */
    fun grappes(photos: List<Souvenir>, zoom: Double): List<Grappe> {
        if (zoom > ZOOM_SEUL) return photos.map { Grappe("p${it.id}", it.position, listOf(it)) }
        val monde = 512.0 * Math.pow(2.0, zoom)
        val cellule = 2 * RAYON_DP
        return photos.groupBy { p ->
            val x = (p.position.lon + 180) / 360 * monde
            val r = p.position.lat * PI / 180
            val y = (1 - ln(tan(r) + 1 / Math.cos(r)) / PI) / 2 * monde
            floor(x / cellule).toLong() to floor(y / cellule).toLong()
        }.values.map { g ->
            val pos = PointGeo(g.sumOf { it.position.lat } / g.size, g.sumOf { it.position.lon } / g.size)
            Grappe(if (g.size == 1) "p${g[0].id}" else "g" + g.minOf { it.id }, pos, g)
        }
    }

    /** Les photos prises à moins de 150 m de celle-ci (elle comprise), de la plus ancienne à la plus récente. */
    fun voisines(p: Souvenir, toutes: List<Souvenir>): List<Souvenir> =
        toutes.filter { Sentiers.distanceM(it.position, p.position) < VOISINES_M }.sortedBy { it.prise }

    private val DATE = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH)
    private val COURTE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.FRENCH)
    private val HEURE = DateTimeFormatter.ofPattern("HH:mm")

    /** « jeudi 3 décembre 2026 » (prise : secondes). */
    fun date(prise: Long, zone: ZoneId = ZoneId.systemDefault()): String = DATE.format(Instant.ofEpochSecond(prise).atZone(zone))

    /** « 18:42 · 2 / 5 ici », ou le nom du fichier quand elle est seule. */
    fun detail(p: Souvenir, indice: Int, nombre: Int, zone: ZoneId = ZoneId.systemDefault()): String {
        val h = if (p.prise > 0) HEURE.format(Instant.ofEpochSecond(p.prise).atZone(zone)) + " · " else ""
        return h + if (nombre > 1) "${indice + 1} / $nombre ici" else p.nom
    }

    fun titre(p: Souvenir, zone: ZoneId = ZoneId.systemDefault()): String = if (p.prise > 0) date(p.prise, zone) else p.nom

    /** Le nom de la destination « Y aller » : « Souvenir 3 déc. 2026 ». */
    fun nomDestination(prise: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        if (prise > 0) "Souvenir " + COURTE.format(Instant.ofEpochSecond(prise).atZone(zone)) else "Souvenir"

    /** Ce qu'on dit à l'ouverture du calque. */
    fun message(s: Souvenirs): String = when {
        !s.actif -> "Souvenirs : réglez Nextcloud dans les options d'Igor."
        s.total == 0 -> "Souvenirs : Igor cherche vos photos dans Nextcloud…"
        else -> "Souvenirs : ${s.places} photos placées sur ${s.total}" + if (s.aLire > 0) " · ${s.aLire} encore à lire" else ""
    }
}
