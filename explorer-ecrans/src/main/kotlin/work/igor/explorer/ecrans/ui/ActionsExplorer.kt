package work.igor.explorer.ecrans.ui

import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.IgorPourExplorer
import work.igor.commun.explorer.SourceIgor
import work.igor.explorer.ecrans.carte.Carte

/** Ce que les écrans demandent à l'application hôte (l'activité d'Explorer). */
interface ActionsExplorer {
    /** L'œil : parler à Igor (ouvre work.igor.telephone.AskActivity). */
    fun parlerAIgor()
    /** La maison : revenir aux tableaux (croquis 63, B2). */
    fun maison()
    /** Le bouton de position quand la position n'est pas permise : la demander. */
    fun demandePosition() {}
    /** Partager (la feuille de partage d'Android) : la fiche d'un lieu, en texte. Sans corps : l'écran le fait lui-même. */
    fun partage(titre: String, texte: String): Boolean = false
    /** Ouvrir une adresse web (site, Wikipédia, Uber, Citymapper) ; false : l'écran le fait lui-même. */
    fun ouvreLien(url: String): Boolean = false
    /** Appeler un numéro (le composeur, sans appeler tout seul) ; false : l'écran le fait lui-même. */
    fun appelle(numero: String): Boolean = false
    /** Choisir un fichier GPX ; l'hôte le lit et le donne à `etat.sentiers.importe` (sans corps : rien, captures et essais). */
    fun importeGpx() {}
}

/**
 * Ce que chaque panneau reçoit : igor-geo (null si l'appareil n'est pas appairé ou dans les captures), la carte,
 * les actions de l'hôte, et les fonds que la carte sait montrer.
 */
class ContexteExplorer(
    val geo: Geo?,
    val carte: Carte,
    val actions: ActionsExplorer,
    /** Igor (sa phrase sur un lieu, « Demander à Igor ») et les états de la maison ; branché par l'application. */
    val igor: IgorPourExplorer? = SourceIgor.igor,
)
