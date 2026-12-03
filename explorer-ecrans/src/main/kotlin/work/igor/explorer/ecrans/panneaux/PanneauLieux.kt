package work.igor.explorer.ecrans.panneaux

import androidx.compose.runtime.Composable
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ContexteExplorer

/** Onglet « Lieux » (croquis 59, image 4 : Mes lieux, Autour de vous). Équipe : chercher, lieu, lieux d'Igor. */
@Composable
fun PanneauLieux(etat: ExplorerEtat, ctx: ContexteExplorer) = PanneauAVenir("Lieux", "Vos lieux et les catégories autour de vous.")
