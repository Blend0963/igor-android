package work.igor.commun.montre

import java.io.File

/**
 * « Oublier cet appareil » : le téléphone quitte la maison (il pourra être appairé à quelqu'un d'autre), donc ce que la
 * montre y a laissé s'en va : la file d'envoi au site (sinon elle partirait dans le carnet du prochain propriétaire),
 * le cache des pages Santé et Sport, la récolte en cours. La montre, elle, reste appairée à Igor Connect : Connect
 * n'est pas prévenu (ce n'est pas « Oublier la montre »).
 */
object OubliMontre {
    /** [dossier] : celui de la montre (`filesDir/montre`) ; vidé même si rien n'est branché dans ce processus. */
    fun appareil(dossier: File, file: FileMontre?, cache: CacheMontre?, recolte: Recolte?) {
        file?.vide()
        cache?.vide()
        recolte?.oublie()
        runCatching { dossier.listFiles()?.forEach { it.deleteRecursively() } }
    }
}
