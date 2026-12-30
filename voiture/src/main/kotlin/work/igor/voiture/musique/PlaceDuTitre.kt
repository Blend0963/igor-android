package work.igor.voiture.musique

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Où en est le titre : le son reçu repart de zéro à chaque morceau, même quand la musique arrive en plein milieu.
 * Sa place vient du site, dont la réponse date de quelques secondes ([ReglesPartout.decalage]).
 */
class PlaceDuTitre {
    /** null : le site n'a encore rien dit de ce morceau. */
    private var decalage: Long? = null
    private var vise: Pair<Long, Long>? = null

    fun position(iciMs: Long): Long = (iciMs + (decalage ?: 0)).coerceAtLeast(0)

    /** Un autre morceau : l'écart du précédent ne vaut plus. Demandé par [va], il part de la place choisie. */
    fun nouveau(maintenant: Long) { decalage = vise?.takeIf { maintenant - it.second < VISE_MS }?.first; vise = null }

    /** Une autre place, choisie du doigt : le site renverra le son à partir de là. */
    fun va(ms: Long, iciMs: Long, maintenant: Long) { decalage = ms - iciMs; vise = ms to maintenant }

    /** Ce que dit le site ; [sur] faux : il parle peut-être encore du titre d'avant. */
    fun site(siteMs: Long, iciMs: Long, sur: Boolean) {
        val d = decalage
        if (d != null) decalage = ReglesPartout.decalage(d, siteMs, iciMs) else if (sur) decalage = (siteMs - iciMs).coerceAtLeast(0)
    }

    fun vide() { decalage = null; vise = null }

    private companion object { const val VISE_MS = 10_000L }
}

/**
 * Le service au premier plan tient encore un peu quand la musique s'en va : un « stop » vient souvent juste avant un autre
 * morceau, et Android refuserait de le reprendre, l'application derrière.
 */
class TenueMusique(private val portee: CoroutineScope, private val change: () -> Unit) {
    var tenue = false
        private set
    private var lache: Job? = null

    fun enMain(oui: Boolean) {
        lache?.cancel(); lache = null
        if (oui) { tenue = true; change() }
        else if (tenue) lache = portee.launch { delay(ATTENTE_MS); tenue = false; change() }
    }

    companion object { const val ATTENTE_MS = 8_000L }
}
