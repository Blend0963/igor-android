package work.igor.voiture.ecrans.demarrage

/*
 * Le son du démarrage de l'autoradio (croquis 74, choix de l'utilisateur) : coupé par défaut ; un réglage l'allume,
 * mais jamais par-dessus la musique en cours (radio, Bluetooth, un lecteur). Il passerait par la sortie média de
 * l'autoradio, donc il ne doit se jouer que si rien d'autre ne joue.
 *
 * Pur : la décision (jouer, ou non) s'essaie sur la JVM. La vraie lecture lit `AudioManager.isMusicActive`.
 */
object ReglesSonDemarrage {
    /** Vrai seulement si le réglage est allumé et que rien ne joue déjà sur la sortie média. */
    fun doitJouer(sonAllume: Boolean, musiqueEnCours: Boolean): Boolean = sonAllume && !musiqueEnCours
}
