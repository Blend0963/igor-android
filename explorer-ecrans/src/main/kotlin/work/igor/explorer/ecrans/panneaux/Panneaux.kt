package work.igor.explorer.ecrans.panneaux

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Texte

/**
 * Le point d'entrée de chaque panneau : un fichier par panneau dans ce dossier, une fonction par fichier, déjà
 * branchée ici. Une équipe remplace le corps de ses fonctions sans toucher à ce fichier.
 */
@Composable
fun ContenuPanneau(p: Panneau, etat: ExplorerEtat, ctx: ContexteExplorer) = when (p) {
    // La barre du bas.
    Panneau.STATIONS -> PanneauStations(etat, ctx)
    Panneau.LIEUX -> PanneauLieux(etat, ctx)
    Panneau.CALQUES -> PanneauCalques(etat, ctx)
    Panneau.TRAJETS -> PanneauTrajets(etat, ctx)
    Panneau.VOIX -> PanneauVoix(etat, ctx)
    // Chercher, un lieu, les lieux d'Igor.
    Panneau.RECHERCHE -> PanneauRecherche(etat, ctx)
    Panneau.LIEU -> PanneauLieu(etat, ctx)
    Panneau.LIEUX_IGOR -> PanneauLieuxIgor(etat, ctx)
    // Itinéraires et guidage.
    Panneau.ITINERAIRES -> PanneauItineraires(etat, ctx)
    Panneau.GUIDAGE -> PanneauGuidage(etat, ctx)
    // Transports, sentiers, souvenirs, trajets.
    Panneau.TRANSPORT -> PanneauTransport(etat, ctx)
    Panneau.SENTIER -> PanneauSentier(etat, ctx)
    Panneau.SOUVENIR -> PanneauSouvenir(etat, ctx)
    Panneau.TRAJET -> PanneauTrajet(etat, ctx)
    // Le thème de la carte (croquis 75).
    Panneau.THEME -> PanneauTheme(etat, ctx)
}

/**
 * Ce qui reste fixé en bas d'un panneau, hors du défilement (Feuille, `pied`) ; null : rien, tout défile. Les
 * itinéraires : le départ compté, « Annuler » et « Partir », toujours visibles, même sur l'autoradio 1024 × 600.
 */
fun piedPanneau(p: Panneau, etat: ExplorerEtat): (@Composable () -> Unit)? = when (p) {
    Panneau.ITINERAIRES -> { { PiedPanneauItineraires(etat) } }
    else -> null
}

/** Le titre d'un panneau (croquis : 21 sp). */
@Composable
fun TitrePanneau(t: String) {
    Texte(t, Couleurs.texte, 21.sp)
    Spacer(Modifier.height(10.dp))
}
