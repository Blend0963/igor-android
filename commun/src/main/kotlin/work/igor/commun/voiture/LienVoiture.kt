package work.igor.commun.voiture

/**
 * Le téléphone est-il dans la voiture (relié à son Bluetooth) ? Android annonce les connexions, mais une annonce peut manquer
 * (téléphone ou autoradio redémarré) ou arriver dans le désordre (la fin de l'ancienne liaison après le début de la nouvelle) :
 * l'annonce fait donc réagir tout de suite, et l'état réel, relu toutes les quelques secondes, a le dernier mot.
 *
 * Chaque lecture vaut vrai, faux, ou null quand Android ne la donne pas : rien ne change alors.
 */
class LienVoiture {
    var dans = false; private set
    private var absences = 0

    /** L'état au démarrage. */
    fun commence(lu: Boolean?): Boolean { absences = 0; dans = lu == true; return dans }

    /** Une annonce du système : [connecte] ou coupé. Une coupure ne compte pas si la voiture est toujours là. */
    fun annonce(connecte: Boolean, lu: Boolean?): Boolean { absences = 0; dans = connecte || lu == true; return dans }

    /** L'état réel relu : présent, on le croit aussitôt ; absent, à la deuxième fois. */
    fun relit(lu: Boolean?): Boolean {
        when (lu) {
            true -> { absences = 0; dans = true }
            false -> if (++absences >= 2) dans = false
            null -> {}
        }
        return dans
    }
}
