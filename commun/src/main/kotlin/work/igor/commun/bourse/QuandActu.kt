package work.igor.commun.bourse

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * La date d'une actualité, écrite pour l'humain à l'heure de la maison : « aujourd'hui 10:30 », « hier 18:05 »,
 * « lun. 14 déc. » (l'année si ce n'est pas la même). ISO 8601 ou date RSS ; ce qui ne se lit pas reste tel quel. Pur.
 */
object QuandActu {
    private val FR = Locale.FRANCE
    private val JOUR = DateTimeFormatter.ofPattern("EEE d MMM", FR)
    private val JOUR_AN = DateTimeFormatter.ofPattern("EEE d MMM yyyy", FR)

    fun texte(quand: String?, maintenant: Long, zone: ZoneId): String? {
        val q = quand?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val t = lis(q) ?: return q
        val d = t.atZone(zone)
        val auj = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
        val heure = "%02d:%02d".format(d.hour, d.minute)
        return when (d.toLocalDate()) {
            auj -> "aujourd'hui $heure"
            auj.minusDays(1) -> "hier $heure"
            else -> (if (d.year == auj.year) JOUR else JOUR_AN).format(d)
        }
    }

    private fun lis(q: String): Instant? =
        runCatching { OffsetDateTime.parse(q).toInstant() }.getOrNull()
            ?: runCatching { ZonedDateTime.parse(q, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant() }.getOrNull()
}
