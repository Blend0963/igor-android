package work.igor.telephone

import work.igor.theme.Lettres
import work.igor.theme.Teintes
import work.igor.theme.melange
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Igor's palette and letters, as on the site (croquis 40, 46, 50). */
object IgorColors {
    // Le thème « verre fumé » (croquis 172) : les valeurs viennent du socle (theme-ecrans, ThemeIgor).
    val fond = Teintes.fond[1]
    val carte = Teintes.verreBas
    val carte2 = Teintes.verreHaut
    val trait = melange(Color.White, Teintes.verreHaut, 0.075f)
    val texte = Teintes.texte
    val pale = Teintes.pale
    val sourd = Teintes.sourd
    val rouge = Teintes.rouge
    val ambre = Teintes.ambre
    /** Les essais (le mode essai de « Musique entendue »), comme sur l'autoradio. */
    val cyan = Teintes.sarcelle
    /** Les alertes du widget vivant et la vigilance orange (croquis 97, 98). */
    val orange = Teintes.orange
    /** La nuit calme du widget vivant (croquis 98). */
    val vert = Teintes.vert
    val bleu = Teintes.bleu
    val violet = Teintes.violet
}

val Barlow = Lettres.barlow

/** L'œil de la barre de saisie (croquis 172) : un disque rouge, son anneau blanc et sa pupille blanche. */
@Composable
fun EyePlein(size: Dp = 42.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 42f
        drawCircle(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFEF4049), Color(0xFFD42630))))
        drawCircle(Color.White, radius = 12.5f * u, style = Stroke(2f * u))
        drawCircle(Color.White, radius = 6.5f * u)
    }
}

/** The eye: a red ring and its pupil. The only red thing on the screen. */
@Composable
fun Eye(size: Dp = 44.dp, modifier: Modifier = Modifier, trait: Dp? = null, pupille: Dp? = null, couleur: Color = IgorColors.rouge) {
    // [trait] et [pupille] (son diamètre) : les mesures exactes du croquis 172, là où il les donne.
    Canvas(modifier.size(size)) {
        val ring = trait?.toPx() ?: (this.size.minDimension * 0.14f)
        drawCircle(couleur, radius = this.size.minDimension / 2 - ring / 2, style = Stroke(ring))
        drawCircle(couleur, radius = pupille?.let { it.toPx() / 2 } ?: (this.size.minDimension * 0.18f))
    }
}
