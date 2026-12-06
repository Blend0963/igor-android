package work.igor.voiture.ecrans.parler

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import work.igor.voiture.ecrans.Bouton
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Entete
import work.igor.voiture.ecrans.Filet
import work.igor.voiture.ecrans.Groupe
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Texte

/*
 * Réglages → Igor → Tester le micro (retour d'essai du 6 décembre : « Parler à Igor » n'entend rien sur l'autoradio).
 * Chaque source du micro est ouverte une seconde, à 16 puis 48 kHz, et sa crête mesurée ; le propriétaire envoie une
 * capture du tableau. Fait pour la colonne de droite des réglages, qui défile : treize lignes de 26 dp environ.
 */
@Composable
fun PageEssaiMicro(essai: EssaiMicroVu?, onLance: () -> Unit) {
    Column {
        // Le bouton à côté du titre : le tableau entier tient sur un écran de 1024 × 600 (une seule capture à envoyer).
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Entete("Tester le micro", "Parlez sans arrêt pendant l'essai (15 s environ) : chaque source du micro est écoutée une seconde.")
            }
            val enCours = essai?.enCours == true
            Bouton(
                if (enCours) "Essai en cours…" else "Lancer l'essai", Icone.Relire, Couleurs.ambre, Modifier.padding(start = 12.dp).height(CIBLE),
                actif = !enCours, onClick = onLance,
            )
        }
        if (essai == null) return@Column
        Texte(
            listOfNotNull(essai.appareil, essai.autres?.let { "autres enregistrements actifs : $it" }).joinToString(" · "),
            14, Couleurs.pale, lignes = 1, modifier = Modifier.padding(bottom = 4.dp),
        )
        Groupe {
            Rangee(listOf("Source", "Lecture", "Crête", "Moyenne", "Résultat"), Couleurs.pale)
            for (l in essai.lignes) {
                Filet()
                Rangee(EssaiMicro.cellules(l), couleur(l))
            }
        }
        if (!essai.enCours && essai.lignes.isNotEmpty()) {
            Texte(EssaiMicro.resume(essai.lignes), 15, Couleurs.texte, lignes = 2, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

private fun couleur(l: LigneEssaiMicro): Color = when {
    l.refus != null || l.muetParAndroid -> Couleurs.rouge
    else -> when (EssaiMicro.classe(l.crete ?: 0)) {
        Classe.Muet -> Couleurs.rouge
        Classe.TresFaible, Classe.Faible -> Couleurs.ambre
        Classe.Bon -> Couleurs.vert
    }
}

/** Une rangée du tableau : la source et la lecture en clair, les chiffres, puis le résultat en couleur. */
@Composable
private fun Rangee(cases: List<String>, k: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Texte(cases[0], 13, lignes = 1, modifier = Modifier.width(158.dp))
        Texte(cases[1], 13, Couleurs.pale, lignes = 1, modifier = Modifier.width(150.dp))
        Texte(cases[2], 13, lignes = 1, modifier = Modifier.width(52.dp))
        Texte(cases[3], 13, lignes = 1, modifier = Modifier.width(62.dp))
        Texte(cases[4], 13, k, lignes = 2, modifier = Modifier.weight(1f))
    }
}
