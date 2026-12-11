package work.igor.commun.sport

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/**
 * L'effacement de la vidéo du survol après son partage, dans une portée du processus (et non de l'écran) : la carte
 * Sport refermée ou détruite ne l'annule pas. Si le processus meurt avant, le nettoyage au démarrage efface la vidéo
 * passé 24 h ([CalendrierVideo.aEffacer]).
 */
object EffacementVideo {
    val portee: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun plusTard(f: File, apresMs: Long, dans: CoroutineScope = portee) {
        dans.launch { delay(apresMs); runCatching { f.delete() } }
    }
}
