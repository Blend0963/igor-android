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

    /** The permanent connection (off until the person turns it on); also started with the phone when on. */
    var connection: Boolean
        get() = p.getBoolean("connexion", false)
        set(v) { p.edit().putBoolean("connexion", v).apply() }

    /** « Retrouver ce téléphone » : lever « Ne pas déranger » le temps de sonner, puis le remettre ; éteint au départ. */
    var leverNePasDeranger: Boolean
        get() = p.getBoolean("retrouver-ne-pas-deranger", false)
        set(v) { p.edit().putBoolean("retrouver-ne-pas-deranger", v).apply() }

    /** The ids of the messages and orders already shown or done (never twice). */
    var seen: String?
        get() = p.getString("vus", null)
        set(v) { p.edit().putString("vus", v).apply() }

    /** The device's role, as the site last said it (the tablet knows itself without the network). */
    var role: String?
        get() = p.getString(ROLE, null)
        set(v) { if (v != role) p.edit().putString(ROLE, v).apply() }

    /** Des vues imposées par le site (la tablette des interrupteurs) : le mode tablette, même sans le rôle. */
    var vues: Boolean
        get() = p.getBoolean("vues", false)
        set(v) { if (v != vues) p.edit().putBoolean("vues", v).apply() }

    /** The tablet as Android's home screen, asked in the settings. */
    var homeWanted: Boolean
        get() = p.getBoolean("accueil", false)
        set(v) { p.edit().putBoolean("accueil", v).apply() }

    /** « Musique entendue » (croquis 83) : le petit modèle local pendant l'écoute ; en essai au départ. */
    /** « Vibrations » (croquis 205) : le retour tactile de l'application, sur ce téléphone ; allumé au départ. */
    var vibrations: Boolean
        get() = p.getBoolean("vibrations", true)
        set(v) { p.edit().putBoolean("vibrations", v).apply(); work.igor.theme.Retour.muet = !v }

    var detectionMusique: work.igor.voiture.ecrans.parler.DetectionMusique
        get() = work.igor.voiture.ecrans.parler.DetectionMusique.lit(p.getString("musique-entendue", null))
        set(v) { p.edit().putString("musique-entendue", v.name).apply() }

    /** Igor's « luminosité » orders followed (on unless turned off), and the last one. */
    var followBrightness: Boolean
        get() = p.getBoolean("luminosite-suivie", true)
        set(v) { p.edit().putBoolean("luminosite-suivie", v).apply() }
    var brightness: Int?
        get() = p.getInt("luminosite", -1).takeIf { it in 0..100 }
        set(v) { p.edit().putInt("luminosite", v ?: -1).apply() }

    fun forget() {
        p.edit().clear().apply()
        widgets.edit().clear().apply()
    }

    private val widgets = context.getSharedPreferences("igor-widgets", Context.MODE_PRIVATE)

    companion object {
        /** Followed by the position's settings ([work.igor.telephone.position.PositionPrefs.KEY_ROLE]). */
        const val ROLE = "role"
    }
}
