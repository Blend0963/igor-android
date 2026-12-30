package work.igor.explorer.ecrans.ui

import work.igor.theme.couleurVivante
import androidx.compose.runtime.remember
import work.igor.theme.placeDeChoix
import work.igor.theme.PlacesChoix
import work.igor.theme.MatiereGlissante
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import work.igor.theme.Teintes
import work.igor.explorer.ecrans.etat.Panneau

/**
 * La barre du bas, cinq entrées (croquis 172, « e-nav ») : Stations, Lieux, Calques, Trajets, Voix. 78 dp, la suite du
 * verre des volets (croquis 179) : sous un volet large de [volet] (0 : aucun), un filet très léger ; ailleurs, le filet du haut ; l'onglet ouvert en clair, souligné d'un petit trait rouge.
 */
@Composable
fun BarreDuBas(ouvert: Panneau?, onOnglet: (Panneau) -> Unit, modifier: Modifier = Modifier, volet: Dp = 0.dp) = androidx.compose.runtime.CompositionLocalProvider(LocalTeinte provides LocalTeinte.current.dansVolet()) {
    val verre = LocalTeinte.current.verre
    Box(
        modifier.fillMaxWidth().verreDeVolet(verre, VerreVolet.COUTURE, 1f)
            .drawBehind {
                val v = volet.toPx().coerceAtMost(size.width); val un = 1.dp.toPx()
                if (v > 0f) drawRect(Color.White.copy(alpha = 0.10f), Offset(16.dp.toPx(), 0f), Size((v - 32.dp.toPx()).coerceAtLeast(0f), un))
                if (v < size.width) drawRect(Color.White.copy(alpha = 0.16f), Offset(v, 0f), Size(size.width - v, un))
            }
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        val places = remember { PlacesChoix() }
        // Le trait rouge glisse d'un onglet à l'autre.
        Box(Modifier.matchParentSize().padding(horizontal = 6.dp)) { MatiereGlissante(places, Panneau.BARRE.indexOf(ouvert), Panneau.BARRE.size) {
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 9.dp).size(18.dp, 2.5.dp).clip(RoundedCornerShape(2.dp)).background(Couleurs.rouge))
        } }
        Row(Modifier.fillMaxWidth().height(78.dp).padding(horizontal = 6.dp)) {
            for (p in Panneau.BARRE) {
                val on = p == ouvert
                Box(Modifier.weight(1f).placeDeChoix(places, Panneau.BARRE.indexOf(p)).fillMaxHeight().clickable(role = Role.Tab) { onOnglet(p) }.semantics { selected = on }) {
                    Column(
                        Modifier.align(Alignment.Center).padding(bottom = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Picto(p.picto, couleurVivante(if (on) Couleurs.texte else Couleurs.pale), 23.dp)
                        Texte(p.nom, couleurVivante(if (on) Couleurs.texte else Couleurs.sourd), 12.sp, poids = FontWeight.Medium, lignes = 1, hauteurLigne = 14.sp)
                    }
                }
            }
        }
    }
}
