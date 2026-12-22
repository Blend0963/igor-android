package work.igor.commun.theme

/**
 * Le flou du verre posé sur la carte (croquis 175 : « backdrop-filter: blur(18px) saturate(1.4) »), sur une image
 * RÉDUITE de la carte : un flou de boîte en trois passes (proche d'un flou gaussien), puis la saturation. Du Kotlin
 * pur, sur un tableau de pixels ARGB : il tourne dès Android 8, hors du fil principal, sans rien allouer par image
 * (les tampons sont ceux de l'objet, faits une fois pour une taille).
 *
 * Les bords répètent leur dernier pixel (rien ne passe d'un bord à l'autre) ; la sortie est toujours opaque.
 * Un objet ne sert qu'à un fil à la fois.
 */
class Flou(val largeur: Int, val hauteur: Int) {
    init { require(largeur > 0 && hauteur > 0) { "une image non vide" } }

    // Les trois canaux, en virgule fixe (6 bits après la virgule : les trois passes n'usent pas la lumière).
    private val rouge = IntArray(largeur * hauteur)
    private val vert = IntArray(largeur * hauteur)
    private val bleu = IntArray(largeur * hauteur)
    private val ligne = IntArray(maxOf(largeur, hauteur))

    /**
     * Floute [pixels] (ARGB, [largeur] × [hauteur], ligne par ligne) sur place : trois passes de boîte de [rayon] pixels
     * dans chaque sens, puis la [saturation] (1 : inchangée ; 1,4 : celle du croquis).
     */
    fun floute(pixels: IntArray, rayon: Int, saturation: Float = SATURATION) {
        require(pixels.size >= largeur * hauteur) { "le tableau est plus petit que l'image" }
        require(rayon >= 0) { "un rayon positif" }
        val n = largeur * hauteur
        for (i in 0 until n) {
            val p = pixels[i]
            rouge[i] = (p shr 16 and 0xFF) shl BITS; vert[i] = (p shr 8 and 0xFF) shl BITS; bleu[i] = (p and 0xFF) shl BITS
        }
        if (rayon > 0) for (canal in 0 until 3) {
            val c = when (canal) { 0 -> rouge; 1 -> vert; else -> bleu }
            repeat(PASSES) {
                for (y in 0 until hauteur) boite(c, y * largeur, 1, largeur, rayon)
                for (x in 0 until largeur) boite(c, x, largeur, hauteur, rayon)
            }
        }
        val s = (saturation * 256).toInt()
        val demi = 1 shl (BITS - 1)
        for (i in 0 until n) {
            var r = (rouge[i] + demi) shr BITS; var v = (vert[i] + demi) shr BITS; var b = (bleu[i] + demi) shr BITS
            if (s != 256) {
                // La matrice de « saturate » : chaque canal s'écarte du gris (la luminance) de la couleur.
                val gris = (54 * r + 183 * v + 19 * b) shr 8
                r = (gris + ((r - gris) * s shr 8)).coerceIn(0, 255)
                v = (gris + ((v - gris) * s shr 8)).coerceIn(0, 255)
                b = (gris + ((b - gris) * s shr 8)).coerceIn(0, 255)
            }
            pixels[i] = OPAQUE or (r shl 16) or (v shl 8) or b
        }
    }

    /** Une passe de boîte sur une rangée de [c] : [n] valeurs depuis [debut], de [pas] en [pas] ; les bords se répètent. */
    private fun boite(c: IntArray, debut: Int, pas: Int, n: Int, rayon: Int) {
        val fenetre = 2 * rayon + 1
        for (i in 0 until n) ligne[i] = c[debut + i * pas]
        var somme = 0
        for (k in -rayon..rayon) somme += ligne[k.coerceIn(0, n - 1)]
        val demi = fenetre / 2
        for (i in 0 until n) {
            c[debut + i * pas] = (somme + demi) / fenetre
            somme += ligne[(i + rayon + 1).coerceAtMost(n - 1)] - ligne[(i - rayon).coerceAtLeast(0)]
        }
    }

    companion object {
        /** La saturation du verre du croquis 175. */
        const val SATURATION = 1.4f
        private const val PASSES = 3
        private const val BITS = 6
        private const val OPAQUE = 0xFF shl 24

        /**
         * Le rayon de boîte dont trois passes valent un flou gaussien d'écart-type [sigma] (en pixels de l'image réduite) :
         * la variance de trois boîtes de largeur w est (w² - 1) / 4.
         */
        fun rayonPour(sigma: Double): Int {
            if (sigma <= 0.0) return 0
            val w = kotlin.math.sqrt(4 * sigma * sigma + 1)
            return Math.round((w - 1) / 2).toInt().coerceAtLeast(0)
        }
    }
}
