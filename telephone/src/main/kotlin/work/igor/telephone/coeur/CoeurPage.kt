package work.igor.telephone.coeur

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * Les pages du cœur, en onglets : Fils, Mémoire, Rappels, Agenda, Notes, Coûts. Un appareil qui n'est pas administrateur
 * ne voit que les fils et ses notes (la mémoire, les rappels de toute la maison, l'agenda et les coûts sont au propriétaire,
 * contrats K4 à K6).
 * [ouvrirFil] : un fil à ouvrir tout de suite (une notification, le bouton « Discussions »).
 */
@Composable
fun CoeurPage(depart: OngletCoeur, admin: Boolean, onRetour: () -> Unit, ouvrirFil: String? = null) {
    val ctx = LocalContext.current
    val visibles = if (admin) OngletCoeur.entries else listOf(OngletCoeur.FILS, OngletCoeur.NOTES)
    var actif by rememberSaveable { mutableStateOf(if (depart in visibles) depart else OngletCoeur.FILS) }
    val onglets: @Composable () -> Unit = { Onglets(actif, visibles) { actif = it } }
    when (actif) {
        OngletCoeur.FILS -> FilsPage(onRetour, admin, onglets, ouvrirFil)
        OngletCoeur.MEMOIRE -> MemoirePage(onRetour, onExporter = { ctx.exporte(it) }, onglets = onglets)
        OngletCoeur.RAPPELS -> RappelsPage(onRetour, admin, onglets)
        OngletCoeur.AGENDA -> AgendaPage(onRetour, onglets)
        OngletCoeur.COUTS -> CoutsPage(onRetour, onglets)
        OngletCoeur.NOTES -> NotesPage(onRetour, onglets)
    }
}

/**
 * L'export de la mémoire, borné pour le partage d'Android : une intention ne transporte qu'environ 1 Mo (au-delà,
 * `TransactionTooLargeException` et rien ne part). 100 000 caractères au plus, avec la mention « … tronqué ».
 */
object ExportMemoire {
    const val MAX = 100_000
    const val TRONQUE = "\n… tronqué (export trop long pour le partage)"

    fun borne(texte: String): String = if (texte.length <= MAX) texte else texte.take(MAX - TRONQUE.length).trimEnd() + TRONQUE
}

/** L'export de la mémoire part par le partage d'Android (texte, borné par [ExportMemoire]), là où la personne le choisit. */
private fun Context.exporte(texte: String) {
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Mémoire d'Igor").putExtra(Intent.EXTRA_TEXT, ExportMemoire.borne(texte))
    runCatching { startActivity(Intent.createChooser(i, "Exporter la mémoire").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
