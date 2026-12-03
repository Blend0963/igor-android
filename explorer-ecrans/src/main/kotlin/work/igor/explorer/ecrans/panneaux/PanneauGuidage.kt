package work.igor.explorer.ecrans.panneaux

import androidx.compose.runtime.Composable
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ContexteExplorer

/** Le guidage (croquis 59, image 2). Équipe : itinéraires, guidage. */
@Composable
fun PanneauGuidage(etat: ExplorerEtat, ctx: ContexteExplorer) = PanneauAVenir("Guidage", "Le prochain virage, l'arrivée, la barre du trajet.")
