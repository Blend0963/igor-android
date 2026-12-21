package work.igor.telephone.meteo

/*
 * Croquis 166, famille A3 « Doux » (choix de l'utilisateur, 21 décembre 2026) : volumes en dégradés, halos du soleil
 * et de la lune, gouttes en larmes. Deux variantes choisies par la taille : **mini sous 32 dp**, riche au-dessus.
 * Les dessins viennent des SVG du croquis ([PictosDouxDonnees], fabriqué par `telephone/outils/pictos_doux.py`) ; ce
 * fichier ne fait que les décrire et choisir. Immobiles sur le téléphone comme sur le widget. Pur (aucun Android).
 */

/** Un arrêt de dégradé : sa position (0 à 1) et sa couleur ARGB (l'opacité de l'arrêt comprise). */
data class ArretDoux(val position: Float, val argb: Long)

/** Une peinture : unie, ou un dégradé posé en fractions de la boîte de la forme (`objectBoundingBox` du SVG). */
sealed interface PeintureDoux {
    data class Uni(val argb: Long) : PeintureDoux
    data class Lineaire(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val arrets: List<ArretDoux>) : PeintureDoux
    data class Radiale(val cx: Float, val cy: Float, val r: Float, val arrets: List<ArretDoux>) : PeintureDoux
}

/** Ce qui est tracé, dans le repère 64 × 64 du croquis. */
sealed interface TraceDoux {
    data class Cercle(val cx: Float, val cy: Float, val r: Float) : TraceDoux
    /** Un chemin SVG (`d`). */
    data class Chemin(val d: String) : TraceDoux
}

/** Une forme : son tracé, son remplissage et son trait, son opacité, et le déplacement puis l'échelle de son groupe. */
data class FormeDoux(
    val trace: TraceDoux, val remplissage: PeintureDoux? = null, val trait: PeintureDoux? = null, val epaisseur: Float = 0f,
    val opacite: Float = 1f, val tx: Float = 0f, val ty: Float = 0f, val echelle: Float = 1f,
)

object PictosDoux {
    /** Le repère des dessins. */
    const val COTE = 64f
    /** Sous cette taille (dp), la variante mini : traits plus épais, rien de fin qui disparaîtrait. */
    const val MINI_SOUS_DP = 32f

    fun mini(tailleDp: Float): Boolean = tailleDp < MINI_SOUS_DP

    /** Les formes à tracer pour [sorte] à [tailleDp]. */
    fun formes(sorte: SorteCiel, tailleDp: Float): List<FormeDoux> =
        (if (mini(tailleDp)) PictosDouxDonnees.minis else PictosDouxDonnees.riches)[sorte].orEmpty()

    /** Toutes les couleurs (RGB, sans l'opacité) qu'une forme emploie, pour les essais. */
    fun couleurs(f: FormeDoux): List<Long> = listOfNotNull(f.remplissage, f.trait).flatMap { p ->
        when (p) {
            is PeintureDoux.Uni -> listOf(p.argb)
            is PeintureDoux.Lineaire -> p.arrets.map { it.argb }
            is PeintureDoux.Radiale -> p.arrets.map { it.argb }
        }
    }
}
