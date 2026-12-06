package work.igor.voiture.ecrans.parler

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import work.igor.voiture.ecrans.Couleurs
import kotlin.math.max

/*
 * Croquis 74, 2.1 « La fente » : le dessin de l'œil à paupière de « Parler à Igor ». L'œil vivant (anneau, paupière,
 * pupille), le cercle pointillé du seuil, et les deux fins (autoradio : l'œil file et cligne ; téléphone : le trait
 * devient la barre de geste). Les durées sont dans [SpecPaupiere]. Rien n'a tourné sur le vrai autoradio.
 */

/** Où poser un œil : centre (ex, ey) et diamètre d. */
class PlaceOeil(val ex: Float, val ey: Float, val d: Float)

/**
 * L'œil vivant. [lid] : ouverture (0 = fermé, un trait ; 1 = grand ouvert) ; [fente] : largeur du trait quand fermé
 * (fraction) ; [pupille]/[px]/[py] : la pupille (fraction du diamètre) et son décalage ; [couleur] : rouge, ou l'ambre
 * de la paupière quand la voix est trop faible ; [alpha] ; [lueur] : une lueur rouge sous la pupille.
 */
fun DrawScope.oeilVivant(
    p: PlaceOeil, lid: Float, fente: Float = 1f, pupille: Float = 46f / 256f, px: Float = 0f, py: Float = 0f,
    couleur: Color = Couleurs.rouge, alpha: Float = 1f, lueur: Float = 0f,
) {
    val d = p.d
    if (alpha <= 0.01f || d < 1f) return
    if (lid < 0.04f) {
        // La paupière est close : un trait rouge (la fente).
        val ep = max(2f.dp.toPx(), d * 0.014f)
        val w = d * 1.24f * fente.coerceIn(0f, 1f)
        drawRoundRect(
            couleur.copy(alpha = alpha), topLeft = Offset(p.ex - w / 2, p.ey - ep / 2), size = Size(w, ep),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(ep / 2),
        )
        return
    }
    val ry = max(0.3f, d * 0.62f * lid)
    val forme = Path().apply { addOval(Rect(Offset(p.ex - d * 0.62f, p.ey - ry), Size(d * 1.24f, ry * 2))) }
    clipPath(forme) {
        drawCircle(couleur.copy(alpha = alpha), radius = d * 105f / 256f, center = Offset(p.ex, p.ey), style = Stroke(d * 36f / 256f))
        if (lueur > 0.01f) drawCircle(couleur.copy(alpha = alpha * 0.3f * lueur.coerceIn(0f, 1f)), radius = d * pupille * 1.9f, center = Offset(p.ex + px, p.ey + py))
        drawCircle(couleur.copy(alpha = alpha), radius = d * pupille, center = Offset(p.ex + px, p.ey + py))
    }
    // Le bord de la paupière quand elle n'est pas grande ouverte.
    if (lid < 0.995f) drawOval(
        couleur.copy(alpha = alpha * ((1 - lid) * 4).coerceIn(0f, 1f)),
        topLeft = Offset(p.ex - d * 0.62f, p.ey - ry), size = Size(d * 1.24f, ry * 2), style = Stroke(max(1.6f, d * 0.016f)),
    )
}

/** Le cercle pointillé du seuil autour de l'œil ; ambre quand la voix est trop faible. */
fun DrawScope.cercleSeuil(p: PlaceOeil, rayonFrac: Float, faible: Boolean, alpha: Float = 1f) {
    if (alpha <= 0.01f) return
    val r = p.d * rayonFrac + p.d * 0.1f
    drawCircle(
        (if (faible) Couleurs.ambre else Couleurs.texte).copy(alpha = alpha * if (faible) 0.9f else 0.55f),
        radius = r, center = Offset(p.ex, p.ey),
        style = Stroke(if (faible) 2.6f.dp.toPx() else 1.6f.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f.dp.toPx(), 5f.dp.toPx()))),
    )
}

/**
 * L'œil de l'écoute (croquis 74, 2.1) : la fente s'élargit, la paupière s'ouvre, puis la pupille se dilate avec la voix
 * jusqu'au cercle du seuil ; cercle et bords ambre quand la voix est trop faible. [reduits] : grande ouverte tout de
 * suite, sans ouverture ni tremblement. [taille] : le diamètre de l'œil.
 */
@Composable
fun OeilEcoutePaupiere(micro: LectureMicro, reduits: Boolean, taille: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val t0 = remember { System.currentTimeMillis() }
    var ms by remember { mutableLongStateOf(if (reduits) 10_000L else 0L) }
    LaunchedEffect(reduits) {
        if (reduits) return@LaunchedEffect
        while (ms < SpecPaupiere.OUVERTE + 200) withFrameMillis { ms = System.currentTimeMillis() - t0 }
    }
    OeilEcoutePaupiereFrame(micro, ms, reduits, taille, modifier)
}

/** L'image de l'œil de l'écoute à l'instant [ms] (les captures la posent ; l'animation la fait avancer). */
@Composable
fun OeilEcoutePaupiereFrame(micro: LectureMicro, ms: Long, reduits: Boolean, taille: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(taille)) {
        Canvas(Modifier.fillMaxSize()) {
            val p = PlaceOeil(size.width / 2, size.height / 2, size.minDimension)
            val lid = if (reduits) 1f else SpecPaupiere.ouverture(ms)
            val fente = if (reduits) 1f else SpecPaupiere.fente(ms)
            val faible = micro.faible
            val couleur = if (faible) Couleurs.ambre else Couleurs.rouge
            if (lid > 0.2f) cercleSeuil(p, SpecPaupiere.rayonSeuil(micro.seuil), faible, alpha = lid)
            oeilVivant(
                p, lid, fente, pupille = SpecPaupiere.rayonPupille(micro.niveau), couleur = couleur,
                lueur = if (!reduits && micro.niveau >= micro.seuil) micro.niveau else 0f,
            )
        }
    }
}

/**
 * La fin, sur l'autoradio : l'œil file en haut à gauche, à la place de l'icône d'Igor, et cligne une fois. Plein écran,
 * posé par-dessus « Parler à Igor » ; [onFini] : l'œil est à sa place (l'écran peut se retirer). [reduits] : l'œil
 * s'efface sur place, sans vol ni clin.
 */
@Composable
fun FinParlerAutoradio(reduits: Boolean = false, onFini: () -> Unit = {}, modifier: Modifier = Modifier) {
    val t0 = remember { System.currentTimeMillis() }
    var ms by remember { mutableLongStateOf(0L) }
    var fini by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val fin = if (reduits) SpecPaupiere.REDUIT_DUREE else SpecPaupiere.POSE
        while (!fini) {
            withFrameMillis { ms = System.currentTimeMillis() - t0 }
            if (ms >= fin) { fini = true; onFini() }
        }
    }
    FinParlerAutoradioFrame(ms, reduits, fini, modifier)
}

/** L'image de la fin autoradio à l'instant [ms] (les captures la posent). */
@Composable
fun FinParlerAutoradioFrame(ms: Long, reduits: Boolean, fini: Boolean = false, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        if (fini) return@Canvas
        // Le milieu de l'écoute → la place en haut à gauche (barre de la Route).
        val depart = PlaceOeil(size.width / 2, size.height * 0.46f, size.height * 0.4f)
        val place = PlaceOeil(29.dp.toPx(), 30.dp.toPx(), 26.dp.toPx())
        if (reduits) {
            val a = 1f - smooth(ms.toFloat() / SpecPaupiere.REDUIT_DUREE)
            oeilVivant(depart, 1f, alpha = a)
            return@Canvas
        }
        val v = SpecPaupiere.volOeil(ms)
        val p = PlaceOeil(lerp(depart.ex, place.ex, v), lerp(depart.ey, place.ey, v), lerp(depart.d, place.d, v))
        oeilVivant(p, SpecPaupiere.clinVol(ms))
    }
}

private fun smooth(k: Float): Float { val c = k.coerceIn(0f, 1f); return c * c * (3 - 2 * c) }
private fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k.coerceIn(0f, 1f)
