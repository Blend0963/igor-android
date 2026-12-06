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
import work.igor.voiture.ecrans.Section

/*
 * Réglages → Igor → « Micro de Parler à Igor » : la source, puis la méthode. Fait pour la colonne de droite des
 * réglages, qui défile : aucune hauteur imposée, aucun poids.
 */
@Composable
fun PageMicro(choisi: ReglageMicro, onChoix: (ReglageMicro) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Entete("Micro de Parler à Igor", ChoixMicro.AIDE)
        Groupe {
            SourceMicro.entries.forEachIndexed { i, s ->
                if (i > 0) Filet()
                val detail = if (s == SourceMicro.Automatique) "MIC, puis VR, VC, CAMCORDER, DEFAULT ; une source muette est remplacée" else ""
                Ligne(s.nom, detail = detail, onClick = { onChoix(choisi.copy(source = s)) }) {
                    if (s == choisi.source) Picto(Icone.Coche, Couleurs.vert, 24.dp, Modifier.padding(start = 12.dp))
                }
            }
        }
        Section("Méthode", Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp))
        Groupe {
            MethodeMicro.entries.forEachIndexed { i, m ->
                if (i > 0) Filet()
                Ligne(m.nom, detail = m.detail, onClick = { onChoix(choisi.copy(methode = m)) }) {
                    if (m == choisi.methode) Picto(Icone.Coche, Couleurs.vert, 24.dp, Modifier.padding(start = 12.dp))
                }
            }
        }
    }
}
