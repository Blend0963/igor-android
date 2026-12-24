package work.igor.commun.ecran

/**
 * Les mesures du croquis 205, dessiné sur un écran de 680 de large plié et de 1420 déplié : [unite] dit ce que vaut un point
 * du croquis, en dp, sur l'écran réel. Entre les deux formes (une fenêtre partagée, une tablette tenue comme un téléphone),
 * les pièces gardent une taille lisible et c'est la place libre qui change.
 */
object MesuresCroquis {
    const val LARGEUR_PLIE = 680f
    const val LARGEUR_DEPLIE = 1420f
    /** À partir de cette largeur (dp), l'objet passe à gauche et le reste à droite. */
    const val SEUIL_DEPLIE = 700f
    private const val MIN = 0.5f
    private const val MAX = 0.68f

    fun deplie(largeurDp: Float): Boolean = largeurDp >= SEUIL_DEPLIE
    fun unite(largeurDp: Float): Float = (largeurDp / if (deplie(largeurDp)) LARGEUR_DEPLIE else LARGEUR_PLIE).coerceIn(MIN, MAX)

    // La rangée d'onglets, la barre du bas (points du croquis).
    const val ONGLETS_HAUT = 44f
    const val ONGLETS_HAUTEUR = 92f
    const val BARRE_BAS = 26f
    const val BARRE_HAUTEUR = 108f

    /** Où doit aller la rangée d'onglets pour que le choisi soit à [bord] de la gauche : la somme de ce qui le précède. */
    fun defilement(largeurs: List<Float>, choisi: Int, ecart: Float): Float = largeurs.take(choisi.coerceAtLeast(0)).sum() + ecart * choisi.coerceAtLeast(0)
}
