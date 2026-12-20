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
    /** Igor Connect est là : la fiche d'un tracé gardé propose « Montre » (sans corps : non, captures et essais). */
    fun montrePossible(): Boolean = false
    /** Envoyer un tracé gardé à la montre (l'écran « Envoyer à la montre » de l'application). */
    fun envoieMontre(t: work.igor.commun.explorer.TraceGpx) {}

    /* ----- Igor Sport, l'application à part (croquis 149) ----- */

    /** Igor Sport est dans l'application : la fiche d'un sentier d'Explorer propose « IGOR SPORT ↗ ». */
    fun igorSportPresent(): Boolean = false
    /** Ouvre Igor Sport (depuis Explorer), sa carte posée sur [ici] (le départ du sentier) s'il est donné. */
    fun ouvreIgorSport(ici: work.igor.commun.explorer.PointGeo? = null) {}
    /** « Y aller » depuis Igor Sport : l'itinéraire se prépare dans Explorer ; false : l'écran le fait lui-même. */
    fun yAller(point: work.igor.commun.explorer.PointGeo, nom: String): Boolean = false
    /** « Revoir » une séance : la relecture en 3D (carte Sport du croquis 95) ; false : pas dans l'application. */
    fun revoir(d: work.igor.commun.montre.SeanceDetail): Boolean = false
    /** « Envoyer un GPX à la montre » (l'écran de l'application Igor) ; false : pas là (captures, essais). */
    fun envoieGpx(): Boolean = false
    /** « Ajouter les photos de la sortie » (l'écran de l'application Igor : la galerie du téléphone) ; false : pas là. */
    fun ajoutePhotos(seance: String, debut: Long, dureeS: Int, deja: List<String>): Boolean = false
    /** Lit un code-barres (Google Play services) ; null : annulé, ou pas de lecteur. Seul le numéro sort. */
    suspend fun scanne(): String? = null
}

/**
 * Ce que chaque panneau reçoit : igor-geo (null si l'appareil n'est pas appairé ou dans les captures), la carte,
 * les actions de l'hôte, et les fonds que la carte sait montrer.
 */
class ContexteExplorer(
    val geo: Geo?,
    carte: Carte,
    val actions: ActionsExplorer,
    /** Igor (sa phrase sur un lieu, « Demander à Igor ») et les états de la maison ; branché par l'application. */
    val igor: IgorPourExplorer? = SourceIgor.igor,
) {
    /** La carte des écrans : la ville s'efface en mode Sport (CarteSportive, croquis 148). */
    val carte: work.igor.explorer.ecrans.carte.CarteSportive = carte as? work.igor.explorer.ecrans.carte.CarteSportive ?: work.igor.explorer.ecrans.carte.CarteSportive(carte)
}
