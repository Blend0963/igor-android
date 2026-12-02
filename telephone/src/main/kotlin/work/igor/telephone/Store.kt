package work.igor.telephone

import android.content.Context
import work.igor.commun.Hs
import work.igor.commun.RecentColors
import work.igor.commun.Saved

/** What the phone keeps: the site's name, its own id, the clock's offset. No secret. */
class Store(context: Context) {
    private val p = context.getSharedPreferences("igor", Context.MODE_PRIVATE)

    val saved: Saved?
        get() {
            if (!DeviceKey.exists()) return null
            val host = p.getString("host", null) ?: return null
            val id = p.getString("device", null) ?: return null
            return Saved(host, id)
        }

    var clockOffset: Long
        get() = p.getLong("clock", 0)
        set(v) { p.edit().putLong("clock", v).apply() }

    fun save(s: Saved) { p.edit().putString("host", s.host).putString("device", s.deviceId).apply() }

    /** A pairing begun, waiting for the owner: taken up again if the application was closed meanwhile. */
    var pending: Saved?
        get() = p.getString("pending-host", null)?.let { h -> p.getString("pending-device", null)?.let { Saved(h, it) } }
        set(v) { p.edit().putString("pending-host", v?.host).putString("pending-device", v?.deviceId).apply() }

    /** The last colours chosen for a lamp, on this phone (croquis 53). */
    var recentColors: List<Hs>
        get() = RecentColors.read(p.getString("couleurs", null))
        set(v) { p.edit().putString("couleurs", RecentColors.write(v)).apply() }

    fun forget() {
        p.edit().clear().apply()
        widgets.edit().clear().apply()
    }

    private val widgets = context.getSharedPreferences("igor-widgets", Context.MODE_PRIVATE)
}
