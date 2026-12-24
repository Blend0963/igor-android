package work.igor.telephone.coeur

import android.content.Context
import kotlinx.coroutines.CancellationException
import work.igor.commun.SiteClient
import work.igor.commun.SiteException
import work.igor.telephone.Site
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Un appel au site pour les pages du cœur : le résultat, ou une [SiteException] en mots (jamais une trace). */
internal suspend fun <T> appelCoeur(ctx: Context, delaiMs: Int = 30_000, bloc: suspend (SiteClient) -> T): Result<T> {
    // La clé de l'appareil illisible (son coffre ne répond pas) : un échec en mots, jamais une page qui tombe.
    val c = try { Site.client(ctx, delaiMs) } catch (_: Exception) { return Result.failure(SiteException(0, "La clé de cet appareil ne se lit pas.")) }
        ?: return Result.failure(SiteException(0, "Ce téléphone n'est pas appairé."))
    return try {
        Result.success(bloc(c))
    } catch (e: CancellationException) {
        throw e
    } catch (e: SiteException) {
        Result.failure(e)
    } catch (_: IOException) {
        Result.failure(SiteException(0, "Le site ne répond pas."))
    } catch (_: Exception) {
        Result.failure(SiteException(0, "Réponse du site illisible."))
    } finally {
        Site.keep(ctx, c)
    }
}

internal fun Throwable.enMots(): String = message?.takeIf { this is SiteException } ?: "Le site ne répond pas."

/** Les heures montrées dans les listes : « à l'instant », « il y a 12 min », « 09:41 », « hier », « 3 déc. ». */
object Heures {
    private val FR = Locale.FRENCH

    fun court(a: Long, maintenant: Long, zone: ZoneId): String {
        if (a <= 0) return ""
        val ecart = maintenant - a
        if (ecart in 0 until 60_000) return "à l'instant"
        if (ecart in 60_000 until 3_600_000) return "il y a ${ecart / 60_000} min"
        val z = Instant.ofEpochMilli(a).atZone(zone)
        val jour = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
        val d = z.toLocalDate()
        return when (ChronoUnit.DAYS.between(d, jour)) {
            0L -> "%02d:%02d".format(z.hour, z.minute)
            1L -> "hier"
            in 2L..6L -> z.format(DateTimeFormatter.ofPattern("EEEE", FR))
            else -> z.format(DateTimeFormatter.ofPattern(if (d.year == jour.year) "d MMM" else "d MMM yyyy", FR))
        }
    }

    /** « jeudi 3 décembre, 21 h 14 ». */
    fun long(a: Long, zone: ZoneId): String = Instant.ofEpochMilli(a).atZone(zone).let {
        it.format(DateTimeFormatter.ofPattern("EEEE d MMMM", FR)) + ", " + "${it.hour} h %02d".format(it.minute)
    }
}
