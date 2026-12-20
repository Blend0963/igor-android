package work.igor.telephone.montre

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.montre.FormeJour
import work.igor.commun.montre.MotDuMatin
import work.igor.commun.montre.MotIgor
import work.igor.telephone.IgorColors
import work.igor.telephone.coeur.txt
import java.util.Locale

/** La carte du mot d'Igor (croquis 145 B) : quelques mots sur les mesures de la montre, et d'où il les tient. */
@Composable
internal fun CarteMotIgor(m: MotIgor, titre: String = "Le mot d'Igor") {
    Tuile(titre, Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth()) {
        Text(m.texte, style = txt.copy(fontSize = 16.sp, lineHeight = 22.sp), modifier = Modifier.padding(top = 6.dp))
        MotDuMatin.sources(m.sources)?.let { Sous(it, IgorColors.sourd) }
    }
}

/** Les lignes de la forme selon la montre ; « — » pour ce qu'elle n'a pas donné, jamais une valeur calculée par Igor. */
internal fun lignesForme(f: FormeJour): List<Pair<String, String>> {
    fun un(v: Double?) = v?.let { String.format(Locale.FRANCE, "%.1f", it) } ?: "—"
    return listOf(
        "VO2max (course)" to un(f.vo2max),
        "VO2max (vélo)" to un(f.vo2maxVelo),
        "âge de forme" to (f.ageForme?.let { "$it ans" } ?: "—"),
        "charge aiguë" to (f.chargeAigue?.toString() ?: "—"),
        "charge chronique" to (f.chargeChronique?.toString() ?: "—"),
        "récupération" to (f.recuperationH?.let { "$it h" } ?: "—"),
    )
}

/** « Forme, selon la montre » : ses propres calculs, le plus récent qu'elle a donné. */
@Composable
internal fun TuileForme(f: FormeJour) {
    Tuile("Forme, selon la montre", Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth()) {
        lignesForme(f).forEach { (t, v) ->
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(t, style = txt.copy(fontSize = 14.sp, color = IgorColors.pale), modifier = Modifier.weight(1f))
                Text(v, style = txt.copy(fontSize = 14.sp))
            }
        }
    }
}
