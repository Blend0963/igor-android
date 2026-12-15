package work.igor.commun.musique

import work.igor.commun.DeviceRules

/** Ce qu'Igor peut demander à l'application Deezer de l'autoradio (ordre `deezer` du cœur). */
enum class CommandeDeezer(val mot: String) {
    LECTURE("lecture"), PAUSE("pause"), SUIVANT("suivant"), PRECEDENT("precedent"), CHERCHER("chercher");

    companion object {
        fun lis(v: String?): CommandeDeezer? = entries.firstOrNull { it.mot == v }
    }
}

/**
 * L'essai de pilotage de Deezer sur l'autoradio, par les commandes média d'Android (MediaSessionManager /
 * MediaController ; la recherche par `playFromSearch`, sinon `MEDIA_PLAY_FROM_SEARCH` adressé au paquet de Deezer).
 * Derrière le réglage « Piloter Deezer (à essayer) », éteint au départ. Ici, la logique seule (essais unitaires) ;
 * le côté Android est `telephone/…/voiture/DeezerAutoradio.kt`, jamais essayé sur le vrai autoradio.
 */
object PiloteDeezer {
    /** Le paquet de l'application Deezer d'Android. */
    const val PAQUET = "deezer.android.app"
    const val MAX_RECHERCHE = 200

    /** Les extras d'Android pour une recherche libre (`SearchManager.QUERY`, `MediaStore.EXTRA_MEDIA_FOCUS`). */
    const val EXTRA_QUERY = "query"
    const val EXTRA_FOCUS = "android.intent.extra.focus"
    const val FOCUS_LIBRE = "vnd.android.cursor.item/*"

    /** La session de Deezer parmi celles d'Android (leurs paquets, dans l'ordre) ; null : Deezer n'a pas de session. */
    fun choisit(paquets: List<String>): Int? = paquets.indexOf(PAQUET).takeIf { it >= 0 }

    fun extrasRecherche(texte: String): Map<String, String> = mapOf(EXTRA_QUERY to texte, EXTRA_FOCUS to FOCUS_LIBRE)

    /** Seul l'autoradio suit l'ordre, et seulement le réglage allumé. */
    fun suit(role: String?, allume: Boolean): Boolean = allume && DeviceRules.car(role)
}
