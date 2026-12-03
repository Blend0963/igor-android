package work.igor.explorer.ecrans.etat

import android.content.Context
import work.igor.commun.explorer.ReglagesCarte

/** Les réglages de la carte, gardés dans les préférences de l'appareil (en texte, ReglagesCarte.enTexte). */
class ReglagesGardes(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("explorer", Context.MODE_PRIVATE)

    fun lis(): ReglagesCarte = ReglagesCarte.lis(prefs.getString(CLE, null))
    fun garde(r: ReglagesCarte) { prefs.edit().putString(CLE, r.enTexte()).apply() }

    private companion object { const val CLE = "reglages-carte" }
}
