package work.igor.telephone.cards

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import work.igor.commun.CardSource

/** False on a page of the board that is not the one shown (the pager keeps its neighbours): nothing is read there. */
val LocalCardsShown = compositionLocalOf { true }

/** A value read from the site, and whether the last reading failed. */
data class Read<T>(val value: T?, val failed: Boolean)

/**
 * Reads `key` while the card is on the page shown and the screen is in
 * front, then again every `everyMs`; nothing while the screen is away. The
 * last answer is kept by the source: a card shown again is never blank.
 */
@Suppress("UNCHECKED_CAST")
@Composable
fun <T : Any> rememberRead(key: String, everyMs: Long, env: CardEnv, read: suspend (CardSource) -> T?): Read<T> {
    val source = env.data
    var value by remember(key, source) { mutableStateOf(source.kept(key) as? T) }
    var failed by remember(key, source) { mutableStateOf(false) }
    val reader by rememberUpdatedState(read)
    val shown = LocalCardsShown.current
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(key, source, shown, everyMs) {
        if (!shown || source === CardSource.NONE) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val got = reader(source)
                if (got != null) { value = got; failed = false; source.keep(key, got) } else failed = true
                delay(everyMs)
            }
        }
    }
    return Read(value, failed)
}
