package work.igor.explorer.ecrans.sport

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.explorer.ecrans.carte.Orientation
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ActionsExplorer
import work.igor.explorer.ecrans.ui.Barlow

/**
 * Les boutons de la carte d'Igor Sport (croquis 178, planches A et B) : « me situer », puis 3D / 2D, dans le panneau nuit
 * et son filet bleu clair, espacés de 10. « Nord » ne se montre que lorsqu'il sert : la carte tournée, ou tenue au nord.
 * Les gestes et les noms lus sont ceux des boutons d'Explorer (BoutonsDeCarte).
 */
@Composable
fun BoutonsDeCarteSport(etat: ExplorerEtat, positionPermise: Boolean, actions: ActionsExplorer, modifier: Modifier = Modifier) {
    val en3d by etat.carte.en3d.collectAsState()
    val orientation by etat.carte.orientation.collectAsState()
    val camera by etat.carte.camera.collectAsState()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BoutonFlottant("Suivre ma position", onClick = { if (positionPermise) etat.carte.suivre() else actions.demandePosition() }) {
            PictoSport("crosshairs-gps", TenueSport.texte, 20.dp)
        }
        BoutonFlottant(if (en3d) "Passer en 2D" else "Passer en 3D", onClick = etat.carte::basculeVue3d) {
            Chiffre(if (en3d) "3D" else "2D", 14.sp, TenueSport.texte, poids = FontWeight.Medium)
        }
        // La légende du sport affiché (croquis 188).
        BoutonFlottant("Légende de la carte", onClick = { etat.sport.legende.value = !etat.sport.legende.value }) { Chiffre("?", 18.sp, TenueSport.texte, poids = FontWeight.Medium) }
        val nord = orientation == Orientation.NORD
        val cap = camera?.cap ?: 0.0
        if (nord || minOf(((cap % 360) + 360) % 360, 360 - ((cap % 360) + 360) % 360) > 1.0) {
            BoutonFlottant(if (nord) "Carte dans le sens de la route" else "Carte orientée au nord", onClick = etat.carte::basculeOrientation) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) { PictoSport("compass-outline", TenueSport.texte, 20.dp); Spacer(Modifier.height(1.dp)); Mot("Nord") }
            }
        }
    }
}

@Composable
private fun Mot(t: String) =
    Text(t, style = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 9.5.sp, lineHeight = 11.5.sp, color = TenueSport.pale), maxLines = 1)
