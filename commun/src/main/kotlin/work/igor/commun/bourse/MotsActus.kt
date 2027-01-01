package work.igor.commun.bourse

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * L'actualité financière de la Bourse (croquis 246, site 0.140.0) : ce qu'Igor en dit, et les mots de l'écran. Igor
 * s'en tient aux articles et cite ses sources ; jamais un conseil d'achat ou de vente.
 */

/** [texte] : ses paragraphes ; [articles] : combien il en a retenu (0 : inconnu). */
data class ExplicationBourse(val texte: List<String>, val quand: Long?, val articles: Int, val sources: List<String>)
/** [mots] : ce qui porte ou freine chaque valeur, par son nom. */
data class MarchesExpliques(val explication: ExplicationBourse?, val mots: Map<String, String>)
data class ValeurExpliquee(val explication: ExplicationBourse?, val actus: List<ActuBourse>)
data class ArticleExplique(val essentiel: String, val comprendre: String?, val valeurs: List<String>)

object MotsActus {
    private val FR = Locale.FRENCH

    /** « 17:52 », « hier 18:05 », « mardi 10:20 », « 28 déc. » ; sans l'heure si la source ne la donne pas. */
    fun quand(a: ActuBourse, maintenant: Long, zone: ZoneId): String? {
        val t = a.quand?.let(QuandActu::lis)?.atZone(zone)
        val d = t?.toLocalDate() ?: a.jour?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        val ici = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
        val heure = t?.let { "%02d:%02d".format(it.hour, it.minute) }
        val jour = when (ChronoUnit.DAYS.between(d, ici)) {
            0L -> if (heure == null) "aujourd'hui" else null
            1L -> "hier"
            in 2L..6L -> DateTimeFormatter.ofPattern("EEEE", FR).format(d)
            else -> return DateTimeFormatter.ofPattern(if (d.year == ici.year) "d MMM" else "d MMM yyyy", FR).format(d)
        }
        return listOfNotNull(jour, heure).joinToString(" ")
    }
    /** « Reuters · 17:52 » ; [heureDAbord] : « mardi 10:20 · Reuters ». */
    fun sous(a: ActuBourse, maintenant: Long, zone: ZoneId, heureDAbord: Boolean = false): String =
        listOfNotNull(a.source.takeIf { it.isNotEmpty() }, quand(a, maintenant, zone)).let { if (heureDAbord) it.reversed() else it }.joinToString(" · ")

    /** « D'après 4 articles · Reuters, AFP ». */
    fun dApres(e: ExplicationBourse): String? {
        val n = if (e.articles > 0) "D'après ${e.articles} article${if (e.articles > 1) "s" else ""}" else null
        val s = e.sources.joinToString(", ").takeIf { it.isNotEmpty() }
        return if (n == null) s?.let { "D'après $it" } else listOfNotNull(n, s).joinToString(" · ")
    }

    /** Le titre de la carte qui explique la période ; [dernier] : l'instant du dernier cours. */
    fun periode(k: String, dernier: Long?, maintenant: Long, zone: ZoneId): String = when (k) {
        "jour" -> if (dernier != null && Instant.ofEpochMilli(dernier).atZone(zone).toLocalDate() == Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()) "Aujourd'hui" else "Dernière séance"
        "3jours" -> "Trois dernières séances"
        "semaine" -> "Cette semaine"
        else -> "Depuis un mois"
    }

    /**
     * Où poser les numéros : pour chacun, le premier point de la courbe à l'heure de la nouvelle ou juste après (une
     * nouvelle tombée avant l'ouverture va au début, après la clôture à la fin). Sans heure : pas de numéro posé.
     */
    fun reperes(points: List<PointBourse>, actus: List<ActuBourse>): List<Pair<Int, Int>> = if (points.size < 2) emptyList() else actus.mapNotNull { a ->
        val n = a.n ?: return@mapNotNull null
        val t = a.quand?.let(QuandActu::lis)?.toEpochMilli() ?: return@mapNotNull null
        (points.indexOfFirst { it.t >= t }.takeIf { it >= 0 } ?: points.lastIndex) to n
    }

    /** Ce que « Demander à Igor » écrit d'avance : l'article, et la question reste à la personne. */
    fun question(a: ActuBourse): String = "À propos de l'article « ${a.titre} »${if (a.source.isEmpty()) "" else " (${a.source})"}, ${a.lien} : "
}
