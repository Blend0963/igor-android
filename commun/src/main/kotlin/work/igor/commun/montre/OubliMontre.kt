package work.igor.commun.montre

import work.igor.connect.contrat.AgendaMontre
import work.igor.connect.contrat.OublierPosition
import work.igor.connect.contrat.VersConnect
import java.io.File

/**
 * « Oublier cet appareil » : le téléphone quitte la maison (il pourra être appairé à quelqu'un d'autre), donc ce que la
 * montre y a laissé s'en va : la file d'envoi au site (sinon elle partirait dans le carnet du prochain propriétaire),
 * le cache des pages Santé et Sport, la récolte en cours, les réglages des fonctions (lieux, alarmes, profil) et le
 * dernier diagnostic. La montre, elle, reste appairée à Igor Connect (ce n'est pas « Oublier la montre ») ; Connect
 * oublie seulement l'agenda et la position que le téléphone lui avait donnés ([versConnect]).
 */
object OubliMontre {
    /** Les clés des préférences « montre » effacées : le dernier diagnostic, les réglages des fonctions (lieux, alarmes, profil). */
    val CLES_PREFERENCES = setOf("diagnostic", "fonctions")

    /** Ce qui part à Connect : un agenda vide (il remplace celui qu'il gardait), puis l'oubli de la position. */
    fun versConnect(maintenant: Long): List<VersConnect> = listOf(AgendaMontre(maintenant, emptyList()), OublierPosition)

    /** [dossier] : celui de la montre (`filesDir/montre`) ; vidé même si rien n'est branché dans ce processus. */
    fun appareil(dossier: File, file: FileMontre?, cache: CacheMontre?, recolte: Recolte?) {
        file?.vide()
        cache?.vide()
        recolte?.oublie()
        runCatching { dossier.listFiles()?.forEach { it.deleteRecursively() } }
    }
}
