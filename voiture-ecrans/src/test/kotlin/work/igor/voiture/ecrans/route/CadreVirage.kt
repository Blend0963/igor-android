package work.igor.voiture.ecrans.route

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import work.igor.commun.guidage.JonctionTrame
import work.igor.commun.guidage.VirageTrame
import work.igor.voiture.guidage.JonctionModele
import work.igor.voiture.guidage.PlansVirage

/** Le virage d'une jonction, à sa distance, comme la page Route le dessine (rien si le téléphone n'en dit pas assez). */
@Composable
internal fun CadreVirage(j: JonctionTrame, modifier: Modifier = Modifier, virage: VirageTrame? = null, teintes: TeintesTrace = TracesVirage.arrivee) = Box(modifier) {
    val plan = PlansVirage.de(j, virage) ?: return@Box
    VirageCalme(DessinVirage(plan), j.modele, { j.m.toDouble() }, { true }, teintes, Modifier.matchParentSize(), fige = j.m.toDouble())
    PanneauxVirage(JonctionModele.vue(j, j.m.toDouble(), virage).panneaux, Modifier.fillMaxWidth().padding(top = 88.dp))
}
