package work.igor.explorer.ecrans.etat

import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.PlaceNommee
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.BoutTrajet
import work.igor.commun.explorer.guidage.DepartTrajet

// Un trajet qui part d'ailleurs (croquis 180) : ce que demandent les deux lignes de l'en-tête et le panneau « Partir de ».

/** Une ligne touchée : son bout se choisit (la même recherche que « Où allez-vous ? »), les itinéraires attendent dessous. */
fun ExplorerEtat.choisisBout(b: BoutTrajet) {
    if (itineraires.destination.value == null || guidage.actif.value) return
    annuleMonLieu()
    ecrit("")
    itineraires.bout.value = b
    itineraires.boutSurCarte.value = false
    itineraires.regarde.value = false
    panneaux.ouvre(Panneau.BOUT)
}

/** Un des deux bouts est en train d'être choisi. */
fun ExplorerEtat.boutAttendu(): Boolean = panneaux.ouvert.value == Panneau.BOUT

/** Le bout choisi (un lieu, un résultat, un point de la carte) ; [point] null : « Votre position », suivie (le départ seulement). */
fun ExplorerEtat.poseBout(point: PointGeo?, nom: String) {
    val b = itineraires.bout.value
    fermeBout()
    if (b == BoutTrajet.DEPART) itineraires.changeDepart(point, nom)
    else itineraires.changeArrivee(point ?: carte.position.value?.point ?: return, nom)
}

fun ExplorerEtat.poseBout(l: Lieu) = poseBout(l.position, l.nom.ifBlank { DepartTrajet.POINT_CARTE })

/** « Votre position » : le départ la suit de nouveau ; à l'arrivée, celle du moment, figée. */
fun ExplorerEtat.poseBoutIci() =
    if (itineraires.bout.value == BoutTrajet.DEPART) poseBout(null, "")
    else poseBout(carte.position.value?.point, DepartTrajet.POSITION_FIGEE)

/** Maison ou Travail, s'il est défini. */
fun ExplorerEtat.poseBoutNomme(p: PlaceNommee) { monLieu(p)?.let { poseBout(it.position, nomMonLieu(p)) } }

/** Retour sans rien choisir : les itinéraires d'avant sont toujours là. */
fun ExplorerEtat.fermeBout() {
    ecrit("")
    itineraires.boutSurCarte.value = false
    if (panneaux.contient(Panneau.ITINERAIRES)) panneaux.revientA(Panneau.ITINERAIRES) else panneaux.fermeTout()
}

/** « Chercher » au clavier : tout de suite, sans toucher à la carte (la liste seule). */
fun ExplorerEtat.chercheBout() { recherche.texte.value.takeIf { it.isNotBlank() }?.let { chercher.demande(DemandeChercher.Cherche(it)) } }
