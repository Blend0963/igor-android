package work.igor.commun.voiture

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.Lecture
import work.igor.commun.explorer.PointGeo

/** Le même trajet sans péage : sa durée, et son carburant au prix du dernier plein. */
data class SansPeage(val dureeMs: Long, val eur: Double)

/** Les mots et les calculs de « Dépenses de route » (croquis 244, C et D). */
object DepensesRoute {
    private val FR = Locale.FRENCH
    fun eur(v: Double): String = String.format(FR, "%.2f €", v)

    /** Les [n] derniers mois jusqu'à [t], du plus ancien au plus récent ; un mois sans dépense vaut zéro. */
    fun derniers(l: List<MoisDepenses>, t: Long, zone: ZoneId, n: Int = 5): List<MoisDepenses> {
        val ici = YearMonth.from(Instant.ofEpochMilli(t).atZone(zone))
        return (n - 1 downTo 0).map { i -> ici.minusMonths(i.toLong()).toString().let { m -> l.firstOrNull { it.mois == m } ?: MoisDepenses(m, 0.0, 0.0) } }
    }
    fun moisCourt(m: String): String = YearMonth.parse(m).month.getDisplayName(TextStyle.SHORT, FR)
    fun moisLong(m: String): String = YearMonth.parse(m).month.getDisplayName(TextStyle.FULL, FR).replaceFirstChar { it.uppercase() }

    /** « Aujourd'hui », « Hier », « 28 déc. », « 28 déc. 2025 ». */
    fun jour(a: Long, t: Long, zone: ZoneId): String {
        val d = Instant.ofEpochMilli(a).atZone(zone).toLocalDate(); val ici = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
        return when (d) {
            ici -> "Aujourd'hui"
            ici.minusDays(1) -> "Hier"
            else -> "${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, FR)}" + if (d.year != ici.year) " ${d.year}" else ""
        }
    }

    fun titre(t: TrajetVu): String = when {
        t.depart != null && t.arrivee != null -> if (t.depart == t.arrivee) "Autour de ${t.depart}" else "${t.depart} → ${t.arrivee}"
        t.arrivee != null -> "→ ${t.arrivee}"
        t.depart != null -> "Depuis ${t.depart}"
        else -> "Trajet"
    }

    fun peages(t: TrajetVu): String = t.peagesEur?.takeIf { it > 0 }?.let { "péages ${eur(it)}" } ?: "sans péage"

    /**
     * Le même trajet par les routes sans péage (igor-geo `route`), avec le carburant ramené à la distance. Null : sans
     * péage payé, sans tracé ni litres, ou un chemin qui n'est plus le même trajet (une boucle, un long détour).
     */
    suspend fun sansPeage(geo: Geo, t: TrajetVu, trace: List<PointGeo>): SansPeage? {
        val km = t.km ?: return null
        val gazole = t.carburantEur ?: return null
        if ((t.peagesEur ?: 0.0) <= 0 || km < 5 || trace.size < 2) return null
        val r = try {
            fun p(x: PointGeo) = JsonArray(listOf(JsonPrimitive(x.lat), JsonPrimitive(x.lon)))
            Lecture.itineraires(geo.appel("route", buildJsonObject {
                put("from", p(trace.first())); put("to", p(trace.last())); put("avoid_types", JsonArray(listOf(JsonPrimitive("tollRoads")))); put("tolls", false); put("orbis", false)
            }))
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { return null }
        val i = r.takeIf { it.ok }?.routes?.firstOrNull() ?: return null
        val part = i.distanceM / 1000 / km
        if (part !in 0.5..1.6 || i.dureeS <= 0) return null
        return SansPeage((i.dureeS * 1000).toLong(), Math.round(gazole * part * 100) / 100.0)
    }

    /** « 2 h 51 · 37 min de plus ». */
    fun duree(s: SansPeage, t: TrajetVu): String {
        val m = ((s.dureeMs - (t.fin - t.debut)) / 60_000.0).roundToInt()
        return ResumeTrajet.duree(s.dureeMs) + if (m == 0) "" else " · ${ResumeTrajet.duree(Math.abs(m) * 60_000L)} de ${if (m > 0) "plus" else "moins"}"
    }
    fun ecart(s: SansPeage, t: TrajetVu): String {
        val d = Math.round(((t.totalEur ?: 0.0) - s.eur) * 100) / 100.0
        return "${eur(Math.abs(d))} de ${if (d >= 0) "moins" else "plus"}"
    }
}
