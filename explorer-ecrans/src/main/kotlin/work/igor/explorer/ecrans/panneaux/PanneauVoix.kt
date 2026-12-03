package work.igor.explorer.ecrans.panneaux

import androidx.compose.runtime.Composable
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ContexteExplorer

/** Onglet « Voix ». Équipe : itinéraires, guidage. */
@Composable
fun PanneauVoix(etat: ExplorerEtat, ctx: ContexteExplorer) = PanneauAVenir("Voix", "La voix du guidage.")
