package work.igor.explorer.ecrans.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
 * « Où allez-vous ? » (croquis 172, « e-ou ») : la maison à gauche (retour aux tableaux), le texte (ouvre la
 * recherche), l'œil à droite (parler à Igor). Une pilule de verre fumé de 56 dp ; la maison et l'œil gardent une
 * cible de 48 dp.
 */
@Composable
fun BarreRecherche(texte: String, onMaison: () -> Unit, onChercher: () -> Unit, onIgor: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().height(56.dp).verreCarte(RoundedCornerShape(28.dp))
            .clickable(role = Role.Button, onClick = onChercher).padding(start = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Pastille("Revenir à la Maison", onMaison) { Picto("home-outline", Couleurs.texte, 22.dp) }
        Texte(texte, Couleurs.pale, 17.sp, Modifier.weight(1f), lignes = 1)
        Pastille("Demander à Igor", onIgor) { OeilTrait(38.dp) }
    }
}

@Composable
private fun Pastille(nom: String, onClick: () -> Unit, contenu: @Composable () -> Unit) =
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = nom },
        contentAlignment = Alignment.Center,
    ) { contenu() }
