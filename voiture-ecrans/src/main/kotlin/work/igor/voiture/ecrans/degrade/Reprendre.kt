package work.igor.voiture.ecrans.degrade

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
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
import work.igor.commun.reprise.EncartReprise

/**
 * « Reprendre le trajet ? » et le bandeau « Trajet repris » (conception du 6 décembre 2026) : un encart posé par-dessus
 * TOUS les écrans de l'autoradio ([CoucheReprise], dans l'hôte), en bas à droite, loin de la colonne de guidage (les
 * flèches et la manœuvre sont à gauche). La question a deux gros boutons (« Oui », « Nouveau trajet ») ; le bandeau,
 * une minute, un seul bouton pour changer d'avis.
 */
@Composable
fun EncartRepriseTrajet(e: EncartReprise, onReponse: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val forme = RoundedCornerShape(20.dp)
    val fond = modifier.clip(forme).background(Couleurs.carte).border(1.5.dp, Couleurs.cyan.copy(alpha = if (e.question) 0.75f else 0.5f), forme)
    if (e.question) {
        Column(fond.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Picto(Icone.Reprendre, Couleurs.cyan, 26.dp, Modifier.padding(end = 10.dp))
                Texte(e.titre, 21, Couleurs.texte, FontWeight.Medium, lignes = 2)
            }
            Texte(e.detail, 16, Couleurs.pale, lignes = 1, modifier = Modifier.padding(top = 4.dp))
            if (e.pied.isNotEmpty()) Texte(e.pied, 13, Couleurs.sourd, lignes = 1, modifier = Modifier.padding(top = 2.dp))
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (b in e.boutons) {
                    Bouton(
                        b.texte, if (b.principal) Icone.Coche else null, if (b.principal) Couleurs.cyan else null,
                        Modifier.weight(if (b.principal) 1f else 1.4f).height(GROS_BOUTON),
                    ) { onReponse(b.reprendre) }
                }
            }
        }
    } else {
        Row(fond.padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Picto(if (e.boutons.firstOrNull()?.reprendre == false) Icone.Reprendre else Icone.Coche, Couleurs.cyan, 24.dp, Modifier.padding(end = 10.dp))
            Column(Modifier.weight(1f)) {
                Texte(e.titre, 18, Couleurs.texte, FontWeight.Medium, lignes = 1)
                if (e.detail.isNotEmpty()) Texte(e.detail, 14, Couleurs.pale, lignes = 1)
            }
            for (b in e.boutons) Bouton(b.texte, null, null, Modifier.padding(start = 10.dp).height(BOUTON_BANDEAU)) { onReponse(b.reprendre) }
        }
    }
}

/** L'encart à sa place, par-dessus l'écran : en bas à droite, d'une largeur qui laisse voir la colonne de guidage. */
@Composable
fun CoucheReprise(e: EncartReprise, onReponse: (Boolean) -> Unit) {
    Box(Modifier.fillMaxSize().padding(end = 14.dp, bottom = 14.dp), contentAlignment = Alignment.BottomEnd) {
        EncartRepriseTrajet(e, onReponse, Modifier.width(if (e.question) LARGEUR_QUESTION else LARGEUR_BANDEAU))
    }
}

private val GROS_BOUTON = 64.dp
private val BOUTON_BANDEAU = 64.dp
private val LARGEUR_QUESTION = 440.dp
private val LARGEUR_BANDEAU = 420.dp

/** « 2 pauses · 25 min » : la pastille du trajet cumulé (à côté du titre de la carte du trajet). Rien sans pause. */
@Composable
fun PastillePauses(texte: String, modifier: Modifier = Modifier) {
    if (texte.isEmpty()) return
    Row(modifier.clip(RoundedCornerShape(9.dp)).background(Couleurs.carte2).padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Picto(Icone.Pause, Couleurs.pale, 14.dp, Modifier.padding(end = 5.dp))
        Texte(texte, 13, Couleurs.pale, lignes = 1)
    }
}
