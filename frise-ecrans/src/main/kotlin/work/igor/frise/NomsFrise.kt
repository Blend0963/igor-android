package work.igor.frise

import androidx.compose.ui.graphics.Color
import work.igor.commun.guidage.frise.GroupeFrise
import work.igor.commun.guidage.frise.SorteFrise
import work.igor.commun.guidage.frise.TeinteFrise

/** Les teintes de la frise dans la palette d'Igor, et les noms dits par TalkBack. */
object FriseCouleurs {
    fun de(t: TeinteFrise): Color = teinteIgor(t)

    /** « radar, dans 3 min », « station 1,689 €, vers 18:05 », « 3 radars, 1 station, dans 2 min ». */
    fun nom(g: GroupeFrise): String {
        val p = g.points.first()
        val quoi = if (!g.seul) g.libelle else when (p.sorte) {
            SorteFrise.Station -> "station" + if (p.etiquette.isNotEmpty()) " " + p.etiquette else ""
            SorteFrise.Meteo -> p.source?.nom?.lowercase() ?: "météo"
            SorteFrise.Suite -> "la suite du trajet"
            else -> p.icone.nom
        }
        return listOf(quoi, p.quand).filter { it.isNotEmpty() }.joinToString(", ")
    }
}
