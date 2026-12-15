package work.igor.commun

/**
 * Le haut-parleur d'un appel, côté décision (pure, essayée sur la JVM) : la route audio d'un appel s'établit en
 * retard, alors on réessaie quelques fois, tant que l'appel est actif. L'appel système reste dans le téléphone.
 */
object HautParleur {
    /** Quel appel système, selon la version d'Android (les autoradios annoncent parfois une version fausse : on s'en tient à `SDK_INT`). */
    enum class Methode {
        /** Android 12 et plus : `AudioManager.setCommunicationDevice` avec le haut-parleur intégré. */
        PeripheriqueDeCommunication,
        /** Avant : `AudioManager.isSpeakerphoneOn = true`. */
        DrapeauHautParleur,
    }

    fun methode(sdk: Int): Methode = if (sdk >= 31) Methode.PeripheriqueDeCommunication else Methode.DrapeauHautParleur

    /** Les essais, à 300 ms, 1 s, 2 s et 4 s après la prise de l'appel : l'attente avant chacun. */
    val ATTENTES_MS = listOf(300L, 700L, 1_000L, 2_000L)

    /** L'attente avant l'essai numéro [essai] (0, 1, …), ou null : on s'arrête (essais finis, ou appel terminé). */
    fun attenteAvant(essai: Int, appelActif: Boolean): Long? = if (appelActif) ATTENTES_MS.getOrNull(essai) else null
}
