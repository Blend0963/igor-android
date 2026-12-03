package work.igor.explorer.ecrans.panneaux

import androidx.compose.runtime.Composable
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ContexteExplorer

/** Le choix de l'itinéraire (croquis 59, image 6). Équipe : itinéraires, guidage. */
@Composable
fun PanneauItineraires(etat: ExplorerEtat, ctx: ContexteExplorer) = PanneauAVenir("Itinéraires", "Deux ou trois itinéraires : bouchons, radars, péage, carburant.")
