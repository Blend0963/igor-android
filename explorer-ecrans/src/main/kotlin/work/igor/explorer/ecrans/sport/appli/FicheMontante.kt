package work.igor.explorer.ecrans.sport.appli

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * La fiche d'une séance qui défile comme une page (retour du 20 décembre : « comme avant, comme Strava ») : elle part
 * de [hauteurMin] au-dessus de la carte ; faire défiler vers le haut la monte d'abord jusqu'à [hauteurMax], puis son
 * contenu défile ; revenu au début du contenu, continuer vers le bas la redescend à sa place. La poignée la tire aussi.
 * Tout est en pixels ; sans Compose, la règle est essayée telle quelle (FicheMontanteTest).
 */
object FicheMontante {
    /** Ce que la fiche prend d'un défilement vers le haut ([delta] négatif) avant le contenu : ce qui lui manque. */
    fun avantLeContenu(hauteur: Float, delta: Float, max: Float): Float =
        if (delta < 0f && hauteur < max) delta.coerceAtLeast(hauteur - max) else 0f

    /** Ce que la fiche prend de ce que le contenu n'a pas pu défiler vers le bas ([reste] positif, contenu au début). */
    fun apresLeContenu(hauteur: Float, reste: Float, min: Float): Float =
        if (reste > 0f && hauteur > min) reste.coerceAtMost(hauteur - min) else 0f

    /** La hauteur après un déplacement [delta] du doigt (négatif vers le haut), entre [min] et [max]. */
    fun hauteur(hauteur: Float, delta: Float, min: Float, max: Float): Float = (hauteur - delta).coerceIn(min, maxOf(min, max))
}

@Composable
fun FicheQuiMonte(hauteurMin: Dp, hauteurMax: Dp, modifier: Modifier = Modifier, contenu: @Composable () -> Unit) {
    val densite = LocalDensity.current.density
    val min = hauteurMin.value * densite
    val max = hauteurMax.value * densite
    val h = remember { mutableFloatStateOf(min) }
    if (h.floatValue < min || h.floatValue > max) h.floatValue = h.floatValue.coerceIn(min, maxOf(min, max))
    val lien = remember(min, max) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val pris = FicheMontante.avantLeContenu(h.floatValue, available.y, max)
                if (pris != 0f) h.floatValue = FicheMontante.hauteur(h.floatValue, pris, min, max)
                return Offset(0f, pris)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val pris = FicheMontante.apresLeContenu(h.floatValue, available.y, min)
                if (pris != 0f) h.floatValue = FicheMontante.hauteur(h.floatValue, pris, min, max)
                return Offset(0f, pris)
            }
        }
    }
    val poignee = rememberDraggableState { d -> h.floatValue = FicheMontante.hauteur(h.floatValue, d, min, max) }
    Column(modifier.fillMaxWidth().height((h.floatValue / densite).dp).clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
        .background(TeintesAppli.fond).nestedScroll(lien)) {
        Box(Modifier.fillMaxWidth().draggable(poignee, Orientation.Vertical).padding(top = 8.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(TeintesAppli.pale))
        }
        Box(Modifier.weight(1f)) { contenu() }
    }
}
