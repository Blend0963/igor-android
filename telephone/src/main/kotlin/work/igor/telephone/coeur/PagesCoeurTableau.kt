package work.igor.telephone.coeur

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import work.igor.telephone.OuvertureDemandee
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/*
 * Agenda et Notes, pages glissables du tableau du téléphone, après Santé et Sport (chantier « agenda et notes », § 1) :
 * les mêmes pages que les onglets du cœur, sans « ← Igor » ni marges (le tableau a déjà sa rangée d'onglets et sa
 * barre « Demander à Igor »). Une page n'est lue qu'une fois regardée : le tableau prépare aussi ses voisines.
 */

/**
 * [demande] : un événement ou la création demandés (une notification, le widget) ; gardée ici une fois reçue, puis
 * [onServie] pour qu'elle ne se rejoue pas.
 */
@Composable
fun AgendaOnglet(visible: Boolean, demande: OuvertureDemandee? = null, onServie: (OuvertureDemandee) -> Unit = {}) = UneFoisVue(visible) {
    val cible = gardee(demande, onServie)
    CompositionLocalProvider(LocalPageTableau provides true) { AgendaPage(onRetour = {}, visible = visible, cible = cible) }
}

/** [demande] : une note à ouvrir (une notification, la note d'un rappel). */
@Composable
fun NotesOnglet(visible: Boolean, demande: OuvertureDemandee? = null, onServie: (OuvertureDemandee) -> Unit = {}) = UneFoisVue(visible) {
    val ouvrir = gardee(demande, onServie)
    CompositionLocalProvider(LocalPageTableau provides true) { NotesPage(onRetour = {}, visible = visible, ouvrir = ouvrir) }
}

@Composable
private fun gardee(demande: OuvertureDemandee?, onServie: (OuvertureDemandee) -> Unit): OuvertureDemandee? {
    var gardee by remember { mutableStateOf<OuvertureDemandee?>(null) }
    LaunchedEffect(demande) { demande?.let { gardee = it; onServie(it) } }
    return gardee
}

/** La Bourse et les Actualités, pages glissables du tableau (16 décembre : une entrée visible partout). */
@Composable
fun BourseOnglet(visible: Boolean) = UneFoisVue(visible) {
    CompositionLocalProvider(LocalPageTableau provides true) { work.igor.telephone.bourse.BoursePage(onRetour = {}) }
}

@Composable
fun ActualitesOnglet(visible: Boolean) = UneFoisVue(visible) {
    CompositionLocalProvider(LocalPageTableau provides true) { work.igor.telephone.actualites.ActualitesPage(onRetour = {}) }
}

@Composable
private fun UneFoisVue(visible: Boolean, contenu: @Composable () -> Unit) {
    var vue by rememberSaveable { mutableStateOf(false) }
    if (visible) vue = true
    if (vue) contenu()
}
