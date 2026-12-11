package work.igor.telephone.montre

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import work.igor.connect.contrat.Activites
import work.igor.telephone.IgorColors

/** Les tracés du catalogue, lus une fois (un tracé illisible : celui du repli, sinon rien). */
private val traces = HashMap<String, Path?>()

internal fun tracePicto(nom: String): Path? = synchronized(traces) {
    traces.getOrPut(nom) { runCatching { PathParser().parsePathString(Activites.picto(nom)).toPath() }.getOrNull() }
}

/**
 * Le pictogramme d'un type d'activité (catalogue partagé avec le site, `activites.json`) : un tracé au trait sur une
 * grille de 24, dessiné pour Igor, à la couleur donnée. Une clé inconnue donne le pictogramme du repli.
 */
@Composable
fun Picto(type: Activites.Type, modifier: Modifier = Modifier, taille: Dp = 24.dp, couleur: Color = IgorColors.pale, epaisseur: Float = 1.8f) {
    val path = remember(type.picto) { tracePicto(type.picto) }
    Canvas(modifier.size(taille).semantics { contentDescription = type.nom }) {
        val p = path ?: return@Canvas
        val k = size.minDimension / 24f
        scale(k, k, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(p, couleur, style = Stroke(width = epaisseur, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
