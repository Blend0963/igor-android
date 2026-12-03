package work.igor.explorer.ecrans.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * « Où allez-vous ? » (croquis 59, image 1 ; croquis 63, B2) : la maison à gauche (retour aux tableaux), le texte
 * (ouvre la recherche), l'œil à droite (parler à Igor). 52 dp, coins de 16, voile sombre, filet.
 */
@Composable
fun BarreRecherche(texte: String, onMaison: () -> Unit, onChercher: () -> Unit, onIgor: () -> Unit, modifier: Modifier = Modifier) {
    val forme = RoundedCornerShape(16.dp)
    Row(
        modifier.fillMaxWidth().height(52.dp).clip(forme).background(Couleurs.carteVoile).border(1.dp, Couleurs.trait, forme)
            .clickable(role = Role.Button, onClick = onChercher).padding(start = 8.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Pastille("Revenir à la Maison", onMaison) { Picto("home-outline", Couleurs.texte, 21.dp) }
        Spacer(Modifier.width(10.dp))
        Texte(texte, Couleurs.pale, 16.sp, Modifier.weight(1f), lignes = 1)
        Pastille("Demander à Igor", onIgor) { Oeil(20.dp) }
    }
}

@Composable
private fun Pastille(nom: String, onClick: () -> Unit, contenu: @Composable () -> Unit) =
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(Couleurs.carte2)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = nom },
        contentAlignment = Alignment.Center,
    ) { contenu() }
