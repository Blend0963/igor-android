package work.igor.explorer.ecrans.panneaux

import androidx.compose.runtime.Composable
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ContexteExplorer

/** La fiche d'un lieu (croquis 59, image 3). Équipe : chercher, lieu, lieux d'Igor. */
@Composable
fun PanneauLieu(etat: ExplorerEtat, ctx: ContexteExplorer) = PanneauAVenir("Un lieu", "Le nom, la distance, les horaires, les avis et la phrase d'Igor.")
