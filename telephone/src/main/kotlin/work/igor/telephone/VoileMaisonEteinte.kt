package work.igor.telephone

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.runtime.LaunchedEffect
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
