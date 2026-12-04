package work.igor.telephone

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/*
 * PROVISOIRE (socle A0) : Igor a été choisi comme assistant d'Android, puis ne l'est plus (plan 7, § 7, lot A8). Les
 * deux points de branchement sont posés (MainActivity à l'ouverture, BootReceiver après le démarrage) ; le lot A8
 * possède ce fichier et le remplace en gardant les deux signatures. Jamais sur la tablette.
 */
object AssistantRappel {
    /** Après le démarrage du téléphone : la notification, avec le bouton qui ouvre le choix de l'assistant dans Android. */
    @Suppress("UNUSED_PARAMETER")
    fun apresDemarrage(ctx: Context) {
    }
}

/** À l'ouverture de l'application, par-dessus le tableau : le message et son bouton. Rien n'est dessiné tant qu'il n'y a rien à dire. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun AssistantRappelMessage(role: String?, modifier: Modifier = Modifier) {
}
