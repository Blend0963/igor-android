package work.igor.explorer.ecrans.panneaux

import androidx.compose.runtime.Composable
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ContexteExplorer

/** Un souvenir. Équipe : transports, sentiers, souvenirs, trajets. */
@Composable
fun PanneauSouvenir(etat: ExplorerEtat, ctx: ContexteExplorer) = PanneauAVenir("Souvenir", "La photo, là où elle a été prise.")
