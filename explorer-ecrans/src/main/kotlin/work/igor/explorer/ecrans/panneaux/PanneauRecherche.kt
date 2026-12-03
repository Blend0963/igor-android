package work.igor.explorer.ecrans.panneaux

import androidx.compose.runtime.Composable
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ContexteExplorer

/** La recherche (croquis 59, image 4). Équipe : chercher, lieu, lieux d'Igor. */
@Composable
fun PanneauRecherche(etat: ExplorerEtat, ctx: ContexteExplorer) = PanneauAVenir("Chercher", "Où allez-vous ?")
