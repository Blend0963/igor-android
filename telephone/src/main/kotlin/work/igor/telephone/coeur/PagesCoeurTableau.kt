package work.igor.telephone.coeur

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/*
 * Agenda et Notes, pages glissables du tableau du téléphone, après Santé et Sport (chantier « agenda et notes », § 1) :
 * les mêmes pages que les onglets du cœur, sans « ← Igor » ni marges (le tableau a déjà sa rangée d'onglets et sa
 * barre « Demander à Igor »). Une page n'est lue qu'une fois regardée : le tableau prépare aussi ses voisines.
 */

@Composable
fun AgendaOnglet(visible: Boolean) = UneFoisVue(visible) {
    CompositionLocalProvider(LocalPageTableau provides true) { AgendaPage(onRetour = {}, visible = visible) }
}

@Composable
fun NotesOnglet(visible: Boolean) = UneFoisVue(visible) {
    CompositionLocalProvider(LocalPageTableau provides true) { NotesPage(onRetour = {}, visible = visible) }
}

@Composable
private fun UneFoisVue(visible: Boolean, contenu: @Composable () -> Unit) {
    var vue by rememberSaveable { mutableStateOf(false) }
    if (visible) vue = true
    if (vue) contenu()
}
