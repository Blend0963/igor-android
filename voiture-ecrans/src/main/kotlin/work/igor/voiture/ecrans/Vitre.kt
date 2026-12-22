package work.igor.voiture.ecrans

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import work.igor.voiture.ecrans.parler.PalierVitre
import work.igor.voiture.ecrans.parler.SpecEcouteAutoradio
import work.igor.voiture.ecrans.parler.ValeursVitre

/**
 * La vitre de « Parler à Igor » (croquis 170, V1 et VC) : ce qui passe derrière est flouté (Android 12 et plus) ou
 * voilé, désaturé et reculé (Android 10 et 11). [progres] et [lanceurs] vont de 0 à 1, lus au dessin seulement (rien
 * n'est recomposé à chaque image). Les cartes qui restent nettes (la vitesse, la manœuvre en guidage) ne prennent pas
 * [sousVitre] ; tout le reste la prend.
 */
class Vitre(val palier: PalierVitre, val valeurs: ValeursVitre, val progres: () -> Float, val lanceurs: () -> Float)

/** La vitre en cours, posée par l'hôte pendant « Parler à Igor » ; null : rien derrière une vitre. */
val LocalVitre = staticCompositionLocalOf<Vitre?> { null }

/** Ce que la zone de la voix sait de l'écran : en roulant, manœuvre proche, le nombre de tuiles, et où dire « Arrêté ». */
class ContexteEcoute(
    val enRoulant: Boolean = true, val manoeuvreProche: Boolean = false, val tuiles: Int = 8, val mouvementsReduits: Boolean = false,
    /** La zone est rentrée ; [mot] : « Arrêté » ou « Annulé » à laisser 1,5 s dans la tuile, null sinon. */
    val onFin: (String?) -> Unit = {},
)

val LocalContexteEcoute = staticCompositionLocalOf { ContexteEcoute() }

/** « Arrêté » ou « Annulé », laissé 1,5 s dans la tuile « Parler à Igor » une fois la zone rentrée ; null : son nom. */
val LocalMotParler = androidx.compose.runtime.compositionLocalOf<String?> { null }

/**
 * La lueur de la zone d'écoute (« 0 −18px 40px −18px » du croquis 175), que l'hôte dessine SOUS les cartes de la page :
 * elle ne se voit que dans les vides entre elles, comme au croquis. La zone dit où elle est ([zone]) et sa couleur
 * ([couleur] ; null : pas de lueur, quand Igor répond) ; sans hôte (une capture de la zone seule) elle la dessine elle-même.
 */
class HaloParler {
    var zone: androidx.compose.ui.layout.LayoutCoordinates? = null
    var sous: androidx.compose.ui.layout.LayoutCoordinates? = null
    var tic by androidx.compose.runtime.mutableIntStateOf(0)
    var couleur by androidx.compose.runtime.mutableStateOf<Color?>(null)
    var opacite: () -> Float = { 1f }
    /** Ce que la zone prend de plus que la rangée des lanceurs (la réponse sur un rang : 16) : la page Route se retire d'autant. */
    var reserve by androidx.compose.runtime.mutableStateOf(0.dp)
}

val LocalHaloParler = staticCompositionLocalOf<HaloParler?> { null }

/** Le calque de l'hôte, posé avant la page : la lueur de la zone d'écoute, à sa place. */
fun Modifier.haloParler(h: HaloParler): Modifier = this
    .onGloballyPositioned { h.sous = it; h.tic++ }
    .drawWithContent {
        drawContent()
        h.tic
        val c = h.couleur ?: return@drawWithContent
        val z = h.zone?.takeIf { it.isAttached } ?: return@drawWithContent
        val s = h.sous?.takeIf { it.isAttached } ?: return@drawWithContent
        val r = s.localBoundingBoxOf(z, clipBounds = false)
        val a = h.opacite().coerceIn(0f, 1f)
        if (a <= 0f || r.isEmpty) return@drawWithContent
        inset(r.left, r.top, size.width - r.right, size.height - r.bottom) {
            ombreCss(c.copy(alpha = 0.55f * a), 20.dp.toPx(), 0f, -18.dp.toPx(), 40.dp.toPx(), -18.dp.toPx())
        }
    }

/** Passe derrière la vitre en cours (s'il y en a une). */
@Composable
fun Modifier.sousVitre(): Modifier = sousVitre(LocalVitre.current)

fun Modifier.sousVitre(v: Vitre?): Modifier {
    if (v == null) return this
    val k = v.valeurs
    // Le calque déborde de 16 dp autour de ce qu'il voile : les ombres des cartes y finissent en fondu, comme le
    // bord d'un « filter: blur » du croquis 175, au lieu d'être coupées net au bord du calque.
    return this.layout { m, c ->
        val d = BORD_VITRE.roundToPx()
        val p = m.measure(androidx.compose.ui.unit.Constraints(
            minWidth = if (c.hasBoundedWidth) c.minWidth + 2 * d else c.minWidth, maxWidth = if (c.hasBoundedWidth) c.maxWidth + 2 * d else c.maxWidth,
            minHeight = if (c.hasBoundedHeight) c.minHeight + 2 * d else c.minHeight, maxHeight = if (c.hasBoundedHeight) c.maxHeight + 2 * d else c.maxHeight,
        ))
        layout((p.width - 2 * d).coerceAtLeast(0), (p.height - 2 * d).coerceAtLeast(0)) { p.place(-d, -d) }
    }.graphicsLayer {
        val p = v.progres().coerceIn(0f, 1f)
        val r = 1f - (1f - k.recul) * p
        scaleX = r; scaleY = r
        renderEffect = if (v.palier == PalierVitre.Flou && Build.VERSION.SDK_INT >= 31 && p > 0.01f && k.flouDp > 0f) {
            val px = k.flouDp * p * density
            BlurEffect(px, px, TileMode.Decal)
        } else null
    }.drawWithContent {
        val p = v.progres().coerceIn(0f, 1f)
        if (p <= 0f) { drawContent(); return@drawWithContent }
        // Le voile assombrit ce qui est peint, et rien d'autre (« brightness » du croquis 175) : pas de rectangle
        // sombre autour des cartes.
        val clair = 1f - k.voile * p
        val m = ColorMatrix().apply { setToSaturation(1f - (1f - k.saturation) * p) }
        for (i in 0 until 15) m.values[i] *= clair
        val paint = Paint().apply { colorFilter = ColorFilter.colorMatrix(m) }
        drawIntoCanvas { c -> c.saveLayer(Rect(0f, 0f, size.width, size.height), paint); drawContent(); c.restore() }
    }.padding(BORD_VITRE)
}

private val BORD_VITRE = 16.dp

/** Les lanceurs du bas se dissolvent (fondu, ils descendent, floutés au vrai flou). */
@Composable
fun Modifier.dissous(): Modifier {
    val v = LocalVitre.current ?: return this
    return this.graphicsLayer {
        val p = v.lanceurs().coerceIn(0f, 1f)
        alpha = 1f - p
        translationY = SpecEcouteAutoradio.LANCEURS_DESCENTE_DP * density * p
        renderEffect = if (v.palier == PalierVitre.Flou && Build.VERSION.SDK_INT >= 31 && p > 0.01f) {
            val px = SpecEcouteAutoradio.LANCEURS_FLOU_DP * p * density
            BlurEffect(px, px, TileMode.Clamp)
        } else null
    }
}
