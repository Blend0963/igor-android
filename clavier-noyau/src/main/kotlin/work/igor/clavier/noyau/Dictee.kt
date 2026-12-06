package work.igor.clavier.noyau

/*
 * Croquis 73 — la dictée, par la voix d'Igor. Le clavier n'a NI micro NI Internet : c'est l'application Igor qui
 * écoute le micro et qui envoie la voix au site d'Igor (route signée `POST /site/app/igor/stt`, déjà en place côté
 * serveur), puis renvoie le texte au clavier. Ici, on ne garde que :
 *  - les bornes de l'audio avant l'envoi (le site accepte 8 Mo ; on borne aussi la durée) ;
 *  - l'état de la dictée, pour la vue (repos, écoute, transcription, texte provisoire, erreur).
 *
 * Rien ici ne touche le réseau ni le micro : ce sont des règles pures, essayées sur la JVM.
 */

object BornesDictee {
    /** Le site accepte 8 Mo (VOICE_LIMIT) ; on garde une marge. */
    const val MAX_OCTETS = 7 * 1024 * 1024
    /** Au-delà, on arrête d'enregistrer et on envoie ce qu'on a (une phrase, pas un monologue). */
    const val MAX_SECONDES = 30.0
    /** En deçà, il n'y a rien à transcrire (un toucher par mégarde). */
    const val MIN_SECONDES = 0.3

    sealed interface Verdict {
        data object Ok : Verdict
        data object Vide : Verdict
        data object TropLong : Verdict
        data object TropGros : Verdict
    }

    /** Dit si un enregistrement peut partir. [secondes] et [octets] sont mesurés par l'application Igor. */
    fun verifie(secondes: Double, octets: Int): Verdict = when {
        octets <= 0 || secondes < MIN_SECONDES -> Verdict.Vide
        octets > MAX_OCTETS -> Verdict.TropGros
        secondes > MAX_SECONDES -> Verdict.TropLong
        else -> Verdict.Ok
    }

    /** Faut-il arrêter d'enregistrer maintenant (durée ou taille atteinte) ? */
    fun doitArreter(secondes: Double, octets: Int): Boolean = secondes >= MAX_SECONDES || octets >= MAX_OCTETS
}

/** L'état de la dictée, pour la vue. La même hauteur que les touches : l'application ne saute pas (planche 2, état 5). */
sealed interface EtatDictee {
    /** Hors ligne, ou champ de mot de passe : le micro est grisé, la dictée refusée. */
    data object Indisponible : EtatDictee
    data object Repos : EtatDictee
    data object Ecoute : EtatDictee
    data object Transcription : EtatDictee
    /** Le texte provisoire s'écrit en gris dans le champ tant qu'il n'est pas confirmé. */
    data class Provisoire(val texte: String) : EtatDictee
    data class Erreur(val phrase: String) : EtatDictee
}
