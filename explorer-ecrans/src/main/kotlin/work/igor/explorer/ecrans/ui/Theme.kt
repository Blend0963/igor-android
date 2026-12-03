package work.igor.explorer.ecrans.ui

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
import work.igor.commun.explorer.PaletteExplorer
import work.igor.explorer.ecrans.R

/** Une couleur « #RRGGBB » de PaletteExplorer, pour Compose. */
fun hex(c: String, alpha: Float = 1f): Color {
    val v = c.removePrefix("#").toLong(16)
    return Color((v shr 16 and 0xFF).toInt(), (v shr 8 and 0xFF).toInt(), (v and 0xFF).toInt(), (alpha * 255).toInt())
}

/** La palette d'Igor (croquis 59), en couleurs Compose. */
object Couleurs {
    val fond = hex(PaletteExplorer.FOND)
    val carte = hex(PaletteExplorer.CARTE)
    /** Les éléments posés sur la carte : « #1B1A18F2 ». */
    val carteVoile = hex(PaletteExplorer.CARTE, 0xF2 / 255f)
    val carte2 = hex(PaletteExplorer.CARTE2)
    val trait = hex(PaletteExplorer.TRAIT)
    val texte = hex(PaletteExplorer.TEXTE)
    val pale = hex(PaletteExplorer.PALE)
    val sourd = hex(PaletteExplorer.SOURD)
    val rouge = hex(PaletteExplorer.ROUGE)
    val ambre = hex(PaletteExplorer.AMBRE)
    val vert = hex(PaletteExplorer.VERT)
    val bleu = hex(PaletteExplorer.BLEU)
    val violet = hex(PaletteExplorer.VIOLET)
    val cyan = hex(PaletteExplorer.CYAN)

    /** « color-mix(k p %, carte2) » du croquis : une tuile teintée. */
    fun teinte(k: Color, part: Float = 0.17f) = Color(
        red = k.red * part + carte2.red * (1 - part), green = k.green * part + carte2.green * (1 - part),
        blue = k.blue * part + carte2.blue * (1 - part), alpha = 1f,
    )
}

/** Barlow, la police d'Igor (Rubik n'est pas dans la maquette d'Explorer). */
val Barlow = FontFamily(
    Font(R.font.barlow_light, FontWeight.Light),
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
)

/** L'œil d'Igor : l'anneau rouge et sa pupille (même dessin que le croquis : anneau 36/256, pupille 46/256). */
@Composable
fun Oeil(taille: Dp = 20.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(taille)) {
        val s = size.minDimension
        drawCircle(Couleurs.rouge, radius = s * 105f / 256f, style = Stroke(s * 36f / 256f))
        drawCircle(Couleurs.rouge, radius = s * 46f / 256f)
    }
}
