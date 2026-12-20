package work.igor.commun.voiture

import kotlinx.coroutines.CancellationException
import work.igor.commun.Porte
import java.util.Locale
import kotlin.math.roundToLong

/**
 * La file des parts du téléphone vers le carnet des trajets (croquis 147, B, scénario 10 : sans réseau, rien n'est
 * perdu). Gardée en texte (une part par ligne, déjà au format du site) par [lit] et [ecrit] ; [MAX] parts au plus, les
 * plus anciennes partent d'abord. Un refus durable (forme, carnet non réglé, droits) est oublié ; un refus passager
 * (réseau, maison, trop tôt) reste pour le prochain envoi. Pas faite pour plusieurs fils : l'appeler sous un verrou.
 */
class FileTrajets(private val lit: () -> String?, private val ecrit: (String?) -> Unit) {
    private fun lignes(): List<String> = lit().orEmpty().lines().filter { it.startsWith("{") && it.endsWith("}") && it.length <= LIGNE_MAX }

    private fun garde(l: List<String>) = ecrit(l.takeLast(MAX).joinToString("\n").ifEmpty { null })

    fun enAttente(): Int = lignes().size

    /** false : la part sort des bornes du site, elle n'est pas gardée. */
    fun ajoute(part: PartTelephone): Boolean {
        val corps = part.json() ?: return false
        garde(lignes() + corps)
        return true
    }

    /** Envoie ce qui attend, dans l'ordre ; s'arrête au premier refus passager. Rend le nombre de parts reçues par le site. */
    suspend fun envoie(porte: Porte): Int {
        val client = ClientTrajets(porte)
        var restent = lignes()
        var faites = 0
        while (restent.isNotEmpty()) {
            val e = try { client.envoieCorps(restent.first()) } catch (x: CancellationException) { throw x } catch (_: Exception) { Envoi.Plustard("hors ligne") }
            if (e is Envoi.Plustard) break
            if (e == Envoi.Fait) faites++
            restent = restent.drop(1)
            garde(restent)
        }
        return faites
    }

    companion object {
        const val MAX = 20
        private const val LIGNE_MAX = 200_000
    }
}

/** Ce que la notification de fin de trajet dit d'une part (croquis 147, B). */
object ResumeTrajet {
    private val FR = Locale.FRENCH

    /** « → Lyon · 312 km · 3 h 05 ». */
    fun ligne(p: PartTelephone): String = listOfNotNull(
        p.arrivee?.let { "→ $it" },
        "${(p.distanceM / 1000).roundToLong()} km",
        duree(p.fin - p.debut),
    ).joinToString(" · ")

    /** « Péages ≈ 24,60 € » ; null : aucun péage connu. */
    fun argent(p: PartTelephone): String? = p.peagesEur?.let { "Péages ${if (p.peagesEstime == true) "≈ " else ""}${String.format(FR, "%.2f", it)} €" }

    fun duree(ms: Long): String {
        val min = (ms.coerceAtLeast(0) / 60_000).toInt()
        return if (min >= 60) "${min / 60} h ${"%02d".format(min % 60)}" else "$min min"
    }
}
