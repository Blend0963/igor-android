package work.igor.explorer.ecrans.panneaux

import androidx.compose.runtime.Composable
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ContexteExplorer

/** Un sentier de randonnée. Équipe : transports, sentiers, souvenirs, trajets. */
@Composable
fun PanneauSentier(etat: ExplorerEtat, ctx: ContexteExplorer) = PanneauAVenir("Sentier", "Le sentier, sa longueur, son profil.")
