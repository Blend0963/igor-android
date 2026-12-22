package work.igor.voiture.ecrans.route

import work.igor.theme.fondEcran
import work.igor.theme.verre
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.LieuTrame
import work.igor.voiture.ecrans.Bouton
import work.igor.voiture.ecrans.BoutonPicto
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.guidage.EtapesAutoradio

/**
 * La fenêtre « Étapes » de l'autoradio (croquis 152), en plein écran : les étapes dans l'ordre où la voiture y passera,
 * chacune monte, descend ou s'en va ; « Remettre l'ordre automatique » (au moins de chemin) ; « Ajouter une étape »
 * sous trois. Chaque geste part au téléphone, qui recalcule ; la liste suit la trame qu'il renvoie.
 */
@Composable
fun FenetreEtapes(etapes: List<LieuTrame>, onGeste: (GesteTrajet) -> Unit, onAjouter: () -> Unit, onFerme: () -> Unit, modifier: Modifier = Modifier) {
    val n = etapes.size
    Column(modifier.fillMaxSize().background(fondEcran(autoradio = true)).padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().height(CIBLE), verticalAlignment = Alignment.CenterVertically) {
            BoutonPicto("Fermer les étapes", Icone.Retour, onClick = onFerme)
            Texte("Étapes", 26, modifier = Modifier.padding(start = 14.dp).weight(1f), lignes = 1)
            if (n > 1) Bouton("Remettre l'ordre automatique", k = Couleurs.cyan, modifier = Modifier.height(CIBLE)) { onGeste(EtapesAutoradio.auto(n)) }
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (n == 0) Texte("Plus d'étape sur ce trajet.", 18, Couleurs.pale, modifier = Modifier.padding(top = 12.dp))
            etapes.forEachIndexed { i, e ->
                Row(
                    Modifier.fillMaxWidth().height(CIBLE + 8.dp).verre(12.dp)
                        .border(1.dp, Couleurs.trait, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Couleurs.violet.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                        Texte("${i + 1}", 18, Couleurs.violet)
                    }
                    Texte(e.nom, 19, modifier = Modifier.weight(1f), lignes = 1)
                    if (n > 1) {
                        BoutonPicto("Monter l'étape", Icone.Monter, if (i > 0) null else Couleurs.sourd) { EtapesAutoradio.monte(n, i)?.let(onGeste) }
                        BoutonPicto("Descendre l'étape", Icone.Descendre, if (i < n - 1) null else Couleurs.sourd) { EtapesAutoradio.descend(n, i)?.let(onGeste) }
                    }
                    BoutonPicto("Retirer l'étape", Icone.Fermer, Couleurs.rouge) { EtapesAutoradio.retire(n, i)?.let(onGeste) }
                }
            }
        }
        if (EtapesAutoradio.peutAjouter(n)) Bouton("Ajouter une étape", Icone.Plus, Couleurs.cyan, Modifier.fillMaxWidth().height(CIBLE), onClick = onAjouter)
    }
}
