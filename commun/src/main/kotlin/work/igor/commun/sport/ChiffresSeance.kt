package work.igor.commun.sport

import work.igor.commun.montre.Formats
import work.igor.commun.montre.SeanceResume
import work.igor.connect.contrat.Seance
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/*
 * Les calculs de l'ancien onglet Sport, partagés avec Igor Sport (demande du 20 décembre 2026 : l'onglet Sport rejoint
 * Igor Sport) : la semaine en cours et tous les chiffres d'une séance. Rien d'inventé : une mesure absente n'a pas de ligne.
 */

/** Les chiffres de la semaine en cours (lundi à dimanche). */
data class SemaineSport(val km: Double, val dureeS: Int, val dPlus: Double, val kmParJour: List<Double>)

object ChiffresSeance {
    /** La semaine (lundi à dimanche) qui contient [maintenant]. */
    fun semaine(seances: List<SeanceResume>, maintenant: Long, zone: ZoneId): SemaineSport {
        val lundi = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate().let { it.minusDays((it.dayOfWeek.value - 1).toLong()) }
        fun jour(s: SeanceResume) = Instant.ofEpochMilli(s.debut).atZone(zone).toLocalDate()
        val dedans = seances.filter { val d = jour(it); !d.isBefore(lundi) && d.isBefore(lundi.plusDays(7)) }
        val parJour = (0 until 7).map { k -> dedans.filter { jour(it) == lundi.plusDays(k.toLong()) }.sumOf { (it.distanceM ?: 0.0) / 1000 } }
        return SemaineSport(dedans.sumOf { (it.distanceM ?: 0.0) / 1000 }, dedans.sumOf { it.dureeS }, dedans.sumOf { it.dPlus ?: 0.0 }, parJour)
    }

    /** Tous les chiffres d'une séance, dans l'ordre de lecture : ceux que la montre a mesurés. */
    fun tous(s: Seance, r: SeanceResume, zone: ZoneId): List<Pair<String, String>> = buildList {
        fun h(t: Long) = Instant.ofEpochMilli(t).atZone(zone).let { "%02d:%02d".format(it.hour, it.minute) }
        add("départ" to h(s.debut))
        add("arrivée" to h(s.debut + s.dureeS * 1000L))
        add("durée" to Formats.duree(s.dureeS))
        val d = s.distanceM?.takeIf { it >= 100 }
        if (d != null) {
            add("distance" to "${Formats.km(d)} km")
            (r.allureMoyS?.let(Formats::duree) ?: Formats.allure(d, s.dureeS))?.let { add("allure moyenne" to "$it /km") }
            if (s.dureeS > 0) add("vitesse moyenne" to "${String.format(Locale.FRANCE, "%.1f", d / s.dureeS * 3.6)} km/h")
        }
        s.dPlus?.takeIf { it > 0 }?.let { add("montée" to "+${Formats.entier(it.toInt())} m") }
        s.dMoins?.takeIf { it > 0 }?.let { add("descente" to "−${Formats.entier(it.toInt())} m") }
        s.poulsMoy?.let { add("pouls moyen" to "$it bpm") }
        s.poulsMax?.let { add("pouls maximum" to "$it bpm") }
        s.cadenceMoy?.let { add("cadence" to "$it pas/min") }
        s.calories?.let { add("calories" to "${Formats.entier(it)} kcal") }
        if (s.tours.isNotEmpty()) add("tours" to s.tours.size.toString())
        // Ce que la montre a calculé (croquis 145) : « — » quand elle ne l'a pas donné, aucune ligne pour une séance qui
        // n'en porte rien (séance d'avant, import).
        if (listOf(s.teAerobie, s.teAnaerobie, s.vo2max, s.recuperationH).any { it != null }) {
            fun un(v: Double?) = v?.let { String.format(Locale.FRANCE, "%.1f", it) } ?: "—"
            add("Training Effect aérobie" to un(s.teAerobie))
            add("Training Effect anaérobie" to un(s.teAnaerobie))
            add("récupération" to (s.recuperationH?.let { "$it h" } ?: "—"))
            add("VO2max" to un(s.vo2max))
        }
    }

    /** La météo de la sortie en une ligne (« 12 °C · nuageux · vent 15 km/h ») ; null sans rien. */
    fun meteo(r: SeanceResume): String? = r.meteo?.let { m ->
        listOfNotNull(m.temp?.let { "${it.toInt()} °C" }, m.condition, m.vent?.let { "vent ${it.toInt()} km/h" },
            m.pluie?.takeIf { it > 0 }?.let { "pluie ${Formats.km(it * 1000)} mm" }).takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    /** Les meilleurs temps de la séance (« 1 km 4:32 · 5 km 24:10 ») ; null sans aucun. */
    fun meilleurs(r: SeanceResume): String? = r.meilleurs.takeIf { it.isNotEmpty() }
        ?.entries?.sortedBy { it.key }?.joinToString(" · ") { (dist, t) -> "${dist / 1000} km ${Formats.duree(t)}" }
}
