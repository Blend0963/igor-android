package work.igor.voiture.ecrans.musique

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Avant de reprendre ce qui a échoué ; ensuite, au prochain retour à l'écran. */
private val REPRISES = listOf(5_000L, 20_000L, 60_000L)

/** Lit chaque partie (vrai : lue) ; seules celles qui ont échoué sont reprises. */
suspend fun reprend(parties: List<suspend () -> Boolean>, reprises: List<Long> = REPRISES) = coroutineScope {
    for (p in parties) launch { if (!p()) for (attente in reprises) { delay(attente); if (p()) break } }
}
