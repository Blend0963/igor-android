package work.igor.voiture.ecrans.degrade

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import work.igor.commun.reprise.BoutonReprise
import work.igor.commun.reprise.EncartReprise
import work.igor.voiture.ecrans.AuTrait
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.Picto
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.bosse
import work.igor.voiture.ecrans.habilleNombres
import work.igor.voiture.ecrans.relief
import work.igor.voiture.ecrans.touche

/**
 * « Reprendre le trajet ? » et le bandeau « Trajet repris » : une petite carte au-dessus de la barre du bas, entre la
 * colonne du guidage et celle de la recherche, comme les autres cartes de l'autoradio. La croix l'efface tout de suite.
 */
@Composable
fun EncartRepriseTrajet(e: EncartReprise, onReponse: (Boolean?) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.bosse(30.dp).padding(start = 26.dp, end = 14.dp, top = 14.dp, bottom = 14.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Mot(e.titre, 24f, lignes = 1)
                if (e.detail.isNotEmpty()) Mot(habilleNombres(e.detail), 18f, Tons.gris, lignes = 1)
            }
            if (!e.question) for (b in e.boutons) Choix(b, Modifier.width(190.dp), onReponse)
            Box(Modifier.size(64.dp).relief(32.dp).touche("Fermer") { onReponse(null) }, Alignment.Center) { AuTrait(Trait.Croix, Tons.texte, 28.dp) }
        }
        if (e.question) Row(Modifier.fillMaxWidth().padding(end = 12.dp), Arrangement.spacedBy(14.dp)) { for (b in e.boutons) Choix(b, Modifier.weight(1f), onReponse) }
    }
}

@Composable
private fun Choix(b: BoutonReprise, modifier: Modifier, onReponse: (Boolean?) -> Unit) =
    Box(modifier.height(64.dp).relief(32.dp).touche(b.texte) { onReponse(b.reprendre) }, Alignment.Center) { Mot(habilleNombres(b.texte), 21f, if (b.principal) Couleurs.cyan else Tons.texte, lignes = 1) }

/** La carte à sa place. Rien ne couvre les côtés : la recherche, le guidage et les portails restent sous le doigt. */
@Composable
fun BoxScope.CoucheReprise(e: EncartReprise, onReponse: (Boolean?) -> Unit) =
    EncartRepriseTrajet(e, onReponse, Modifier.align(Alignment.BottomCenter).padding(bottom = 112.dp).fillMaxWidth().padding(horizontal = 326.dp))

/** « 2 pauses · 25 min » : la pastille du trajet cumulé (à côté du titre de la carte du trajet). Rien sans pause. */
@Composable
fun PastillePauses(texte: String, modifier: Modifier = Modifier) {
    if (texte.isEmpty()) return
    Row(modifier.relief(9.dp).padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Picto(Icone.Pause, Couleurs.pale, 14.dp, Modifier.padding(end = 5.dp))
        Texte(texte, 13, Couleurs.pale, lignes = 1)
    }
}
