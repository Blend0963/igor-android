package work.igor.voiture.ecrans.can

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import work.igor.voiture.can.EssaiCanVu
import work.igor.voiture.can.EtapeCan
import work.igor.voiture.can.VerdictCan
import work.igor.voiture.ecrans.Bouton
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Entete
import work.igor.voiture.ecrans.Groupe
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Texte

/**
 * Réglages → Voiture · OBD → Tester le boîtier CAN : Igor peut-il lire l'ordinateur de bord que l'autoradio affiche ?
 * Le résultat tient sur un écran de 1024 × 600, pour une seule photo.
 */
@Composable
fun PageEssaiCan(essai: EssaiCanVu?, onLance: () -> Unit, onArrete: () -> Unit) {
    val enCours = essai != null && essai.etape != EtapeCan.Fini
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Entete("Tester le boîtier CAN", "Lecture seule, 3 min au plus. Aucune commande envoyée à la voiture.") }
            if (essai?.etape == EtapeCan.Autorisation) Bouton("Accessibilité", modifier = Modifier.padding(start = 12.dp).height(CIBLE), onClick = onLance)
            Bouton(
                if (enCours) "Arrêter" else if (essai == null) "Lancer le test" else "Relancer", Icone.Relire, Couleurs.ambre,
                Modifier.padding(start = 12.dp).height(CIBLE), onClick = if (enCours) onArrete else onLance,
            )
        }
        if (essai == null || enCours) Etapes(essai?.etape)
        if (essai != null && essai.etape != EtapeCan.Autorisation && (!enCours || essai.fenetre != null)) Resultat(essai)
    }
}

@Composable
private fun Etapes(etape: EtapeCan?) = Groupe(Modifier.padding(bottom = 10.dp)) {
    val ici = when (etape) { EtapeCan.Autorisation -> 0; EtapeCan.Ecoute -> 1; else -> -1 }
    listOf(
        "Autoriser « Igor · test du boîtier CAN » dans la page Accessibilité d'Android (ouverte par Igor, 12 s au plus)",
        "Ouvrir les consommations avec le bouton du volant, pendant 5 s",
        "Revenir dans Igor : résultat ici, autorisation retirée",
    ).forEachIndexed { i, t ->
        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
            Texte("${i + 1}", 17, if (i == ici) Couleurs.ambre else Couleurs.pale, modifier = Modifier.width(28.dp))
            Texte(t, 17, if (ici < 0 || i == ici) Couleurs.texte else Couleurs.pale, lignes = 2)
        }
    }
}

@Composable
private fun Resultat(e: EssaiCanVu) {
    val (mot, k) = when (e.verdict) {
        VerdictCan.Lisible -> "Ordinateur de bord lisible par Igor" to Couleurs.vert
        VerdictCan.AutreTexte -> "Fenêtre lue, sans consommation" to Couleurs.ambre
        VerdictCan.SansTexte -> "Fenêtre vue, texte illisible" to Couleurs.ambre
        VerdictCan.Aucune -> "Aucune fenêtre vue" to Couleurs.rouge
    }
    Texte(mot, 20, k, lignes = 1, modifier = Modifier.padding(bottom = 6.dp))
    Groupe {
        val f = e.fenetre
        if (f != null) {
            Detail("Application", listOf(f.paquet, f.classe.substringAfterLast('.')).filter { it.isNotEmpty() }.joinToString(" · "), 2)
            Detail("Textes lus", f.textes.joinToString(" | ").ifEmpty { "aucun" }, 7)
            Detail("Valeurs changées", "${f.changements} fois", 1)
            Detail("Accès ouverts", f.acces?.joinToString(" · ")?.ifEmpty { "aucun" } ?: "non vérifié", 3)
        }
        if (e.autres.isNotEmpty()) Detail("Autres fenêtres", e.autres.joinToString(" · "), 2)
        Detail("Touches reçues", e.touches.joinToString(" · ").ifEmpty { "aucune" }, 2)
        Detail("Autoradio", e.appareil, 1)
    }
}

@Composable
private fun Detail(nom: String, valeur: String, lignes: Int) = Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
    Texte(nom, 13, Couleurs.pale, lignes = 1, modifier = Modifier.width(128.dp))
    Texte(valeur, 13, lignes = lignes, modifier = Modifier.weight(1f))
}
