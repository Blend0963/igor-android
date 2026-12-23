package work.igor.explorer.ecrans.panneaux

import work.igor.explorer.ecrans.ui.ligneDe
import work.igor.explorer.ecrans.ui.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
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
    Panneau.BOUT -> PanneauBout(etat)
    Panneau.GUIDAGE -> PanneauGuidage(etat, ctx)
    // Transports, sentiers, souvenirs, trajets.
    Panneau.TRANSPORT -> PanneauTransport(etat, ctx)
    Panneau.SENTIER -> PanneauSentier(etat, ctx)
    Panneau.SOUVENIR -> PanneauSouvenir(etat, ctx)
    Panneau.TRAJET -> PanneauTrajet(etat, ctx)
    Panneau.SUR_LE_TRAJET -> PanneauSurLeTrajet(etat, ctx)
}

/**
 * Ce qui reste fixé en bas d'un panneau, hors du défilement (Feuille, `pied`) ; null : rien, tout défile. Les
 * itinéraires : le départ compté, « Annuler » et « Partir », toujours visibles, même sur l'autoradio 1024 × 600.
 */
fun piedPanneau(p: Panneau, etat: ExplorerEtat): (@Composable () -> Unit)? = when (p) {
    Panneau.ITINERAIRES -> { { PiedPanneauItineraires(etat) } }
    else -> null
}

/** Le titre d'un panneau (croquis 172, « e-t ») : 24 sp ; [aDroite] : un mot discret au bout de la ligne (« Retour »). */
@Composable
fun TitrePanneau(t: String, dessous: androidx.compose.ui.unit.Dp = 0.dp, surLaLigne: Boolean = false, aDroite: (@Composable () -> Unit)? = null) {
    // [surLaLigne] : ce qui est à droite est un texte, posé sur la ligne de base du titre (« align-items:baseline »).
    Row(Modifier.fillMaxWidth().padding(bottom = dessous), verticalAlignment = Alignment.CenterVertically) {
        Texte(t, Couleurs.texte, 24.sp, Modifier.weight(1f).then(if (surLaLigne) Modifier.alignByBaseline() else Modifier).ligneDe(27.6.dp), espacement = (-0.24).sp, lignes = 1, hauteurLigne = 27.6.sp)
        // Sa cible tactile déborde : la ligne garde la hauteur du titre.
        if (surLaLigne) Box(Modifier.alignByBaseline().deborde(48.dp)) { aDroite?.invoke() } else aDroite?.invoke()
    }
}
