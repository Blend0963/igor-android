package work.igor.telephone

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import android.content.Context
import android.provider.Settings
import work.igor.voiture.ecrans.parler.SpecPaupiere
import kotlin.math.max

/*
 * Croquis 74, 2.1 « La fente », la fin sur le téléphone : la paupière de l'œil du volet « Demander à Igor » se ferme,
 * le trait rouge descend vers le bas et devient (en gris) la barre de geste, puis s'efface. Le volet (une fenêtre à
 * part) ne peut pas dessiner dans la barre de geste elle-même : le trait ne fait que l'y rejoindre avant de se fermer.
 * Les durées sont partagées avec l'autoradio ([SpecPaupiere]). Non essayé sur un vrai téléphone.
 */

/** Où est l'œil du volet au départ (fractions de l'écran) : en haut à gauche de la feuille. */
private const val OEIL_X = 0.14f
private const val OEIL_Y = 0.42f
private const val OEIL_D = 92f // dp

/**
 * L'image de la fin du volet à l'instant [ms]. [oeil] : le centre de l'œil du volet au départ (en pixels, dans ce
 * dessin) et [diametre] son diamètre ; sans eux, la place des croquis (en haut à gauche de la feuille).
 */
@Composable
fun FinVolet(ms: Long, reduit: Boolean = false, modifier: Modifier = Modifier, oeil: Offset? = null, diametre: Dp = OEIL_D.dp) {
    Canvas(modifier.fillMaxSize()) { dessine(ms, reduit, oeil, diametre.toPx()) }
}

private fun DrawScope.dessine(ms: Long, reduit: Boolean, oeil: Offset?, d: Float) {
    val ex0 = oeil?.x ?: (size.width * OEIL_X)
    val ey0 = oeil?.y ?: (size.height * OEIL_Y)
    if (reduit) { oeilTrait(ex0, ey0, d, lid = 0f, fente = 1f, couleur = IgorColors.rouge, alpha = 1f - smooth(ms.toFloat() / SpecPaupiere.REDUIT_DUREE)); return }
    val ferme = 1f - SpecPaupiere.fermeture(ms) // 1 ouvert → 0 fermé
    val g = SpecPaupiere.descente(ms)
    val largeurBarre = 124f.dp.toPx() / (d * 1.24f)
    val ex = lerp(ex0, size.width / 2, g)
    val ey = lerp(ey0, size.height - 11f.dp.toPx(), g)
    val couleur = melange(IgorColors.rouge, Color(0xFF8D8D8D), g)
    oeilTrait(ex, ey, d, ferme, lerp(1f, largeurBarre, g), couleur, SpecPaupiere.opaciteVolet(ms))
}

/** L'œil du téléphone qui se ferme : ouvert (anneau + pupille), ou un trait quand [lid] < 0,04. */
private fun DrawScope.oeilTrait(cx: Float, cy: Float, d: Float, lid: Float, fente: Float, couleur: Color, alpha: Float) {
    if (alpha <= 0.01f) return
    if (lid < 0.04f) {
        val ep = max(2f.dp.toPx(), d * 0.08f)
        val w = d * 1.24f * fente.coerceIn(0f, 1f)
        drawRoundRect(couleur.copy(alpha = alpha), topLeft = Offset(cx - w / 2, cy - ep / 2), size = Size(w, ep), cornerRadius = androidx.compose.ui.geometry.CornerRadius(ep / 2))
        return
    }
    val ry = max(0.3f, d * 0.5f * lid)
    val forme = Path().apply { addOval(Rect(Offset(cx - d / 2, cy - ry), Size(d, ry * 2))) }
    val ring = d * 0.14f
    clipPath(forme) {
        drawCircle(couleur.copy(alpha = alpha), radius = d / 2 - ring / 2, center = Offset(cx, cy), style = Stroke(ring))
        drawCircle(couleur.copy(alpha = alpha), radius = d * 0.18f, center = Offset(cx, cy))
    }
}

private fun smooth(k: Float): Float { val c = k.coerceIn(0f, 1f); return c * c * (3 - 2 * c) }
private fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k.coerceIn(0f, 1f)
private fun melange(a: Color, b: Color, k: Float): Color {
    val c = k.coerceIn(0f, 1f)
    return Color(a.red + (b.red - a.red) * c, a.green + (b.green - a.green) * c, a.blue + (b.blue - a.blue) * c, 1f)
}

/**
 * L'orchestrateur : joue la fin, puis [onFini] (le volet se referme). [onAvance] reçoit le temps écoulé à chaque image
 * (le volet s'efface pendant que le trait descend).
 */
@Composable
fun FinVoletOverlay(
    reduit: Boolean = false, onFini: () -> Unit = {}, modifier: Modifier = Modifier,
    oeil: Offset? = null, diametre: Dp = OEIL_D.dp, onAvance: (Long) -> Unit = {},
) {
    val t0 = remember { System.currentTimeMillis() }
    var ms by remember { mutableLongStateOf(0L) }
    var fini by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val fin = if (reduit) SpecPaupiere.REDUIT_DUREE else SpecPaupiere.VOLET_FIN
        while (!fini) {
            withFrameMillis { ms = System.currentTimeMillis() - t0 }
            onAvance(ms)
            if (ms >= fin) { fini = true; onFini() }
        }
    }
    if (!fini) FinVolet(ms, reduit, modifier, oeil, diametre)
}

/** « Supprimer les animations » d'Android (échelle des animations à zéro) : les mouvements sont réduits. */
internal fun mouvementsReduits(ctx: Context): Boolean =
    runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
