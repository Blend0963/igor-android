package work.igor.voiture.ecrans

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import work.igor.commun.explorer.guidage.ChoixVoix

/**
 * Réglages → GPS → « Voix du guidage » : Igor (par défaut ; Android prend le relais si sa voix tarde ou manque) ou
 * Android. Dessous, qui parle en ce moment et pourquoi (`QuiParle`).
 */
@Composable
internal fun ReglageVoixGuidage(v: Vue) {
    val r = v.reglages
    Section("Voix du guidage", Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp))
    Groupe {
        Ligne("Igor", detail = "sa voix, demandée au site ; Android prend le relais si elle tarde", hauteur = 64.dp,
            onClick = { v.geste(GesteAutoradio.VoixGuidage(ChoixVoix.IGOR)) }) {
            if (r.voixGuidage == ChoixVoix.IGOR) Picto(Icone.Coche, Couleurs.vert, 24.dp, Modifier.padding(start = 12.dp))
        }
        Filet()
        Ligne("Android", detail = "la synthèse vocale de l'autoradio, sans le site", hauteur = 64.dp,
            onClick = { v.geste(GesteAutoradio.VoixGuidage(ChoixVoix.TELEPHONE)) }) {
            if (r.voixGuidage == ChoixVoix.TELEPHONE) Picto(Icone.Coche, Couleurs.vert, 24.dp, Modifier.padding(start = 12.dp))
        }
    }
    r.quiParleGuidage?.let { Texte(it, 14, Couleurs.pale, lignes = 2, modifier = Modifier.padding(start = 4.dp, top = 8.dp)) }
}
