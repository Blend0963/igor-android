package work.igor.voiture.ecrans.can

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
import work.igor.voiture.can.AvisSonde
import work.igor.voiture.can.SondeCanVue
import work.igor.voiture.ecrans.Bouton
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Entete
import work.igor.voiture.ecrans.Filet
import work.igor.voiture.ecrans.Groupe
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Ligne
import work.igor.voiture.ecrans.LigneInterrupteur
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.Voyant

/** Réglages → Voiture · OBD → Test complet du boîtier CAN (croquis 250) : une ligne par piste, lisible sur une seule photo. */
@Composable
fun PageSondeCan(s: SondeCanVue?, onMarche: (Boolean) -> Unit) = Column {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Entete("Test complet du boîtier CAN", if (s?.enCours == true) "En cours · ${s.secondes / 60} min ${"%02d".format(s.secondes % 60)} s sur 5 min" else "Lecture seule, 5 min au plus, aucune commande envoyée à la voiture")
        }
        Bouton(
            if (s?.enCours == true) "Arrêter" else if (s == null) "Lancer le test" else "Relancer", Icone.Relire, Couleurs.ambre,
            Modifier.padding(start = 12.dp).height(CIBLE), onClick = { onMarche(s?.enCours != true) },
        )
    }
    if (s == null) Groupe {
        listOf(
            "Moteur allumé, puis lancer le test",
            "Ouvrir les consommations avec le bouton du volant, pendant 10 s, à l'arrêt",
            "Rouler 3 min avec la page des consommations ouverte",
            "Résultat ici, rapport complet dans le dossier Téléchargements",
        ).forEachIndexed { i, t ->
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                Texte("${i + 1}", 17, Couleurs.ambre, modifier = Modifier.width(28.dp))
                Texte(t, 17, lignes = 2)
            }
        }
    } else {
        Groupe {
            for (l in s.lignes) Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Voyant(when (l.avis) { AvisSonde.Bon -> Couleurs.vert; AvisSonde.Partiel -> Couleurs.ambre; AvisSonde.Aucun -> Couleurs.rouge; AvisSonde.Attente -> Couleurs.sourd }, Modifier.size(9.dp), petit = true)
                Texte(l.nom, 14, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 10.dp).width(168.dp))
                Texte(l.detail, 14, lignes = 2, modifier = Modifier.weight(1f))
            }
        }
        s.fichier?.let { Texte("Rapport : $it", 14, Couleurs.pale, modifier = Modifier.padding(top = 8.dp), lignes = 2) }
    }
}

/** Réglages → Voiture · OBD → Boutons du volant (croquis 250). */
@Composable
fun PageVolant(allume: Boolean, autorise: Boolean, onChange: (Boolean) -> Unit) = Column {
    Entete("Boutons du volant", "Les pages d'Igor à la place de celles de l'autoradio")
    Groupe {
        LigneInterrupteur("Boutons du volant", allume, "Igor lit seulement le texte affiché par le boîtier CAN", onChange = onChange)
        if (allume) {
            Filet()
            if (autorise) Ligne("Accès Accessibilité", "autorisé ✓", couleurValeur = Couleurs.vert)
            else Ligne("Accès Accessibilité", "à autoriser ›", detail = "« Igor · boutons du volant », en haut de la page d'Android", couleurValeur = Couleurs.ambre, onClick = { onChange(true) })
        }
    }
    Groupe(Modifier.padding(top = 10.dp)) {
        Ligne("Bouton du téléphone", "Igor écoute", detail = "la page d'avant revient, avec la barre du bas")
        Filet()
        Ligne("Bouton des consommations", "Ordinateur de bord", detail = "retour seul après 15 s")
    }
}
