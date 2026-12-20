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

    /** Les parts qui attendent (les effacements demandés ne comptent pas). */
    fun enAttente(): Int = lignes().count { !it.startsWith(EFFACE) }

    /**
     * false : la part sort des bornes du site, elle n'est pas gardée. [remplace] : l'identifiant de la part qu'elle
     * reprend (« Reprendre le trajet ? ») ; encore dans la file, elle en sort ; déjà partie, elle sera effacée du site
     * avant l'envoi de la nouvelle.
     */
    fun ajoute(part: PartTelephone, remplace: String? = null): Boolean {
        val corps = part.json() ?: return false
        var l = lignes()
        if (remplace != null && PartTelephone.UUID_ID.matches(remplace)) {
            val marque = "\"id\":\"$remplace\""
            l = if (l.any { marque in it }) l.filterNot { marque in it } else l + "$EFFACE$remplace\"}"
        }
        garde(l + corps)
        return true
    }

    /** Envoie ce qui attend, dans l'ordre ; s'arrête au premier refus passager. Rend le nombre de parts reçues par le site. */
    suspend fun envoie(porte: Porte): Int {
        val client = ClientTrajets(porte)
        var restent = lignes()
        var faites = 0
        while (restent.isNotEmpty()) {
            val ligne = restent.first()
            val e = try {
                if (ligne.startsWith(EFFACE)) efface(client, ligne.removePrefix(EFFACE).removeSuffix("\"}"))
                else client.envoieCorps(ligne)
            } catch (x: CancellationException) { throw x } catch (_: Exception) { Envoi.Plustard("hors ligne") }
            if (e is Envoi.Plustard) break
            if (e == Envoi.Fait) faites++
            restent = restent.drop(1)
            garde(restent)
        }
        return faites
    }

    /** Un effacement refusé pour de bon (droits, forme) est oublié ; un refus passager le garde. */
    private suspend fun efface(client: ClientTrajets, id: String): Envoi = try {
        client.efface(id); Envoi.Refuse("effacé")
    } catch (e: work.igor.commun.SiteException) {
        if (e.status in 400..499 && e.status != 429) Envoi.Refuse("refusé") else Envoi.Plustard("plus tard")
    }

    companion object {
        const val MAX = 20
        private const val EFFACE = "{\"efface\":\""
        private const val LIGNE_MAX = 200_000
    }
}

/** Ce que la notification de fin de trajet dit d'une part (croquis 147, B). */
object ResumeTrajet {
    private val FR = Locale.FRENCH

    /** « Maison → Lyon · 312 km · 3 h 05 » ; « → Lyon » sans départ connu. */
    fun ligne(p: PartTelephone): String = listOfNotNull(
        when {
            p.depart != null && p.arrivee != null -> "${p.depart} → ${p.arrivee}"
            p.arrivee != null -> "→ ${p.arrivee}"
            p.depart != null -> "Depuis ${p.depart}"
            else -> null
        },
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
