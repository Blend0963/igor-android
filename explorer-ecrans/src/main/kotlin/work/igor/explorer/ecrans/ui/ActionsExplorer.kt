package work.igor.explorer.ecrans.ui

import work.igor.commun.explorer.Geo
import work.igor.explorer.ecrans.carte.Carte

/** Ce que les écrans demandent à l'application hôte (l'activité d'Explorer). */
interface ActionsExplorer {
    /** L'œil : parler à Igor (ouvre work.igor.telephone.AskActivity). */
    fun parlerAIgor()
    /** La maison : revenir aux tableaux (croquis 63, B2). */
    fun maison()
    /** Le bouton de position quand la position n'est pas permise : la demander. */
    fun demandePosition() {}

    // Transports, sentiers, souvenirs, trajets (corps vides par défaut : les captures et les essais n'en ont pas besoin).
    /** Partager un texte (la feuille de partage d'Android). */
    fun partage(titre: String, texte: String) {}
    /** Ouvrir une adresse web (SNCF Connect, Wikipédia, le site d'un sentier). */
    fun ouvreLien(url: String) {}
    /** Choisir un fichier GPX ; l'hôte le lit et le donne à `etat.sentiers.importe`. */
    fun importeGpx() {}
    /** Les tracés gardés (TracesGardees.enTexte), dans les préférences de l'appareil. */
    fun lisTraces(): String? = null
    fun gardeTraces(texte: String) {}
    /** « Garder » une gare ou un lieu. */
    fun garde(nom: String, point: work.igor.commun.explorer.PointGeo) {}
}

/**
 * Ce que chaque panneau reçoit : igor-geo (null si l'appareil n'est pas appairé ou dans les captures), la carte,
 * les actions de l'hôte, et les fonds que la carte sait montrer.
 */
class ContexteExplorer(
    val geo: Geo?,
    val carte: Carte,
    val actions: ActionsExplorer,
)
