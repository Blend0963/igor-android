package work.igor.telephone

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import work.igor.commun.VeilleEcran
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/**
 * « Maison éteinte » sur la tablette (comme le mur) : un voile noir par-dessus tout, la luminosité au plus bas
 * (MainActivity) ; le premier toucher le lève et ne fait rien d'autre (il ne touche pas la carte dessous).
 */
@Composable
fun VoileMaisonEteinte() {
    val voile by Orders.voile.collectAsState()
    val sommeil by Orders.sommeil.collectAsState()
    // Maison éteinte : rallumée au toucher, la tablette se revoile après 30 s sans toucher (MainActivity relève les touchers).
    LaunchedEffect(sommeil, voile) {
        while (sommeil && !voile) {
            delay(1_000)
            if (VeilleEcran.revoiler(sommeil, voile, Orders.dernierToucher, SystemClock.elapsedRealtime())) Orders.revoile()
        }
    }
    if (voile) VoileNoir(Orders::leveVoile)
}

/** « Éteindre l'écran » (la tablette) : un rond discret, en bas à droite ; le voile tombe, un toucher le lève. */
@Composable
fun BoutonVeille(modifier: Modifier = Modifier) {
    val trait = IgorColors.pale
    Box(
        modifier.padding(10.dp).size(44.dp).clip(CircleShape).background(IgorColors.carte)
            .clickable(role = Role.Button, onClickLabel = "Éteindre l'écran", onClick = Orders::voileManuel)
            .semantics { contentDescription = "Éteindre l'écran" },
        contentAlignment = Alignment.Center,
    ) {
        // Le signe « marche/arrêt » : un cercle ouvert en haut et un trait.
        Canvas(Modifier.size(20.dp)) {
            val w = 2.2.dp.toPx()
            drawArc(trait, startAngle = -60f, sweepAngle = 300f, useCenter = false, style = Stroke(w, cap = StrokeCap.Round))
            drawLine(trait, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height * 0.45f), w, StrokeCap.Round)
        }
    }
}

@Composable
internal fun VoileNoir(onToucher: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black).semantics { contentDescription = "Écran en veille : touchez pour rallumer" }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false).consume()
                    onToucher()
                }
            },
    )
}
