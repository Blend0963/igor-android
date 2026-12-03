package work.igor.explorer.ecrans.panneaux

import androidx.compose.runtime.Composable
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ContexteExplorer

/** Onglet « Trajets » (croquis 59, image 9). Équipe : transports, sentiers, souvenirs, trajets. */
@Composable
fun PanneauTrajets(etat: ExplorerEtat, ctx: ContexteExplorer) = PanneauAVenir("Mes trajets", "Les trajets du téléphone et de l'autoradio.")
