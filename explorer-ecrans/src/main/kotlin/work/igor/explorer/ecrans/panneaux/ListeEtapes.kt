package work.igor.explorer.ecrans.panneaux

import work.igor.explorer.ecrans.ui.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.Destination
import work.igor.explorer.ecrans.etat.EtatItineraires
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Section
import work.igor.explorer.ecrans.ui.Texte

/**
 * Les étapes du trajet (croquis 152), dans la feuille des itinéraires comme dans celle du guidage : chacune monte, descend
 * ou s'en va ; l'ordre automatique (au moins de chemin) se dit, et revient d'un geste une fois l'ordre changé à la main.
 */
@Composable
internal fun ListeEtapes(etapes: List<Destination>, it: EtatItineraires) {
    if (etapes.isEmpty()) return
    val manuel by it.ordreManuel.collectAsState()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Section("Étapes", Modifier.weight(1f))
        if (etapes.size > 1) {
            if (manuel) Texte("Remettre l'ordre automatique", Couleurs.accent, 13.sp,
                Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { it.ordreAuto() }.padding(6.dp))
            else Texte("ordre automatique", Couleurs.pale, 13.sp)
        }
    }
    etapes.forEachIndexed { i, e ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Texte("${i + 1}", Couleurs.trajetEtape, 15.sp)
            Spacer(Modifier.width(6.dp))
            Picto("flag-variant", Couleurs.trajetEtape, 20.dp)
            Spacer(Modifier.width(10.dp))
            Texte(e.nom, Couleurs.texte, 15.sp, Modifier.weight(1f), lignes = 1)
            if (etapes.size > 1) {
                Bouton("chevron-up", "Monter l'étape", if (i > 0) Couleurs.pale else Couleurs.pale.copy(alpha = 0.3f), i > 0) { it.deplaceEtape(i, -1) }
                Bouton("chevron-down", "Descendre l'étape", if (i < etapes.lastIndex) Couleurs.pale else Couleurs.pale.copy(alpha = 0.3f), i < etapes.lastIndex) { it.deplaceEtape(i, +1) }
            }
            Bouton("delete-outline", "Retirer l'étape", Couleurs.pale, true) { it.retireEtape(i) }
        }
    }
}

@Composable
private fun Bouton(picto: String, nom: String, teinte: Color, actif: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).clickable(enabled = actif, role = Role.Button, onClick = onClick).semantics { contentDescription = nom },
        contentAlignment = Alignment.Center) { Picto(picto, teinte, 20.dp) }
}
