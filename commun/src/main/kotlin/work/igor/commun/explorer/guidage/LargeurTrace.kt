package work.igor.commun.explorer.guidage

import kotlin.math.pow

/**
 * La largeur du tracé de l'itinéraire selon le zoom, pour qu'il épouse la route (12 décembre) : un peu plus fin de loin (lisible en vue
 * d'ensemble), puis deux fois plus large à chaque zoom de 16 à 19, comme la chaussée dessinée par la carte. Les autres lignes
 * (transports, sentiers, tracés gardés) gardent leur largeur fixe.
 */
object LargeurTrace {
    private val PALIERS = listOf(10.0, 14.0, 16.0, 17.0, 18.0, 19.0)

    /** Le multiple de la largeur de la ligne à ce zoom. */
    fun facteur(zoom: Double): Double = when {
        zoom <= 10.0 -> 0.8
        zoom < 16.0 -> 0.8 + (0.9 - 0.8) * (zoom - 10.0) / 6.0
        else -> 0.9 * 2.0.pow(zoom.coerceAtMost(19.0) - 16.0)
    }

    /**
     * L'expression de « line-width » pour Mapbox : le zoom en tête (le moteur l'exige), à chaque palier la largeur de
     * la ligne fois [multiple] (2,2 pour le halo), fois [facteur] si la ligne a « echelle » vrai.
     */
    fun expression(multiple: Double = 1.0): String {
        fun nombre(x: Double) = if (x == Math.rint(x)) x.toLong().toString() else "%.4f".format(java.util.Locale.ROOT, x).trimEnd('0').trimEnd('.')
        val paliers = PALIERS.joinToString(",") { z ->
            "${nombre(z)},[\"case\",[\"==\",[\"get\",\"echelle\"],true],[\"*\",[\"get\",\"largeur\"],${nombre(facteur(z) * multiple)}],[\"*\",[\"get\",\"largeur\"],${nombre(multiple)}]]"
        }
        return "[\"interpolate\",[\"linear\"],[\"zoom\"],$paliers]"
    }
}
