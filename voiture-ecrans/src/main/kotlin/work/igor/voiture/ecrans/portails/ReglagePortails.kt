package work.igor.voiture.ecrans.portails

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import work.igor.theme.clavier.ClavierIgor
import work.igor.theme.clavier.EtatClavier
import work.igor.theme.clavier.Touche
import work.igor.theme.creux
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Entete
import work.igor.voiture.ecrans.Filet
import work.igor.voiture.ecrans.Groupe
import work.igor.voiture.ecrans.Ligne
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.portail.PortailVu

/** Le nom en cours de saisie ; [numero] null : rien n'est ouvert. */
class EtatNomsPortails(numero: Int? = null, nom: String = "") {
    var numero by mutableStateOf(numero)
        private set
    var nom by mutableStateOf(nom)
        private set
    val clavier = EtatClavier()

    fun ouvre(p: PortailVu) { if (numero == p.numero) numero = null else { numero = p.numero; nom = p.nom.orEmpty() } }

    /** Une touche du clavier d'Igor ; « Enregistrer » donne le nom à garder. */
    fun tape(t: Touche): String? {
        if (t == Touche.Valider) { numero = null; return PortailVu.nomPropre(nom).orEmpty() }
        nom = clavier.tape(nom, t).take(PortailVu.NOM_MAX)
        return null
    }
}

/** Réglages → Cet écran → Noms des portails : chaque nom se choisit ici et reste dans l'autoradio. */
@Composable
internal fun ReglagePortails(portails: List<PortailVu>, etat: EtatNomsPortails = remember { EtatNomsPortails() }, onNomme: (Int, String) -> Unit) {
    Entete("Noms des portails", "Gardés dans l'autoradio. Un champ vide reprend le nom d'origine.")
    if (portails.isEmpty()) { Texte("Aucun portail : ni boîtier branché, ni interphone réglé dans Igor.", 18, Couleurs.pale); return }
    Groupe {
        portails.forEachIndexed { i, p ->
            if (i > 0) Filet()
            Ligne(p.nom ?: SANS_NOM, if (etat.numero == p.numero) "" else "Modifier", if (p.interphone) "Interphone" else "Boîtier USB", onClick = { etat.ouvre(p) })
        }
    }
    val n = etat.numero?.takeIf { x -> portails.any { it.numero == x } } ?: return
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().height(CIBLE).creux(14.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Texte(etat.nom + "|", 20, lignes = 1, modifier = Modifier.weight(1f))
            Texte("${etat.nom.length}/${PortailVu.NOM_MAX}", 14, Couleurs.sourd, lignes = 1)
        }
        ClavierIgor(etat.clavier, "Enregistrer") { t -> etat.tape(t)?.let { onNomme(n, it) } }
    }
}
