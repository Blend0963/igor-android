package work.igor.explorer.ecrans.etat

/** Le rythme de la flèche et de la carte, le même sur un écran à 60, 90 ou 120 Hz. */
object Cadence {
    const val IMAGES = 30

    /**
     * Cette image ([nanos], l'horloge de l'écran) est-elle à dessiner, la dernière l'ayant été à [derniere] ? Un peu moins
     * que la durée exacte d'une image : l'horloge de l'écran ne l'est pas non plus, et 34 ms ferait tomber 30 images à 20.
     */
    fun passe(derniere: Long, nanos: Long, images: Int = IMAGES): Boolean = nanos - derniere >= 900_000_000L / images || nanos < derniere
}

/** Ce que la carte peut dépenser. [images] : par seconde ; [ombres] : celles des bâtiments, qui font dessiner la ville deux fois. */
enum class Allure(val images: Int, val ombres: Boolean) {
    /** Explorer en main. */
    PLEINE(120, true),
    /** L'écran déporté, allumé tout le trajet. */
    TRAJET(Cadence.IMAGES, true),
    /** L'écran déporté, la batterie qui baisse ou le téléphone qui chauffe (ChargeTelephone). */
    SOBRE(20, false);

    companion object {
        fun de(deporte: Boolean, sobre: Boolean) = if (!deporte) PLEINE else if (sobre) SOBRE else TRAJET
    }
}
