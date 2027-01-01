package work.igor.commun.voiture

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

/** Ce que la page Voiture montre (croquis 246 D), d'après le carnet des trajets, les dépenses et la santé déjà lus. */
class VoitureEnBref(
    /** « Peugeot 407 · dernier trajet hier ». */
    val sous: String, val km: Double?, val tete: LigneVoiture?,
    val dernier: TrajetVu?, val trajets: List<TrajetVu>, val mois: MoisDepenses?, val conso: Double?,
) {
    companion object {
        private const val TRENTE_JOURS = 30 * 86_400_000L
        /** Sous cette distance, une moyenne ne veut pas dire grand-chose. */
        private const val KM_MIN = 20.0

        fun de(trajets: List<TrajetVu>, mois: List<MoisDepenses>?, sante: SanteVoiture?, maintenant: Long, zone: ZoneId): VoitureEnBref {
            val l = trajets.sortedByDescending { it.debut }
            val ici = YearMonth.from(Instant.ofEpochMilli(maintenant).atZone(zone))
            return VoitureEnBref(
                listOfNotNull(sante?.vehicule, l.firstOrNull()?.let { "dernier trajet ${jour(it.fin, maintenant, zone)}" }).joinToString(" · "),
                sante?.km, sante?.let(MotsSante::tete), l.firstOrNull(), l.drop(1).take(3),
                // Le mois en cours ; au tout début, encore sans dépense, celui d'avant (la carte dit lequel).
                mois?.let { m -> listOf(ici, ici.minusMonths(1)).mapNotNull { x -> m.firstOrNull { it.mois == x.toString() && it.total > 0 } }.firstOrNull() ?: MoisDepenses(ici.toString(), 0.0, 0.0) },
                conso(l, maintenant),
            )
        }

        /** La moyenne des trente derniers jours, en L/100 : les litres de tous les trajets sur leurs kilomètres. */
        fun conso(l: List<TrajetVu>, maintenant: Long): Double? {
            val t = l.filter { it.debut >= maintenant - TRENTE_JOURS && (it.km ?: 0.0) > 0 && (it.litres ?: 0.0) > 0 }
            val km = t.sumOf { it.km!! }
            return if (km < KM_MIN) null else t.sumOf { it.litres!! } / km * 100
        }

        fun jour(a: Long, maintenant: Long, zone: ZoneId): String = when (ecart(a, maintenant, zone)) {
            0L -> "aujourd'hui"; 1L -> "hier"; else -> "le " + DepensesRoute.jour(a, maintenant, zone)
        }
        /** « hier, 16:36 ». */
        fun quand(t: TrajetVu, maintenant: Long, zone: ZoneId): String =
            "${jour(t.debut, maintenant, zone).removePrefix("le ")}, ${MotsSante.heure(t.debut, zone)}"
        private fun date(x: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(x).atZone(zone).toLocalDate()
        private fun ecart(a: Long, b: Long, zone: ZoneId): Long = ChronoUnit.DAYS.between(date(a, zone), date(b, zone))

        private fun un(v: Double) = String.format(Locale.FRENCH, "%.1f", v)
        /** « 212 km · 2 h 14 · 6,1 L/100 ». */
        fun detail(t: TrajetVu): String = listOfNotNull(
            t.km?.let { "${it.roundToInt()} km" }, ResumeTrajet.duree(t.fin - t.debut).takeIf { t.fin > t.debut },
            t.litres?.let { x -> t.km?.takeIf { it >= 1 }?.let { "${un(x / it * 100)} L/100" } },
        ).joinToString(" · ")
        /** « 28 déc. · 209 km ». */
        fun court(t: TrajetVu, maintenant: Long, zone: ZoneId): String = listOfNotNull(DepensesRoute.jour(t.debut, maintenant, zone), t.km?.let { "${it.roundToInt()} km" }).joinToString(" · ")
        fun euros(v: Double): String = "${v.roundToInt()}\u00a0€"
        fun partage(m: MoisDepenses): String = "péages ${euros(m.peagesEur)} · carburant ${euros(m.carburantEur)}"
        fun litres(v: Double): String = un(v)
    }
}
