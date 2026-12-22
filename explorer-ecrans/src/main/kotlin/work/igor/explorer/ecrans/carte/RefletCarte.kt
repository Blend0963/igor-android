package work.igor.explorer.ecrans.carte

import android.graphics.Bitmap
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.ImageBitmap
import work.igor.commun.theme.Flou

/**
 * Le « reflet » de la carte (croquis 175 : le flou derrière le verre) : une copie RÉDUITE et déjà floutée de ce que la
 * carte montre à l'écran. Le verre posé sur la carte la redessine, agrandie, derrière son voile fumé : c'est le flou
 * de « backdrop-filter », sans effet de rendu (il tourne dès Android 8, et la carte Mapbox, une SurfaceView, n'est pas
 * vue par les flous d'Android). [largeurPx] × [hauteurPx] : la taille, en pixels de l'écran, de la zone que l'[image]
 * représente (toute la vue de la carte).
 */
class RefletCarte(val image: ImageBitmap, val largeurPx: Int, val hauteurPx: Int)

/** Les réglages communs du reflet (la carte factice et Mapbox font la même image). */
object Reflets {
    /** La réduction : l'image fait 1/8 de la vue dans chaque sens (64 fois moins de pixels). */
    const val REDUCTION = 8

    /** L'écart-type du flou du croquis (« blur(18px) »), en dp. */
    const val FLOU_DP = 18.0

    /** Le rayon de boîte (Flou) qui vaut le flou du croquis dans l'image réduite, pour un écran de [densite]. */
    fun rayon(densite: Float): Int = Flou.rayonPour(FLOU_DP * densite / REDUCTION).coerceAtLeast(1)

    /** Aucun reflet : la carte n'en donne pas (le verre se dessine sans flou). */
    val AUCUN: State<RefletCarte?> = mutableStateOf(null)

    /** Floute [image] sur place (flou du croquis, puis saturation) : [pixels] et [flou] sont à sa taille, réutilisés d'une fois sur l'autre. */
    fun floute(image: Bitmap, pixels: IntArray, flou: Flou, rayon: Int) {
        val l = image.width; val h = image.height
        image.getPixels(pixels, 0, l, 0, 0, l, h)
        flou.floute(pixels, rayon)
        image.setPixels(pixels, 0, l, 0, 0, l, h)
    }
}
