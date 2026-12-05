package work.igor.voiture.ecrans.parler

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Entete
import work.igor.voiture.ecrans.Filet
import work.igor.voiture.ecrans.Groupe
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Ligne
import work.igor.voiture.ecrans.Picto
import work.igor.voiture.ecrans.Texte

/*
 * Réglages → Voix d'Igor : la sensibilité du micro de l'autoradio (décision du 5 décembre : automatique, avec un
 * réglage plus sensible / moins sensible). Fait pour la colonne de droite des réglages, qui défile : aucune hauteur
 * imposée, aucun poids. [essai] : la dernière lecture du micro si l'hôte écoute pendant le réglage (sinon rien).
 */
@Composable
fun ReglageSensibilite(choisie: Sensibilite, onChoix: (Sensibilite) -> Unit, essai: LectureMicro? = null, modifier: Modifier = Modifier) {
    Column(modifier) {
        Entete("Sensibilité du micro", "Quand Igor vous entend mal en roulant (« parlez plus fort »), essayez « plus sensible ».")
        Groupe {
            Sensibilite.entries.forEachIndexed { i, s ->
                if (i > 0) Filet()
                Ligne(s.nom, detail = s.detail, hauteur = 64.dp, onClick = { onChoix(s) }) {
                    if (s == choisie) Picto(Icone.Coche, Couleurs.vert, 24.dp, Modifier.padding(start = 12.dp))
                }
            }
        }
        if (essai != null) {
            Texte("Parlez pour essayer : le trait blanc est le seuil.", 14, Couleurs.pale, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
            BarreMicro(essai)
        }
    }
}
