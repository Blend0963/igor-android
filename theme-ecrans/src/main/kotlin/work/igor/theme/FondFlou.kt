package work.igor.theme

import android.content.Context
import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.commun.theme.PalierVerre
import work.igor.commun.theme.ReglePalier
import work.igor.commun.theme.VerreAssistant

/** Ce que CET appareil sait flouter dans une fenêtre d'Igor ([ReglePalier]) : lu une fois, en fabriquant un vrai effet. */
object CapaciteFlou {
    val dessin: PalierVerre by lazy(LazyThreadSafetyMode.PUBLICATION) {
        ReglePalier.dessin(Build.VERSION.SDK_INT) {
            Class.forName("android.graphics.RenderEffect")
            Sonde31.effet()
        }
    }

    /** Le flou ENTRE fenêtres, à l'instant : le système le coupe en économie d'énergie. */
    fun fenetres(ctx: Context): PalierVerre = ReglePalier.fenetres(Build.VERSION.SDK_INT) { Sonde31.entreFenetres(ctx) }

    /** Prévient [dis] à chaque changement du flou entre fenêtres ; rend de quoi arrêter. Une erreur : aucun changement annoncé. */
    fun suis(ctx: Context, dis: (PalierVerre) -> Unit): () -> Unit {
        if (Build.VERSION.SDK_INT < ReglePalier.API_FLOU) return {}
        return try { Sonde31.suis(ctx, dis) } catch (_: Throwable) { {} }
    }
}

/** Le palier du dessin en cours : celui de l'appareil ; les captures le fixent. */
val LocalPalierDessin = compositionLocalOf { CapaciteFlou.dessin }

/** À part : sa classe n'est chargée que si la sonde est lancée (elle nomme une classe absente avant Android 12). */
@android.annotation.TargetApi(31)
private object Sonde31 {
    fun effet(): Boolean { android.graphics.RenderEffect.createBlurEffect(2f, 2f, android.graphics.Shader.TileMode.CLAMP); return true }
    fun entreFenetres(ctx: Context): Boolean = ctx.getSystemService(WindowManager::class.java).isCrossWindowBlurEnabled
    fun suis(ctx: Context, dis: (PalierVerre) -> Unit): () -> Unit {
        val wm = ctx.getSystemService(WindowManager::class.java)
        val ecoute = java.util.function.Consumer<Boolean> { dis(if (it) PalierVerre.Flou else PalierVerre.Plein) }
        wm.addCrossWindowBlurEnabledListener(ecoute)
        return { runCatching { wm.removeCrossWindowBlurEnabledListener(ecoute) } }
    }
}

/**
 * L'écran posé derrière un encart flottant, gardé tel qu'il est dessiné pour être flouté sous l'encart (croquis 183).
 * Rien n'est recopié en image ni redessiné en boucle : l'encart relit le même dessin, qui ne change que si l'écran change.
 */
class FondFlou internal constructor(internal val calque: GraphicsLayer) {
    internal var origine by mutableStateOf(Offset.Zero)
}

/** Le fond à flouter pour les encarts flottants ; null : pas de flou possible ici, l'encart est plein. Ne se donne QU'À ce qui est par-dessus. */
val LocalFondFlou = staticCompositionLocalOf<FondFlou?> { null }

/** Le fond à flouter, si un encart en a besoin ([voulu]) et si l'appareil sait le faire ; sinon null, et rien n'est gardé. */
@Composable
fun rememberFondFlou(voulu: Boolean, palier: PalierVerre = LocalPalierDessin.current): FondFlou? {
    if (!voulu || palier != PalierVerre.Flou) return null
    val calque = rememberGraphicsLayer()
    return remember(calque) { FondFlou(calque) }
}

/** À poser sur l'écran qui passe derrière. */
fun Modifier.gardePourFlou(f: FondFlou?): Modifier = if (f == null) this else this
    .onGloballyPositioned { f.origine = it.positionInRoot() }
    .drawWithContent {
        f.calque.record { this@drawWithContent.drawContent() }
        drawLayer(f.calque)
    }

/** Le rayon du flou d'un encart, et la teinte fumée posée dessus : ceux de l'assistant. */
private val FLOU_ENCART = VerreAssistant.FLOU_DP.dp

/**
 * Le VERRE FLOTTANT : la pièce de tout ce qui se pose PAR-DESSUS un contenu (bandeau, encart de question, avis). Avec un
 * [LocalFondFlou], un verre fumé : l'écran flouté derrière lui, sous une teinte sombre. Sans lui, le même verre, plein : il
 * masque nettement ce qu'il recouvre. Dans les deux cas, le halo, le liseré teinté et l'ombre de la matière.
 */
fun Modifier.verreFlottant(rayon: Dp = 20.dp, couleur: Color, matiere: Matiere = Matiere.Igor): Modifier = composed {
    val fond = LocalFondFlou.current ?: return@composed verre(rayon, allume = couleur, matiere = matiere, dense = true)
    val flou = rememberGraphicsLayer()
    var ici by remember { mutableStateOf(Offset.Zero) }
    val forme = RoundedCornerShape(rayon)
    val teinte = Color(VerreAssistant.TEINTE).copy(alpha = VerreAssistant.OPACITE_FLOU)
    this
        .onGloballyPositioned { ici = it.positionInRoot() }
        .drawBehind { ombresVerre(rayon, couleur, matiere) }
        .clip(forme)
        .drawBehind {
            val r = FLOU_ENCART.toPx()
            flou.renderEffect = BlurEffect(r, r, TileMode.Clamp)
            val d = fond.origine - ici
            flou.record {
                drawRect(matiere.fond)
                translate(d.x, d.y) { drawLayer(fond.calque) }
            }
            drawRect(matiere.fond)
            drawLayer(flou)
            drawRect(teinte)
            plaqueVerre(couleur, matiere, dense = false)
        }
        .border(1.dp, couleur.copy(alpha = 0.42f), forme)
        .drawWithContent { drawContent(); refletVerre(rayon) }
}
