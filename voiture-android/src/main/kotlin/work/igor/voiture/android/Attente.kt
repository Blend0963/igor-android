package work.igor.voiture.android

/** Les attentes de la voiture (millisecondes), reprises de l'ancienne application OBD. */
object Attente {
    private val RECONNEXION = listOf(5_000L, 10_000L, 30_000L, 60_000L)

    /** Le calculateur ne répond pas (contact coupé) : on ne le harcèle pas, 5, 10, 30 puis 60 s, selon le nombre d'échecs de suite déjà subis. */
    fun reconnexion(echecs: Int): Long = RECONNEXION[echecs.coerceIn(0, RECONNEXION.lastIndex)]

    private val BLUETOOTH = listOf(3_000L, 5_000L, 10_000L, 15_000L)

    /** Adaptateur injoignable : il est toujours dans la voiture, on insiste de près (3, 5, 10 puis 15 s, sans fin). */
    fun bluetooth(echecs: Int): Long = BLUETOOTH[echecs.coerceIn(0, BLUETOOTH.lastIndex)]

    /** L'alternateur charge : le moteur tourne. Une batterie au repos est entre 12,2 et 12,8 V. */
    const val TENSION_MOTEUR = 13.3
    /** Juste après le démarrage de l'autoradio, le moteur n'est souvent pas encore lancé : on regarde souvent. */
    const val FENETRE_DEPART_MS = 10 * 60_000L
    const val MOTEUR_DEPART_MS = 20_000L
    const val MOTEUR_MS = 2 * 60_000L

    /** Moteur coupé : nouvelle lecture de la tension dans 20 s pendant les 10 premières minutes, puis toutes les 2 min. */
    fun moteur(depuisLeDepartMs: Long): Long = if (depuisLeDepartMs < FENETRE_DEPART_MS) MOTEUR_DEPART_MS else MOTEUR_MS

    const val FILE_MS = 5 * 60_000L

    /** La file : toutes les 5 min tant qu'il reste quelque chose ; après un échec, de 5 s à 5 min en doublant. */
    fun file(echecs: Int): Long = if (echecs <= 0) FILE_MS else (5_000L shl (echecs - 1).coerceAtMost(10)).coerceAtMost(FILE_MS)
}
