package work.igor.explorer.ecrans.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Un panneau qui monte du bas (croquis 59 : « sheet ») : coins de 24 en haut, fond « carte », filet, la poignée.
 * Glisser la poignée vers le bas (ou la toucher) ferme ; le contenu défile s'il est long.
 */
@Composable
fun Feuille(onFerme: () -> Unit, hauteurMax: Dp, modifier: Modifier = Modifier, contenu: @Composable () -> Unit) {
    val forme = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    val tire = remember { mutableFloatStateOf(0f) }
    Column(
        modifier.fillMaxWidth().heightIn(max = hauteurMax).clip(forme).background(Couleurs.carte)
            .drawBehind { drawLine(Couleurs.trait, Offset(size.width * 0.06f, 0f), Offset(size.width * 0.94f, 0f), 1.dp.toPx()) },
    ) {
        Box(
            Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp)
                .draggable(rememberDraggableState { tire.floatValue += it }, Orientation.Vertical,
                    onDragStarted = { tire.floatValue = 0f }, onDragStopped = { if (tire.floatValue > 120f) onFerme() })
                .clickable(role = Role.Button, onClick = onFerme).semantics { contentDescription = "Fermer le panneau" },
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(38.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Couleurs.trait)) }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 18.dp)) { contenu() }
    }
}
