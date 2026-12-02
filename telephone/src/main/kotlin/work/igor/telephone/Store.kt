package work.igor.telephone

import android.content.Context
import work.igor.commun.Saved

/** What the phone keeps: the site's name, its own id, the clock's offset. No secret. */
class Store(context: Context) {
    private val p = context.getSharedPreferences("igor", Context.MODE_PRIVATE)

    val saved: Saved?
        get() {
            val host = p.getString("host", null) ?: return null
            val id = p.getString("device", null) ?: return null
            return Saved(host, id)
        }

    var clockOffset: Long
        get() = p.getLong("clock", 0)
        set(v) { p.edit().putLong("clock", v).apply() }

    fun save(s: Saved) { p.edit().putString("host", s.host).putString("device", s.deviceId).apply() }

    fun forget() { p.edit().clear().apply() }
}
