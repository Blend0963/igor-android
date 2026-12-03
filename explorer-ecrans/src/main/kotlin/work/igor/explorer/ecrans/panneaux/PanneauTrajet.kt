package work.igor.explorer.ecrans.panneaux

import androidx.compose.runtime.Composable
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ContexteExplorer

/** Un trajet de la liste. Équipe : transports, sentiers, souvenirs, trajets. */
@Composable
fun PanneauTrajet(etat: ExplorerEtat, ctx: ContexteExplorer) = PanneauAVenir("Un trajet", "Le tracé, la durée, les chiffres de la voiture.")
