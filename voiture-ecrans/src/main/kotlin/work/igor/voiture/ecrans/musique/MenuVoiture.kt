package work.igor.voiture.ecrans.musique

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import work.igor.theme.CourbeIgor
import work.igor.theme.ListeSansCouper
import work.igor.theme.animationsReduites
import work.igor.theme.fonduBas
import work.igor.voiture.ecrans.AuTrait
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.relief
import work.igor.voiture.ecrans.touche
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ElementMusique

internal fun traitDe(a: ActionMusique): Trait = when (a) {
    ActionMusique.Apres -> Trait.Ensuite; ActionMusique.Mix -> Trait.Mix; ActionMusique.Playlist -> Trait.Ajoute; ActionMusique.Aimer -> Trait.Coeur
    ActionMusique.Artiste -> Trait.Note; ActionMusique.Retirer, ActionMusique.Supprimer -> Trait.Effacer
}

/** Le menu à trois points de l'autoradio : à droite, sur toute la hauteur ; toucher à côté le ferme. */
@Composable
internal fun BoxScope.MenuVoiture(e: EtatMusique, client: ClientMusique?, onAction: (ActionMusique) -> Unit, onPlaylist: (ElementMusique?) -> Unit) {
    val reduites = animationsReduites(); val d = if (reduites) 0 else 260; val x = e.menu.element
    AnimatedVisibility(x != null, Modifier.fillMaxSize(), fadeIn(tween(d)), fadeOut(tween(d))) { Box(Modifier.fillMaxSize().background(Color(0x99141312)).clickable(null, null) { e.menu.ferme() }) }
    AnimatedVisibility(x != null, Modifier.align(Alignment.CenterEnd), fadeIn(tween(d)) + slideInHorizontally(tween(d, easing = CourbeIgor)) { it / 3 }, fadeOut(tween(d))) {
        // Pendant qu'il s'en va, le menu garde ce qu'il montrait.
        val vu = garde(x) ?: return@AnimatedVisibility; val choix = garde(e.menu.choix.takeIf { x != null }) == true; val actions = garde(e.actionsDuMenu.ifEmpty { null }).orEmpty()
        Column(Modifier.padding(24.dp).width(600.dp).fillMaxHeight().relief(36.dp).clickable(null, null) {}.padding(horizontal = 28.dp, vertical = 24.dp)) {
            Row(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
                Pochette(imageDe(e, client, vu), traitDe(vu.type), Modifier.size(84.dp), 18.dp)
                Column(Modifier.weight(1f)) { Mot(if (choix) "Ajouter à une playlist" else vu.nom, 27f); Mot(if (choix) vu.nom else vu.artiste ?: ReglesMusique.genre(vu.type), 20f, Tons.gris) }
                Rond("Fermer", Trait.Croix, 66.dp, 28.dp, nu = true) { e.menu.ferme() }
            }
            if (!choix) actions.forEach { a -> Ligne(traitDe(a), if (a == ActionMusique.Aimer && e.gardee) e.motCoeur else a.nom, plein = a == ActionMusique.Aimer && e.gardee) { onAction(a) } }
            else Playlists(e, onPlaylist)
        }
    }
}

@Composable
private fun ColumnScope.Playlists(e: EtatMusique, onPlaylist: (ElementMusique?) -> Unit) {
    val l = e.menu.playlists; val etat = rememberLazyListState()
    Ligne(Trait.Ajoute, "Nouvelle playlist") { onPlaylist(null) }
    if (l == null) { Mot(e.menu.refus ?: "Chargement", 22f, if (e.menu.refus != null) Tons.or else Tons.gris, modifier = Modifier.padding(top = 20.dp, start = 20.dp), lignes = 2); return }
    ListeSansCouper(Modifier.fillMaxWidth().weight(1f).fonduBas(56.dp) { etat.canScrollForward }, etat) { items(l) { p -> Ligne(Trait.Liste, p.nom) { onPlaylist(p) } } }
}

@Composable
private fun Ligne(t: Trait, mot: String, plein: Boolean = false, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().height(76.dp).touche(mot, onClick = onClick).padding(horizontal = 20.dp), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) {
    AuTrait(if (plein) Trait.CoeurPlein else t, if (plein) VIOLET_CLAIR else Tons.texte, 28.dp); Mot(mot, 24f)
}

/** La dernière valeur donnée, gardée quand il n'y en a plus. */
@Composable
private fun <T : Any> garde(x: T?): T? { val v = androidx.compose.runtime.remember { arrayOfNulls<Any>(1) }; if (x != null) v[0] = x; @Suppress("UNCHECKED_CAST") return v[0] as T? }
