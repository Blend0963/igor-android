package work.igor.explorer.ecrans.panneaux

import androidx.compose.runtime.Composable
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ContexteExplorer

/** Les lieux d'Igor (épingles cyan). Équipe : chercher, lieu, lieux d'Igor. */
@Composable
fun PanneauLieuxIgor(etat: ExplorerEtat, ctx: ContexteExplorer) = PanneauAVenir("Igor propose", "Les lieux qu'Igor choisit pour vous.")
