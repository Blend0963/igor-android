package work.igor.voiture.ecrans.degrade

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import work.igor.voiture.ecrans.Carte
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Niveau
import work.igor.voiture.ecrans.Picto
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.Titre

/*
 * L'état hors ligne « véhicule seulement » (croquis 68, écran 9 ; inventaire § 5.4) : Igor injoignable ou autoradio
 * non appairé → ni guidage, ni frise, ni boutons du GPS, ni messages. Restent ce que l'OBD lit sur place, dit par
 * [CarteVehicule], et l'encart [EncartHorsLigne] qui dit pourquoi et que le téléphone guide.
 */

/** Ce que dit l'encart. [depuisMs] : depuis quand le site ne répond plus ; [essaiDansMs] : le prochain essai. */
data class VueHorsLigne(val appaire: Boolean = true, val depuisMs: Long? = null, val essaiDansMs: Long? = null)

/** Une ligne du véhicule : « eau · 88 °C » en vert. */
data class LigneVehicule(val icone: Icone, val nom: String, val valeur: String, val niveau: Niveau = Niveau.Inconnu)

@Composable
fun EncartHorsLigne(vue: VueHorsLigne, modifier: Modifier = Modifier) {
    Carte(modifier, bord = Couleurs.ambre.copy(alpha = 0.6f), pointille = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Trace(Fleches.HORS_LIGNE, Couleurs.ambre, 26.dp, Modifier.padding(end = 8.dp))
            Texte(if (vue.appaire) "Hors ligne" else "Non appairé", 17, Couleurs.ambre, lignes = 1)
        }
        Texte(if (vue.appaire) TextesDegrade.horsLigne(vue.depuisMs) else TextesDegrade.NON_APPAIRE, 15, lignes = 3, modifier = Modifier.padding(top = 10.dp))
        Texte(if (vue.appaire) TextesDegrade.GUIDAGE_TELEPHONE else TextesDegrade.APPAIRER, 14, Couleurs.pale, lignes = 3, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.weight(1f).size(1.dp))
        val essai = if (vue.appaire) TextesDegrade.essai(vue.essaiDansMs) else ""
        if (essai.isNotEmpty()) Texte(essai, 13, Couleurs.sourd, lignes = 1, modifier = Modifier.padding(top = 8.dp))
    }
}

/** « Véhicule · lu par l'OBD » : quelques lignes, chacune dans la couleur de son niveau. */
@Composable
fun CarteVehicule(lignes: List<LigneVehicule>, modifier: Modifier = Modifier) {
    Carte(modifier) {
        Titre("Véhicule", "lu par l'OBD")
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            for (l in lignes) {
                Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                    Picto(l.icone, Couleurs.pale, 20.dp, Modifier.padding(end = 10.dp))
                    Texte(l.nom, 15, Couleurs.pale, lignes = 1, modifier = Modifier.weight(1f))
                    Texte(l.valeur, 16, if (l.niveau == Niveau.Inconnu) Couleurs.texte else Couleurs.de(l.niveau), FontWeight.Normal, lignes = 1)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Couleurs.trait))
            }
        }
    }
}
