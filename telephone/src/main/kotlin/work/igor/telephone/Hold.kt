package work.igor.telephone

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Held without moving away for `ms` (the tablet's eye, 5 s): `onHeld` once.
 * Let go or slid off before, nothing.
 */
fun Modifier.holdFor(ms: Long, onHeld: () -> Unit): Modifier = pointerInput(ms) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var ended = false
        withTimeoutOrNull(ms) {
            waitForUpOrCancellation()
            ended = true
        }
        if (!ended) onHeld()
    }
}
