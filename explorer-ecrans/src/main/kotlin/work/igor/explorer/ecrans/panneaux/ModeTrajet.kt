package work.igor.explorer.ecrans.panneaux

import work.igor.explorer.ecrans.ui.*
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import kotlinx.coroutines.delay
import work.igor.commun.explorer.Formats
import work.igor.commun.explorer.SocleTrajets
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.ModeExplorer
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Texte

/*
 * Le mode trajet (socle, croquis 59, image 8) : la carte suit la voiture et dessine le parcours en rouge, sans guidage.
 * Le tracé, la détection du socle et l'envoi à igor-geo sont dans le module telephone (SocleLink) et dans commun
 * (Socle.kt) ; LiaisonTrajets fait passer Explorer en mode trajet et dessine le tracé.
 */

/** En haut : « Trajet en cours » (le rond rouge), et « hors ligne » en ambre quand le réseau manque. */
@Composable
fun EnTeteTrajet(etat: ExplorerEtat, modifier: Modifier = Modifier) {
    val horsLigne by etat.trajetEnCours.horsLigne.collectAsState()
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.clip(RoundedCornerShape(10.dp)).background(Couleurs.carteVoile).padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Picto("record-circle", Couleurs.rouge, 16.dp)
            Spacer(Modifier.width(6.dp))
            Texte("Trajet en cours", Couleurs.texte, 13.sp)
        }
        Spacer(Modifier.weight(1f))
        if (horsLigne) Row(Modifier.clip(RoundedCornerShape(10.dp)).background(Couleurs.teinte(Couleurs.ambre, 0.2f))
            .border(1.dp, Couleurs.ambre.copy(alpha = .45f), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Picto("cloud-off-outline", Couleurs.ambre, 15.dp)
            Spacer(Modifier.width(6.dp))
            Texte("hors ligne", Couleurs.ambre, 13.sp)
        }
    }
}

/** En bas, à la place de la barre : vitesse, durée, distance en gros, et Recentrer, Explorer, Terminer. */
@Composable
fun BarreTrajet(etat: ExplorerEtat, ctx: ContexteExplorer, modifier: Modifier = Modifier) {
    val e = etat.trajetEnCours
    val pos by etat.carte.position.collectAsState()
    val distance by e.distanceM.collectAsState()
    val debut by e.debut.collectAsState()
    // La durée avance d'elle-même (une fois toutes les 15 s suffit pour des minutes).
    var maintenant by remember { mutableLongStateOf(e.maintenant()) }
    LaunchedEffect(debut) { while (true) { maintenant = e.maintenant(); delay(15_000) } }
    val duree = debut?.let { ((maintenant - it).coerceAtLeast(0) / 60_000).toString() }
    val dist = Formats.distance(distance)
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Couleurs.carte)
            .border(1.dp, Couleurs.trait, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .windowInsetsPadding(WindowInsets.navigationBars).padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 18.dp),
    ) {
        Row(Modifier.fillMaxWidth()) {
            Chiffre("vitesse", pos?.vitesse?.let(Formats::vitesse) ?: "–", "km/h", Modifier.weight(1.15f), 52)
            Chiffre("durée", duree ?: "–", "min", Modifier.weight(1f))
            Chiffre("distance", dist.substringBefore(' '), dist.substringAfter(' ', ""), Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Action("Recentrer", "crosshairs-gps", Couleurs.texte, Modifier.weight(1f)) { etat.carte.suivre() }
            Action("Explorer", "magnify", Couleurs.texte, Modifier.weight(1f)) { etat.passeEnMode(ModeExplorer.EXPLORATION) }
            Action("Terminer", "stop", Couleurs.rouge, Modifier.weight(1f)) {
                // Le téléphone ferme le trajet (il part vers Igor) ; Explorer revient à l'exploration.
                SocleTrajets.termine?.invoke()
                etat.passeEnMode(ModeExplorer.EXPLORATION)
            }
        }
    }
}

@Composable
private fun Chiffre(nom: String, valeur: String, unite: String, modifier: Modifier, taille: Int = 40) = Column(modifier) {
    Texte(nom, Couleurs.sourd, 12.sp)
    Row(verticalAlignment = Alignment.Bottom) {
        Texte(valeur, Couleurs.texte, taille.sp, poids = FontWeight.Light, lignes = 1)
        Texte(" $unite", Couleurs.pale, 15.sp, Modifier.padding(bottom = (taille / 7).dp), lignes = 1)
    }
}

@Composable
private fun Action(nom: String, picto: String, c: Color, modifier: Modifier, onClick: () -> Unit) {
    val forme = RoundedCornerShape(14.dp)
    Column(
        modifier.height(62.dp).clip(forme).background(Couleurs.carte2).border(1.dp, Couleurs.trait, forme).clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Picto(picto, if (c == Couleurs.texte) Couleurs.pale else c, 20.dp)
        Spacer(Modifier.height(5.dp))
        Texte(nom, c, 13.sp)
    }
}
