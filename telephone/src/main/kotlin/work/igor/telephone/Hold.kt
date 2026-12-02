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

/**
 * The tablet's hidden way out: a finger held `ms` in the top-right corner
 * (`cornerPx` wide), seen from above without taking anything from what lies
 * under it (the tile there still answers). Moved out or let go before: nothing.
 */
fun Modifier.cornerHold(ms: Long, cornerPx: Float, onHeld: () -> Unit): Modifier = pointerInput(ms, cornerPx) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
        val inCorner = { p: androidx.compose.ui.geometry.Offset -> p.x >= size.width - cornerPx && p.y <= cornerPx }
        if (!inCorner(down.position)) return@awaitEachGesture
        var ended = false
        withTimeoutOrNull(ms) {
            while (true) {
                val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                val c = e.changes.firstOrNull { it.id == down.id }
                if (c == null || !c.pressed || !inCorner(c.position)) { ended = true; break }
            }
        }
        if (!ended) onHeld()
    }
}
