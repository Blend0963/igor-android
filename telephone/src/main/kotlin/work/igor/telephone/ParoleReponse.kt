package work.igor.telephone

import work.igor.commun.coeur.LireAVoixHaute

/**
 * Qui parle dans « Demander à Igor » (le volet, [AskActivity]). Règle de l'utilisateur : Igor ne dit sa réponse à voix
 * haute QUE si la question a été dite au micro ; tapée au clavier, aucune voix. Une nouvelle écoute, le bouton clavier,
 * un envoi au clavier et la fermeture du volet coupent la voix en cours (les méthodes rendent alors vrai).
 *
 * Pur (aucun Android) : s'essaie sur la JVM ([ParoleReponseTest]). Le son lui-même est dans [VoixReponse].
 */
class ParoleReponse {
    /** La question en attente de sa réponse a été dite au micro. */
    private var dite = false

    /** Une écoute commence : la question d'avant est oubliée ; la voix en cours se tait. */
    fun ecoute(): Boolean { dite = false; return true }

    /** Le bouton clavier : on écrira la question ; la voix en cours se tait. */
    fun clavier(): Boolean { dite = false; return true }

    /** La question tapée part : la réponse ne sera pas dite ; la voix en cours se tait. */
    fun envoiAuClavier(): Boolean { dite = false; return true }

    /** La question dite au micro part : sa réponse sera dite (rien ne parle pendant l'écoute : rien à couper). */
    fun envoiParLaVoix(): Boolean { dite = true; return false }

    /** Le volet se ferme : la voix se tait. */
    fun fermeture(): Boolean { dite = false; return true }

    /**
     * Ce qu'il faut dire de [etat], en morceaux de 600 caractères au plus ([LireAVoixHaute]) ; vide : rien. Une réponse
     * n'est dite qu'une fois (la question dite est « consommée »).
     */
    fun aDire(etat: AskState): List<String> {
        if (!dite) return emptyList()
        val texte = when (etat) {
            is AskState.Answered -> etat.answer
            is AskState.Failed -> etat.reason
            else -> return emptyList()
        }
        if (texte.isBlank()) return emptyList()
        dite = false
        return LireAVoixHaute.morceaux(texte)
    }
}
