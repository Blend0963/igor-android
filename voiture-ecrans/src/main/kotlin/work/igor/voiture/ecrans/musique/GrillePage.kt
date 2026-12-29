package work.igor.voiture.ecrans.musique

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import work.igor.theme.creux
import work.igor.voiture.ecrans.AuTrait
import work.igor.voiture.ecrans.BoutonPicto
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.cible
import work.igor.voiture.ecrans.relief

/*
 * La grille des pages Musique et Téléphone : le retour et la recherche sur une ligne, puis deux panneaux qui commencent et
 * finissent à la même hauteur.
 */

@Composable
internal fun EnTetePage(fermer: String, chercher: String, invite: String, texte: String, saisie: Boolean, onFerme: () -> Unit, onCherche: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(CIBLE), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        BoutonPicto(fermer, Icone.Retour, onClick = onFerme)
        Row(Modifier.weight(1f).fillMaxHeight().creux(14.dp).cible(chercher, onClick = onCherche).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            AuTrait(Trait.Loupe, Couleurs.pale, 22.dp)
            Texte(if (texte.isEmpty() && !saisie) invite else texte + if (saisie) "|" else "", 22, if (texte.isEmpty()) Couleurs.sourd else Couleurs.texte, lignes = 1, modifier = Modifier.padding(start = 12.dp).weight(1f))
        }
    }
}

/** [seulDroite] : le clavier est ouvert, la liste a toute la largeur. */
@Composable
internal fun CoupleDePanneaux(modifier: Modifier, seulDroite: Boolean, gauche: @Composable ColumnScope.() -> Unit, droite: @Composable ColumnScope.() -> Unit) {
    Row(modifier, Arrangement.spacedBy(12.dp)) {
        if (!seulDroite) Column(Modifier.width(370.dp).fillMaxHeight().relief(22.dp).padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally, gauche)
        Column(Modifier.weight(1f).fillMaxHeight().relief(22.dp).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp), content = droite)
    }
}
