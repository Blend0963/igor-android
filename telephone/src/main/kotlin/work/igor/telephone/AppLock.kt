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
    @Volatile private var unlockedAt: Long? = null
    @Volatile private var awayAt: Long? = null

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
        prefs(c).edit().clear().putString("mode", "Code").putString("salt", salt).putString("hash", LockRules.hash(code, salt)).putInt("length", code.length).commit()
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

    private fun boot(c: Context): Int = runCatching { android.provider.Settings.Global.getInt(c.contentResolver, android.provider.Settings.Global.BOOT_COUNT) }.getOrDefault(-1)

    /** Left to wait: by the time since the phone started (moving the clock changes nothing); after a restart of the phone, by the clock. */
    private fun waitLeft(c: Context): Long {
        val p = prefs(c)
        val sameBoot = p.getInt("until-boot", -2) == boot(c) && boot(c) >= 0
        return if (sameBoot) p.getLong("until-elapsed", 0) - now() else p.getLong("until", 0) - System.currentTimeMillis()
    }

    /** Checks a code: slow on purpose (stretched), to call off the main thread. */
    fun tryCode(c: Context, code: String): Tried {
        val p = prefs(c)
        val left = waitLeft(c)
        if (left > 0) return Tried.Wait(left)
        val salt = p.getString("salt", null) ?: return Tried.Wrong(0)
        val hash = p.getString("hash", null) ?: return Tried.Wrong(0)
        if (LockRules.matches(code, salt, hash)) {
            p.edit().putInt("wrong", 0).putLong("until", 0).putLong("until-elapsed", 0).commit()
            unlocked()
            return Tried.Open
        }
        val wrong = p.getInt("wrong", 0) + 1
        val wait = LockRules.waitAfter(wrong)
        // Written at once (commit): killing the application right after a wrong code does not forget it.
        p.edit().putInt("wrong", wrong)
            .putLong("until", if (wait > 0) System.currentTimeMillis() + wait else 0)
            .putLong("until-elapsed", if (wait > 0) now() + wait else 0).putInt("until-boot", boot(c))
            .commit()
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
