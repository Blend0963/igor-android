package work.igor.explorer.ecrans.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import work.igor.theme.Teintes
import work.igor.explorer.ecrans.etat.Panneau

/**
 * La barre du bas, cinq entrées (croquis 172, « e-nav ») : Stations, Lieux, Calques, Trajets, Voix. 78 dp, le même verre
 * fumé que le reste (croquis 175), filet et reflet en haut ; l'onglet ouvert en clair, souligné d'un petit trait rouge.
 */
@Composable
fun BarreDuBas(ouvert: Panneau?, onOnglet: (Panneau) -> Unit, modifier: Modifier = Modifier) {
    val filet = Couleurs.filetVerre
    Box(
        modifier.fillMaxWidth()
            // Le filet en haut seulement (« border-top »), et le reflet d'un trait juste dessous.
            .drawBehind {
                fondVerreFume()
                drawRect(filet, size = Size(size.width, 1.dp.toPx()))
                drawRect(Color(0x42FFFFFF), Offset(0f, 1.dp.toPx()), Size(size.width, 1.dp.toPx()))
            }
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Row(Modifier.fillMaxWidth().height(78.dp).padding(horizontal = 6.dp)) {
            for (p in Panneau.BARRE) {
                val on = p == ouvert
                Box(Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Tab) { onOnglet(p) }.semantics { selected = on }) {
                    Column(
                        Modifier.align(Alignment.Center).padding(bottom = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Picto(p.picto, if (on) Couleurs.texte else Couleurs.pale, 23.dp)
                        Texte(p.nom, if (on) Couleurs.texte else Couleurs.sourd, 12.sp, poids = FontWeight.Medium, lignes = 1, hauteurLigne = 14.sp)
                    }
                    if (on) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 9.dp).size(18.dp, 2.5.dp).clip(RoundedCornerShape(2.dp)).background(Couleurs.rouge))
                }
            }
        }
    }
}
