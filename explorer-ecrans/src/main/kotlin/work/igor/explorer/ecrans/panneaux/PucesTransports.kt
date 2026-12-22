package work.igor.explorer.ecrans.panneaux

import work.igor.theme.Teintes
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.sp
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Texte
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import work.igor.commun.explorer.Gares
import work.igor.commun.explorer.ModeTransport
import work.igor.explorer.ecrans.ui.hex

/** Le mode d'igor-geo qui donne sa teinte à la puce (la couleur de l'épingle du mode sur la carte). */
private fun modeDe(m: ModeTransport) = when (m) {
    ModeTransport.METRO -> "subway"; ModeTransport.RER_TRAIN -> "rer"; ModeTransport.TRAM -> "tram"
    ModeTransport.BUS -> "bus"; ModeTransport.AUTRES -> "ferry"
}

/**
 * Croquis 162 : les puces des modes de transport, sous une case « Transports » cochée (Lieux et Calques, un seul
 * réglage). Pleine : montré ; vide : caché. La dernière montrée ne s'éteint pas ([work.igor.commun.explorer.FiltreTransports.bascule]).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PucesModesTransport(montres: Set<ModeTransport>, onMode: (ModeTransport) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier.fillMaxWidth().padding(start = 42.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        ModeTransport.entries.forEach { m ->
            PuceMode(m, m in montres) { onMode(m) }
        }
    }
}

/** Croquis 172 : la puce cachée est celle du thème (transparente, liseré clair). Montrée : fond et bord cyan (le même pour tous, le bus gris se lit aussi), pictogramme dans la couleur du mode ; cachée : éteinte. */
@Composable
private fun PuceMode(m: ModeTransport, montre: Boolean, onClick: () -> Unit) {
    val forme = RoundedCornerShape(18.dp)
    // 48 dp de cible (autoradio), la pastille visible de 36 dp au milieu ; un seul état dit à TalkBack (case cochée ou non).
    Box(Modifier.heightIn(min = 48.dp).toggleable(montre, role = Role.Checkbox, onValueChange = { onClick() }), contentAlignment = Alignment.Center) { Row(
        Modifier.height(36.dp).clip(forme).background(if (montre) Couleurs.cyan.copy(alpha = 0.16f) else Color.Transparent)
            .border(1.dp, if (montre) Couleurs.cyan.copy(alpha = .7f) else Teintes.lisere, forme)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Picto(m.picto, if (montre) hex(Gares.couleurEpingle(modeDe(m))) else Couleurs.pale, 18.dp)
        Spacer(Modifier.width(6.dp))
        Texte(m.nom, if (montre) Couleurs.texte else Couleurs.pale, 14.sp, lignes = 1)
    } }
}
