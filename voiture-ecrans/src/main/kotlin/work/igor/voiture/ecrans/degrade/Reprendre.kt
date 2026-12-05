package work.igor.voiture.ecrans.degrade

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import work.igor.voiture.ecrans.Bouton
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Picto
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.trajet.QuestionReprise

/**
 * « Reprendre le trajet ? » (SuiviReprise : arrêt de 45 min à 3 h, ou plus court sans indice de reprise) : un
 * encart à poser en haut de la colonne de droite ou du milieu, jamais en plein écran. « Oui » cumule le trajet au
 * précédent, « Nouveau trajet » le laisse seul ; sans réponse, il s'efface au bout de 10 min (nouveau trajet).
 */
@Composable
fun EncartReprendre(question: QuestionReprise, onOui: () -> Unit, onNouveau: () -> Unit, modifier: Modifier = Modifier) {
    val forme = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(forme).background(Couleurs.teinte(Couleurs.cyan, 0.12f)).border(1.dp, Couleurs.cyan.copy(alpha = 0.55f), forme)
            .padding(horizontal = 13.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Picto(Icone.Reprendre, Couleurs.cyan, 22.dp, Modifier.padding(end = 8.dp))
            Texte("Reprendre le trajet ?", 18, Couleurs.texte, FontWeight.Medium, lignes = 1)
        }
        Texte(TextesDegrade.question(question), 14, Couleurs.pale, lignes = 1, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Bouton("Oui", Icone.Coche, Couleurs.cyan, Modifier.weight(1f), onClick = onOui)
            Bouton("Nouveau trajet", null, null, Modifier.weight(1.6f), onClick = onNouveau)
        }
    }
}

/** « 2 pauses · 25 min » : la pastille du trajet cumulé (à côté du titre de la carte du trajet). Rien sans pause. */
@Composable
fun PastillePauses(texte: String, modifier: Modifier = Modifier) {
    if (texte.isEmpty()) return
    Row(modifier.clip(RoundedCornerShape(9.dp)).background(Couleurs.carte2).padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Picto(Icone.Pause, Couleurs.pale, 14.dp, Modifier.padding(end = 5.dp))
        Texte(texte, 13, Couleurs.pale, lignes = 1)
    }
}
