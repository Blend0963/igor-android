package work.igor.telephone.position

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import androidx.core.content.ContextCompat

/**
 * The two settings of the position, kept with the rest of the application
 * (the preferences « igor » of [work.igor.telephone.Store]: « Oublier ce
 * téléphone » clears them too). The phone's is off by default (plan 5) ; the relay is on: only the car radio has it.
 *
 * [PositionLink] lit [phonePosition] et [gpsRelay] au démarrage de la
 * connexion permanente et suit leurs changements (et celui du rôle) par [listen].
 */
class PositionPrefs(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("igor", Context.MODE_PRIVATE)

    /** « Position du téléphone » : ce téléphone envoie sa position au site. */
    var phonePosition: Boolean
        get() = p.getBoolean(KEY_PHONE_POSITION, false)
        set(v) { p.edit().putBoolean(KEY_PHONE_POSITION, v).apply() }

    /** « Relais GPS » (autoradio) : les positions reçues du téléphone deviennent le GPS d'Android. */
    var gpsRelay: Boolean
        get() = p.getBoolean(KEY_GPS_RELAY, true)
        set(v) { p.edit().putBoolean(KEY_GPS_RELAY, v).apply() }

    /** Calls [onChange] with the key changed (the two settings, or the role); the returned function stops listening. */
    fun listen(onChange: (String) -> Unit): () -> Unit {
        val l = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_PHONE_POSITION || key == KEY_GPS_RELAY || key == KEY_ROLE) onChange(key)
        }
        p.registerOnSharedPreferenceChangeListener(l)
        return { p.unregisterOnSharedPreferenceChangeListener(l) }
    }

    companion object {
        const val KEY_PHONE_POSITION = "position-telephone"
        const val KEY_GPS_RELAY = "relais-gps"
        /** [work.igor.telephone.Store.role]: the relay follows the car radio's role. */
        const val KEY_ROLE = work.igor.telephone.Store.ROLE
    }
}

/** The permissions of the position, with Android's versions in mind (the car radio is often Android 10 or 11 saying 13). */
object LocationAccess {
    val foreground = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

    /** Asked apart, after the others (Android 10 and later); none before. */
    val background: String? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Manifest.permission.ACCESS_BACKGROUND_LOCATION else null

    fun granted(c: Context, permission: String) = ContextCompat.checkSelfPermission(c, permission) == PackageManager.PERMISSION_GRANTED

    /** At least the coarse position. */
    fun any(c: Context) = foreground.any { granted(c, it) }
    fun fine(c: Context) = granted(c, Manifest.permission.ACCESS_FINE_LOCATION)
    fun inBackground(c: Context) = background?.let { granted(c, it) } ?: any(c)

    /** Whether this application is the one chosen in the developer options as « application de position fictive ». */
    fun mockAppChosen(c: Context): Boolean = runCatching {
        val ops = c.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), c.packageName)
        } else {
            @Suppress("DEPRECATION") ops.checkOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), c.packageName)
        }
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)
}
