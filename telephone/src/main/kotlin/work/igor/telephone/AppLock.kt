package work.igor.telephone

import android.content.Context
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import work.igor.commun.LockMode
import work.igor.commun.LockRules

/**
 * The application's own lock (off unless chosen): a code of 4 to 8 digits,
 * kept salted and stretched, never the code; or the phone's fingerprint, with
 * the phone's own code as the way round. Asked at opening and after five
 * minutes away; the panel and the widgets ask too before acting.
 */
object AppLock {
    private var unlockedAt: Long? = null
    private var awayAt: Long? = null

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("igor-verrou", Context.MODE_PRIVATE)
    private fun now() = SystemClock.elapsedRealtime()

    fun mode(c: Context): LockMode = runCatching { LockMode.valueOf(prefs(c).getString("mode", "None")!!) }.getOrDefault(LockMode.None)

    /** The code's length, to check it as soon as typed (the dots of croquis 51). */
    fun codeLength(c: Context): Int = prefs(c).getInt("length", 4)

    fun mustAsk(c: Context): Boolean = LockRules.mustAsk(mode(c), unlockedAt, awayAt, now())

    fun unlocked() { unlockedAt = now(); awayAt = null }

    /** Igor left the screen. */
    fun away() { if (unlockedAt != null && awayAt == null) awayAt = now() }

    /** Back on screen before the five minutes: still open. */
    fun back(c: Context) { if (!mustAsk(c)) awayAt = null }

    fun setNone(c: Context) { prefs(c).edit().clear().putString("mode", "None").apply(); unlocked() }

    fun setCode(c: Context, code: String): Boolean {
        if (!LockRules.validCode(code)) return false
        val salt = LockRules.newSalt()
        prefs(c).edit().clear().putString("mode", "Code").putString("salt", salt).putString("hash", LockRules.hash(code, salt)).putInt("length", code.length).apply()
        unlocked()
        return true
    }

    fun setBiometric(c: Context) { prefs(c).edit().clear().putString("mode", "Biometric").apply(); unlocked() }

    fun biometricAvailable(c: Context): Boolean =
        BiometricManager.from(c).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS

    sealed interface Tried {
        data object Open : Tried
        data class Wrong(val waitMs: Long) : Tried
        data class Wait(val ms: Long) : Tried
    }

    fun tryCode(c: Context, code: String): Tried {
        val p = prefs(c)
        // The wait survives a restart of the application: wall-clock, kept.
        val until = p.getLong("until", 0)
        val left = until - System.currentTimeMillis()
        if (left > 0) return Tried.Wait(left)
        val salt = p.getString("salt", null) ?: return Tried.Wrong(0)
        val hash = p.getString("hash", null) ?: return Tried.Wrong(0)
        if (LockRules.matches(code, salt, hash)) {
            p.edit().putInt("wrong", 0).putLong("until", 0).apply()
            unlocked()
            return Tried.Open
        }
        val wrong = p.getInt("wrong", 0) + 1
        val wait = LockRules.waitAfter(wrong)
        p.edit().putInt("wrong", wrong).putLong("until", if (wait > 0) System.currentTimeMillis() + wait else 0).apply()
        return Tried.Wrong(wait)
    }

    /** The phone's fingerprint (or its own code). */
    fun askBiometric(activity: FragmentActivity, onOpen: () -> Unit, onFail: (String) -> Unit) {
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { unlocked(); onOpen() }
            override fun onAuthenticationError(code: Int, msg: CharSequence) { onFail(msg.toString()) }
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Igor est verrouillé")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build(),
        )
    }
}
