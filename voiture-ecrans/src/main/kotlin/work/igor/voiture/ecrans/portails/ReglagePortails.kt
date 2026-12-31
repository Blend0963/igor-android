package work.igor.voiture.ecrans.portails

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import work.igor.theme.clavier.ClavierIgor
import work.igor.theme.clavier.EtatClavier
import work.igor.theme.clavier.Touche
import work.igor.theme.creux
import work.igor.voiture.PositionVoiture
import work.igor.voiture.ecrans.Bouton
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Entete
import work.igor.voiture.ecrans.Filet
import work.igor.voiture.ecrans.GesteAutoradio
import work.igor.voiture.ecrans.Groupe
import work.igor.voiture.ecrans.Ligne
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.cible
import work.igor.voiture.ecrans.route.ChercheurLieux
import work.igor.voiture.ecrans.route.EtatChercher
import work.igor.voiture.ecrans.route.ReglesChercher
import work.igor.voiture.ecrans.route.Resultats
import work.igor.voiture.portail.LieuPortail
import work.igor.voiture.portail.PortailVu

/** Ce qui se saisit pour un portail : son nom, ou l'adresse où il est ; [numero] null : rien n'est ouvert. */
class EtatReglagePortails(numero: Int? = null, nom: String = "", recherche: EtatChercher? = null) {
    var numero by mutableStateOf(numero)
        private set
    var nom by mutableStateOf(nom)
        private set
    /** L'adresse cherchée ; null : c'est le nom qui se saisit. */
    var recherche by mutableStateOf(recherche)
        private set
    val clavier = EtatClavier()

    fun renomme(p: PortailVu) { if (numero == p.numero && recherche == null) ferme() else { recherche = null; numero = p.numero; nom = p.nom.orEmpty() } }
    fun adresse(p: PortailVu) { if (numero == p.numero && recherche != null) ferme() else { recherche = EtatChercher(); numero = p.numero } }
    fun ferme() { numero = null; recherche = null }

    /** Une touche du clavier d'Igor ; « Enregistrer » donne le nom à garder. */
    fun tape(t: Touche): String? {
        if (t == Touche.Valider) { ferme(); return PortailVu.nomPropre(nom).orEmpty() }
        nom = clavier.tape(nom, t).take(PortailVu.NOM_MAX)
        return null
    }
}

/** Réglages → Cet écran → Portails (croquis 241) : le nom et la position de chacun, choisis ici et gardés dans l'autoradio. */
@Composable
internal fun ReglagePortails(
    portails: List<PortailVu>, voiture: PositionVoiture?, maintenant: Long, etat: EtatReglagePortails = remember { EtatReglagePortails() },
    chercheur: ChercheurLieux? = null, onGeste: (GesteAutoradio) -> Unit,
) {
    Entete("Portails", "Gardés dans l'autoradio. Loin de la position enregistrée, l'impulsion se confirme.")
    if (portails.isEmpty()) { Texte("Aucun portail : ni boîtier branché, ni interphone réglé dans Igor.", 18, Couleurs.pale); return }
    // Ici, pas ailleurs, ni il y a une minute : cette position servira à vérifier la distance.
    val ici = voiture?.takeIf { maintenant - it.a in -5_000L..ICI_MS }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (p in portails) {
            Groupe {
                Ligne("Nom", detail = p.nom ?: SANS_NOM, hauteur = CIBLE + 16.dp) { Action("Renommer") { etat.renomme(p) } }
                Filet()
                Ligne("Position", detail = p.lieu?.let { if (!it.valide) "Position illisible" else it.adresse ?: "Position enregistrée" } ?: "Aucune", hauteur = CIBLE + 16.dp) {
                    Action("Adresse") { etat.adresse(p) }
                    Action("Position actuelle", ici != null) { ici?.let { onGeste(GesteAutoradio.PlacerPortail(p.numero, LieuPortail(it.lat, it.lon))); etat.ferme() } }
                }
            }
            if (etat.numero == p.numero) etat.recherche.let { r ->
                if (r == null) SaisieNom(etat) { onGeste(GesteAutoradio.NommerPortail(p.numero, it)) }
                else SaisieAdresse(r, chercheur, p.lieu != null) { onGeste(GesteAutoradio.PlacerPortail(p.numero, it)); etat.ferme() }
            }
        }
    }
}

private const val ICI_MS = 10_000L

@Composable
private fun Action(nom: String, actif: Boolean = true, onClick: () -> Unit) =
    Bouton(nom, modifier = Modifier.padding(start = 10.dp).height(CIBLE), actif = actif, onClick = onClick)

@Composable
private fun Saisie(texte: String, droite: String = "", onClick: (() -> Unit)? = null) =
    Row(Modifier.fillMaxWidth().height(CIBLE).creux(14.dp).then(if (onClick != null) Modifier.cible("Adresse", onClick = onClick) else Modifier).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Texte(texte, 20, lignes = 1, modifier = Modifier.weight(1f))
        if (droite.isNotEmpty()) Texte(droite, 14, Couleurs.sourd, lignes = 1)
    }

@Composable
private fun SaisieNom(etat: EtatReglagePortails, onNomme: (String) -> Unit) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
    Saisie(etat.nom + "|", "${etat.nom.length}/${PortailVu.NOM_MAX}")
    ClavierIgor(etat.clavier, "Enregistrer") { t -> etat.tape(t)?.let(onNomme) }
}

/** L'adresse se cherche comme une destination ; la choisir l'enregistre. */
@Composable
private fun SaisieAdresse(r: EtatChercher, chercheur: ChercheurLieux?, dejaLa: Boolean, onChoisi: (LieuPortail?) -> Unit) {
    if (chercheur != null) LaunchedEffect(r.texte, r.relance) { if (!r.clavierRange) delay(ReglesChercher.PAUSE_MS); r.cherche(chercheur) }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        Saisie(r.texte + if (r.clavierRange) "" else "|", onClick = r::rouvreClavier)
        when (val x = r.resultats) {
            is Resultats.Trouves -> Groupe {
                x.lieux.take(4).forEachIndexed { i, l ->
                    if (i > 0) Filet()
                    Ligne(l.nom, ReglesChercher.distance(l.distanceM), l.detail, onClick = { onChoisi(LieuPortail(l.lat, l.lon, listOf(l.nom, l.detail).filter { it.isNotBlank() }.distinct().joinToString(", ").take(LieuPortail.ADRESSE_MAX))) })
                }
            }
            Resultats.EnCours -> Texte("Recherche", 16, Couleurs.pale)
            Resultats.Rien -> Texte("Aucun résultat", 16, Couleurs.pale)
            is Resultats.Refus -> Texte(x.phrase, 16, Couleurs.ambre)
            Resultats.Repos -> if (dejaLa) Action("Retirer la position") { onChoisi(null) }
        }
        if (!r.clavierRange) ClavierIgor(r.clavier, "Rechercher") { r.touche(it) }
    }
}
