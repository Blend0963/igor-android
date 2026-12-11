package work.igor.commun.guidage.frise

import work.igor.commun.explorer.guidage.Manoeuvres
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/** Les mots de l'autoradio : c'est lui qui met en mots les mètres et les heures de la trame (règles de l'original). */
object Mots {
    /** La trame est jugée fraîche 20 s après sa réception (horloge de l'autoradio). */
    const val FRAICHEUR_MS = 20_000L

    /** Une distance (gpsMetres) : « 10 m » au moins, par 10 puis par 50 m, « 1,2 km », « 14 km ». */
    fun metres(m: Double): String = Manoeuvres.metres(m)

    /** « 18:27 ». */
    fun heure(ms: Long, fuseau: ZoneId): String {
        val t = Instant.ofEpochMilli(ms).atZone(fuseau)
        return "%02d:%02d".format(Locale.ROOT, t.hour, t.minute)
    }

    /** « 3,40 » (la virgule française). */
    fun virgule(v: Double, decimales: Int): String = "%.${decimales}f".format(Locale.ROOT, v).replace('.', ',')

    /** « 38 min », « 1 h 05 ». */
    fun duree(minutes: Int): String = if (minutes >= 60) "${minutes / 60} h ${(minutes % 60).toString().padStart(2, '0')}" else "$minutes min"

    /** Les minutes qui restent : une au moins. */
    fun minutes(secondes: Double): Int = max(1, (secondes / 60).roundToInt())

    /** La première lettre en minuscule (« puis tournez… »). */
    fun minuscule(s: String): String = s.replaceFirstChar { it.lowercase() }
}
