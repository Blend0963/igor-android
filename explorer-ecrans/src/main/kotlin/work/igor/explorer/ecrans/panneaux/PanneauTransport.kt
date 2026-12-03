package work.igor.explorer.ecrans.panneaux

import androidx.compose.runtime.Composable
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ContexteExplorer

/** Une gare ou un arrêt (croquis 59, image 5). Équipe : transports, sentiers, souvenirs, trajets. */
@Composable
fun PanneauTransport(etat: ExplorerEtat, ctx: ContexteExplorer) = PanneauAVenir("Gare et transports", "Les prochains passages, en temps réel.")
