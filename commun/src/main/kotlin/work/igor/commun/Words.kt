package work.igor.commun

import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** How Igor writes a value: numbers as in French, dates as days. */
object Words {
    private val FR = Locale.FRENCH
    private val DATE = Regex("^\\d{4}-\\d\\d-\\d\\d$")
    private val DATETIME = Regex("^\\d{4}-\\d\\d-\\d\\d[T ]\\d\\d:\\d\\d")

    fun value(raw: String, unit: String?, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
        val n = raw.toDoubleOrNull()?.takeIf { it.isFinite() && !raw.contains("e", ignoreCase = true) }
        val text = when {
            n != null -> number(n)
            DATE.matches(raw) -> runCatching { day(LocalDate.parse(raw)) }.getOrDefault(raw)
            DATETIME.containsMatchIn(raw) -> runCatching {
                val t = OffsetDateTime.parse(raw.replace(' ', 'T')).atZoneSameInstant(zone)
                "${day(t.toLocalDate())} · %02d:%02d".format(t.hour, t.minute)
            }.getOrDefault(raw)
            else -> raw
        }
        return if (unit.isNullOrBlank() || n == null) text else "$text $unit"
    }

    /** One decimal at most, none when it is zero; thousands spaced. */
    fun number(n: Double): String {
        val tenths = (n * 10).roundToLong()
        val whole = abs(tenths) / 10
        val dec = abs(tenths) % 10
        val sign = if (tenths < 0) "-" else ""
        val spaced = whole.toString().reversed().chunked(3).joinToString(" ").reversed()
        return sign + spaced + if (dec != 0L) ",$dec" else ""
    }

    private fun day(d: LocalDate): String {
        val month = d.month.getDisplayName(TextStyle.SHORT, FR).let { if (it.endsWith(".") || it.length <= 4) it else "$it." }
        return "${d.dayOfWeek.getDisplayName(TextStyle.FULL, FR)} ${d.dayOfMonth} $month"
    }
}
