package work.igor.explorer.ecrans.ui

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.explorer.ecrans.etat.ExplorerEtat

/**
 * La puce « 2D carrefour » (croquis 86), sans autoradio seulement : elle dit pourquoi la carte s'est mise à plat ; la
 * toucher rend la 3D qui suit pour cette jonction. Jamais sur l'écran déporté (croquis 88 : la carte seule).
 */
@Composable
fun PuceCarrefour(etat: ExplorerEtat, modifier: Modifier = Modifier) {
    val zoom by etat.carte.zoomJonction.collectAsState()
    if (zoom == null) return
    // Croquis 172 (« f-2d ») : une puce de verre de 32 dp, neutre, son point ambre (l'état : la carte est à plat).
    val forme = RoundedCornerShape(15.dp)
    // 32 dp de haut : la cible du toucher est élargie à 48 dp par Compose (cible minimale), sans pousser la mise en page.
    Row(modifier.height(32.dp).verreCarte(forme).clickable(role = Role.Button, onClick = etat.carte::refuseZoomJonction)
        .semantics { contentDescription = "2D carrefour · revenir à la 3D" }.padding(horizontal = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(Couleurs.ambre))
        Spacer(Modifier.width(6.dp))
        Texte("2D carrefour", Couleurs.texte, 12.5.sp, poids = FontWeight.Medium, lignes = 1)
    }
}
