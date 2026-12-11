package work.igor.telephone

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
    val fond = Color(0xFF131211)
    val carte = Color(0xFF1B1A18)
    val carte2 = Color(0xFF22201E)
    val trait = Color(0xFF2C2A27)
    val texte = Color(0xFFECE7DE)
    val pale = Color(0xFF9A948A)
    val sourd = Color(0xFF6B665E)
    val rouge = Color(0xFFE0372F)
    val ambre = Color(0xFFE2A94A)
    /** Les essais (le mode essai de « Musique entendue »), comme sur l'autoradio. */
    val cyan = Color(0xFF59D0E0)
    /** Les alertes du widget vivant et la vigilance orange (croquis 97, 98). */
    val orange = Color(0xFFE8833A)
    /** La nuit calme du widget vivant (croquis 98). */
    val vert = Color(0xFF5CC28F)
}

val Barlow = FontFamily(
    Font(R.font.barlow_light, FontWeight.Light),
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
)

/** The eye: a red ring and its pupil. The only red thing on the screen. */
@Composable
fun Eye(size: Dp = 44.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val ring = this.size.minDimension * 0.14f
        drawCircle(IgorColors.rouge, radius = this.size.minDimension / 2 - ring / 2, style = Stroke(ring))
        drawCircle(IgorColors.rouge, radius = this.size.minDimension * 0.18f)
    }
}
