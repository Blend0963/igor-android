package work.igor.commun.explorer

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.cos

/**
 * « Mes trajets » (croquis 59, image 9) : les trajets du téléphone et de l'autoradio réunis (trips, trips/<clé>),
 * par jour ; ceux pas encore reçus par Igor (la file du téléphone) « en attente ».
 */
object Carnet {
    private val JOUR = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)
    private val HEURE = DateTimeFormatter.ofPattern("HH:mm")

    fun jour(t: Long, maintenant: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val d = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
        val auj = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
        return when (d) {
            auj -> "Aujourd'hui"
            auj.minusDays(1) -> "Hier"
            else -> JOUR.format(d).replaceFirstChar { it.uppercase() }
        }
    }

    /** Les trajets par jour, du plus récent au plus ancien. */
    fun jours(trajets: List<Trajet>, maintenant: Long, zone: ZoneId = ZoneId.systemDefault()): List<Pair<String, List<Trajet>>> =
        trajets.sortedByDescending { it.debut }.groupBy { jour(it.debut, maintenant, zone) }.toList()

    fun heure(t: Long, zone: ZoneId = ZoneId.systemDefault()): String = HEURE.format(Instant.ofEpochMilli(t).atZone(zone))

    /** « 08:51 → 09:15 » (les lieux du départ et de l'arrivée ne sont pas encore nommés par igor-geo). */
    fun titre(t: Trajet, zone: ZoneId = ZoneId.systemDefault()): String = heure(t.debut, zone) + " → " + heure(t.fin, zone)

    private fun nombre(m: Map<String, String>, vararg cles: String): Double? =
        cles.firstNotNullOfOrNull { m[it]?.replace(',', '.')?.toDoubleOrNull()?.takeIf { v -> v.isFinite() && v > 0 } }

    /** « 08:51 · 13,1 km · 24 min · 1,1 L · 2,90 € » : les litres et le coût quand l'autoradio les a mesurés. */
    fun sousTitre(t: Trajet, zone: ZoneId = ZoneId.systemDefault()): String {
        val litres = nombre(t.obd, "fuel_l", "litres", "fuel")
        val cout = nombre(t.obd, "cout", "cost", "cost_eur")
        return listOfNotNull(
            heure(t.debut, zone), Formats.distance(t.distanceM), Formats.duree(t.dureeS),
            litres?.let { "%.1f L".format(Locale.FRANCE, it) }, cout?.let(Formats::prix),
        ).joinToString(" · ")
    }

    fun source(role: String): String = when (role) {
        "telephone" -> "téléphone"
        "autoradio" -> "autoradio"
        "" -> "appareil"
        else -> role
    }

    /** « cette semaine · 9 trajets · 184 km » (la semaine commence le lundi). */
    fun semaine(trajets: List<Trajet>, maintenant: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val lundi = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            .atStartOfDay(zone).toInstant().toEpochMilli()
        val l = trajets.filter { it.debut >= lundi }
        if (l.isEmpty()) return "cette semaine · aucun trajet"
        val km = l.sumOf { it.distanceM } / 1000
        return "cette semaine · ${l.size} trajet${if (l.size > 1) "s" else ""} · ${Math.round(km)} km"
    }

    /** Le petit tracé d'une ligne : x et y entre 0 et 1, nord en haut, proportions gardées ; 60 points au plus. */
    fun mini(trace: List<PointGeo>): List<Pair<Float, Float>> {
        if (trace.size < 2) return emptyList()
        val pas = maxOf(1, trace.size / 60)
        val pts = trace.filterIndexed { i, _ -> i % pas == 0 || i == trace.lastIndex }
        val c = cos(Math.toRadians(pts.sumOf { it.lat } / pts.size))
        val xs = pts.map { it.lon * c }; val ys = pts.map { it.lat }
        val x0 = xs.min(); val y0 = ys.min()
        val etendue = maxOf(xs.max() - x0, ys.max() - y0).takeIf { it > 0 } ?: return emptyList()
        val dx = (1 - (xs.max() - x0) / etendue) / 2; val dy = (1 - (ys.max() - y0) / etendue) / 2
        return pts.indices.map { i -> ((xs[i] - x0) / etendue + dx).toFloat() to (1 - ((ys[i] - y0) / etendue + dy)).toFloat() }
    }

    /** Un trajet de la file du téléphone (pas encore reçu par Igor), vu comme les autres. */
    fun local(r: TrajetLocal): Trajet = Trajet(
        "local-" + r.id, "telephone", r.debut, r.fin, r.distanceM, (r.fin - r.debut) / 1000.0,
        r.trace.firstOrNull(), r.trace.lastOrNull(), emptyMap(), trace = r.trace,
    )
}
