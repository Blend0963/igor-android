package work.igor.explorer.ecrans.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.explorer.ecrans.etat.Panneau

/**
 * La barre du bas, cinq entrées (croquis 59) : Stations, Lieux, Calques, Trajets, Voix. 76 dp, fond « carte »,
 * filet en haut ; l'onglet ouvert en clair, souligné de rouge.
 */
@Composable
fun BarreDuBas(ouvert: Panneau?, onOnglet: (Panneau) -> Unit, modifier: Modifier = Modifier) {
    val t = LocalTeinte.current
    Box(
        modifier.fillMaxWidth().background(Couleurs.carte)
            .drawBehind { drawLine(t.trait, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Row(Modifier.fillMaxWidth().height(76.dp).padding(start = 6.dp, end = 6.dp, top = 8.dp)) {
            for (p in Panneau.BARRE) {
                val on = p == ouvert
                val c = if (on) Couleurs.texte else Couleurs.sourd
                Column(
                    Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Tab) { onOnglet(p) }.semantics { selected = on },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Picto(p.picto, c, 22.dp)
                    Texte(p.nom, c, 12.5.sp, lignes = 1)
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.padding(bottom = 10.dp).size(22.dp, 2.dp).clip(RoundedCornerShape(2.dp)).background(if (on) Couleurs.accent else Couleurs.carte))
                }
            }
        }
    }
}
