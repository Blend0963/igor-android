package work.igor.voiture.ecrans

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset

/**
 * Le passage d'un mode à l'autre de la page Route (demande du propriétaire, 23 déc. 2026) : jamais brusque, et le même
 * partout. Ce qui part s'efface en 150 ms ; ce qui vient paraît en 250 ms, 80 ms plus tard, en montant de 8 points.
 */
object PassageMode {
    const val SORTIE_MS = 150
    const val ENTREE_MS = 250
    const val ATTEND_MS = 80
    const val TOTAL_MS = ATTEND_MS + ENTREE_MS
    val GLISSE = 8.dp

    /** Ce qui part tient d'abord, puis lâche ; ce qui vient monte vite, puis se pose : à deux, l'écran n'est jamais vide. */
    val PART = Easing { it * it }
    val VIENT = Easing { 1f - (1f - it) * (1f - it) }

    fun opaciteSortie(ms: Int): Float = 1f - PART.transform((ms / SORTIE_MS.toFloat()).coerceIn(0f, 1f))
    fun opaciteEntree(ms: Int): Float = VIENT.transform(((ms - ATTEND_MS) / ENTREE_MS.toFloat()).coerceIn(0f, 1f))
}

/** Un mode à l'écran : celui qu'on montre, ou un autre qui s'efface. */
@Stable
private class Couche<T>(val rang: Int, val cle: Any?, valeur: T, depart: Float) {
    var valeur by mutableStateOf(valeur)
    /** Montrée (elle paraît, ou elle est là) ; sinon elle s'efface, puis disparaît. */
    var la by mutableStateOf(true)
    /** Le nombre de changements : un passage interrompu reprend de l'opacité affichée. */
    var tour by mutableStateOf(0)
    var attend = 0
    val part = Animatable(depart)
}

private class Couches<T>(cle: Any?, valeur: T) {
    private var rang = 0
    val liste = mutableStateListOf(Couche(0, cle, valeur, 1f))

    fun passe(cle: Any?, valeur: T, reduits: Boolean) {
        val ici = liste.first { it.la }
        if (ici.cle == cle) { ici.valeur = valeur; return }
        if (reduits) { liste.clear(); liste += Couche(++rang, cle, valeur, 1f); return }
        // Un passage déjà en cours : le nouveau mode paraît aussitôt, et ce qui part repart de ce qu'on en voit.
        val enCours = liste.size > 1 || ici.part.value < 1f
        val vient = liste.firstOrNull { it.cle == cle }?.also { it.valeur = valeur; it.la = true } ?: Couche(++rang, cle, valeur, 0f).also { liste += it }
        vient.attend = if (enCours) 0 else PassageMode.ATTEND_MS
        for (c in liste) { if (c !== vient) c.la = false; c.tour++ }
    }
}

/**
 * Montre [contenu] pour [valeur], et passe en fondu ([PassageMode]) quand [cle] change ; une même clé met le contenu à jour
 * sur place, sans fondu. Seules l'opacité et la place sont animées, dans une couche graphique : rien n'est recomposé à
 * chaque image. Si la clé change encore pendant le passage, il repart de l'image affichée. Animations réduites : direct.
 */
@Composable
fun <T> FonduModes(valeur: T, cle: (T) -> Any?, modifier: Modifier = Modifier, glisse: Dp = PassageMode.GLISSE, alignement: Alignment = Alignment.TopStart, contenu: @Composable (T) -> Unit) {
    val reduits = work.igor.theme.animationsReduites()
    val couches = remember { Couches(cle(valeur), valeur) }
    couches.passe(cle(valeur), valeur, reduits)
    Box(modifier, alignement, propagateMinConstraints = true) {
        for (c in couches.liste) key(c.rang) {
            LaunchedEffect(c.tour) {
                if (c.la) { if (c.part.value < 1f) c.part.animateTo(1f, tween(PassageMode.ENTREE_MS, c.attend, PassageMode.VIENT)) }
                else { c.part.animateTo(0f, tween(PassageMode.SORTIE_MS, easing = PassageMode.PART)); couches.liste.remove(c) }
            }
            Box(Modifier.layout { m, k ->
                // La couche déborde de [AIR] de chaque côté : pendant le fondu, les ombres ne sont pas coupées à son bord.
                val a = AIR.roundToPx(); val p = m.measure(k.offset(2 * a, 2 * a))
                layout((p.width - 2 * a).coerceAtLeast(0), (p.height - 2 * a).coerceAtLeast(0)) { p.place(-a, -a) }
            }.graphicsLayer {
                val p = c.part.value
                if (p < 1f) { alpha = p; if (c.la) translationY = glisse.toPx() * (1f - p) }
            }.padding(AIR)) { contenu(c.valeur) }
        }
    }
}

private val AIR = 40.dp
