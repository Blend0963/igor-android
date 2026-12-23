package work.igor.explorer.ecrans.etat

import android.content.Context
import work.igor.commun.explorer.MagasinTexte

/** Ce que chercher garde sur l'appareil (historique, mode, familles éteintes, lieux gardés en repli), en texte. */
interface MemoireChercher {
    fun lis(cle: String): String?
    fun ecris(cle: String, texte: String)

    fun magasin(cle: String): MagasinTexte = object : MagasinTexte {
        override fun lis() = this@MemoireChercher.lis(cle)
        override fun ecris(texte: String) = this@MemoireChercher.ecris(cle, texte)
    }

    companion object {
        const val HISTORIQUE = "historique"
        const val MODE = "mode"
        const val FAMILLES = "familles-eteintes"
        const val GARDES = "lieux-gardes"
        const val MODES_TRANSPORT = "modes-transport"
        /** « Ma station », choisie par l'étoile (« station-ski », d'avant, était la dernière ouverte : elle ne compte plus). */
        const val STATION_SKI = "ma-station-ski"
        /** La liste des stations, pour les montrer sans attendre igor-geo. */
        const val STATIONS_SKI = "stations-ski"
    }
}

class MemoireEnRam : MemoireChercher {
    val cles = mutableMapOf<String, String>()
    override fun lis(cle: String) = cles[cle]
    override fun ecris(cle: String, texte: String) { cles[cle] = texte }
}

/** Les préférences de l'appareil (fichier « explorer-chercher »). */
class MemoirePreferences(context: Context) : MemoireChercher {
    private val prefs = context.applicationContext.getSharedPreferences("explorer-chercher", Context.MODE_PRIVATE)
    override fun lis(cle: String): String? = prefs.getString(cle, null)
    override fun ecris(cle: String, texte: String) { prefs.edit().putString(cle, texte).apply() }
}
