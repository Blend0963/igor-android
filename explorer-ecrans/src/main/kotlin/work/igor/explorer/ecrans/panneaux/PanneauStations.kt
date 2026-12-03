package work.igor.explorer.ecrans.panneaux

import androidx.compose.runtime.Composable
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ContexteExplorer

/** Onglet « Stations ». Équipe : chercher, lieu, lieux d'Igor. */
@Composable
fun PanneauStations(etat: ExplorerEtat, ctx: ContexteExplorer) = PanneauAVenir("Stations", "Les stations-service autour de vous, les prix.")
