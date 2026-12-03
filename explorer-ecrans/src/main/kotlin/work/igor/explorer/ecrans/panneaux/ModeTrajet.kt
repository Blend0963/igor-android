package work.igor.explorer.ecrans.panneaux

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.Formats
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.ModeExplorer
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Texte

/*
 * Le mode trajet (socle, croquis 59, image 8) : la carte suit la voiture et dessine le parcours en rouge, sans guidage.
 * Ce fichier n'en pose que la place (en-tête et barre du bas) ; l'équipe du mode trajet le construit (le tracé, la
 * détection du socle, l'envoi du trajet à igor-geo).
 */

/** En haut : « Trajet en cours », et « hors ligne » en ambre quand le réseau manque. */
@Composable
fun EnTeteTrajet(etat: ExplorerEtat, modifier: Modifier = Modifier) {
    val horsLigne by etat.trajetEnCours.horsLigne.collectAsState()
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.clip(RoundedCornerShape(10.dp)).background(Couleurs.carteVoile).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(Couleurs.rouge))
            Spacer(Modifier.width(8.dp))
            Texte("Trajet en cours", Couleurs.texte, 14.sp)
        }
        Spacer(Modifier.weight(1f))
        if (horsLigne) Texte("hors ligne", Couleurs.ambre, 13.sp,
            Modifier.clip(RoundedCornerShape(10.dp)).background(Couleurs.teinte(Couleurs.ambre, 0.2f)).border(1.dp, Couleurs.ambre.copy(alpha = .5f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp))
    }
}

/** En bas, à la place de la barre : vitesse, durée, distance en gros, et Recentrer, Explorer, Terminer. */
@Composable
fun BarreTrajet(etat: ExplorerEtat, ctx: ContexteExplorer, modifier: Modifier = Modifier) {
    val pos by etat.carte.position.collectAsState()
    val distance by etat.trajetEnCours.distanceM.collectAsState()
    val debut by etat.trajetEnCours.debut.collectAsState()
    val duree = debut?.let { (System.currentTimeMillis() - it) / 1000.0 }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Couleurs.carte)
            .windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(Modifier.fillMaxWidth()) {
            Chiffre("vitesse", pos?.vitesse?.let(Formats::vitesse) ?: "–", "km/h", Modifier.weight(1f))
            Chiffre("durée", duree?.let { (it / 60).toInt().toString() } ?: "–", "min", Modifier.weight(1f))
            Chiffre("distance", Formats.distance(distance).substringBefore(' '), Formats.distance(distance).substringAfter(' '), Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Action("Recentrer", "crosshairs-gps", Couleurs.texte, Modifier.weight(1f)) { etat.carte.suivre() }
            Action("Explorer", "magnify", Couleurs.texte, Modifier.weight(1f)) { etat.passeEnMode(ModeExplorer.EXPLORATION) }
            Action("Terminer", "close", Couleurs.rouge, Modifier.weight(1f)) { etat.passeEnMode(ModeExplorer.EXPLORATION) }
        }
    }
}

@Composable
private fun Chiffre(nom: String, valeur: String, unite: String, modifier: Modifier) = Column(modifier) {
    Texte(nom, Couleurs.pale, 12.sp)
    Row(verticalAlignment = Alignment.Bottom) {
        Texte(valeur, Couleurs.texte, 40.sp, poids = FontWeight.Light)
        Texte(" $unite", Couleurs.pale, 15.sp, Modifier.padding(bottom = 6.dp))
    }
}

@Composable
private fun Action(nom: String, picto: String, c: Color, modifier: Modifier, onClick: () -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    Column(
        modifier.height(62.dp).clip(forme).background(Couleurs.carte2).border(1.dp, Couleurs.trait, forme).clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Picto(picto, c, 21.dp)
        Spacer(Modifier.height(5.dp))
        Texte(nom, c, 13.sp)
    }
}
