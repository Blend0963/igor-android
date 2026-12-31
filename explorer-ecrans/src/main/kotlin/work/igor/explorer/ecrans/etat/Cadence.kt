package work.igor.explorer.ecrans.etat

/** Le rythme de la flèche et de la carte, le même sur un écran à 60, 90 ou 120 Hz. */
object Cadence {
    const val IMAGES = 30
    /** Un peu moins de 33 ms : l'horloge de l'écran n'est pas exacte, et 34 ms ferait tomber à 20 images à 60 Hz. */
    private const val PAS_NS = 30_000_000L

    /** Cette image ([nanos], l'horloge de l'écran) est-elle à dessiner, la dernière l'ayant été à [derniere] ? */
    fun passe(derniere: Long, nanos: Long): Boolean = nanos - derniere >= PAS_NS || nanos < derniere
}
