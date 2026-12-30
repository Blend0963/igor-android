package work.igor.telephone

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.LockMode

/** Le verrou d'Igor, devant l'application comme devant « Musique » : le code, ou l'empreinte. */
@Composable
internal fun FragmentActivity.Unlock(onOpen: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val mode = AppLock.mode(this)
    val ask = { AppLock.askBiometric(this, onOpen) { message = it } }
    if (mode == LockMode.Biometric) LaunchedEffect(Unit) { ask() }
    CodePad(
        title = "Igor est verrouillé",
        typed = typed,
        length = if (mode == LockMode.Code) AppLock.codeLength(this) else 0,
        message = message ?: if (mode == LockMode.Biometric) "Touchez « empreinte »." else null,
        onDigit = { d ->
            if (mode != LockMode.Code || checking) return@CodePad
            typed += d
            if (typed.length >= AppLock.codeLength(this)) {
                val code = typed
                checking = true
                // The check is slow on purpose: off the main thread.
                lifecycleScope.launch {
                    val r = withContext(Dispatchers.Default) { AppLock.tryCode(this@Unlock, code) }
                    when (r) {
                        AppLock.Tried.Open -> onOpen()
                        is AppLock.Tried.Wrong -> { Haptics.refused(window.decorView); message = if (r.waitMs > 0) "Code faux. Attendez ${r.waitMs / 1000} s." else "Code faux." }
                        is AppLock.Tried.Wait -> message = "Attendez encore ${r.ms / 1000 + 1} s."
                    }
                    typed = ""
                    checking = false
                }
            }
        },
        onErase = { typed = typed.dropLast(1) },
        onBiometric = if (mode == LockMode.Biometric) ask else null,
    )
}
