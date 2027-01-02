package work.igor.telephone.page205

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import work.igor.commun.Card
import work.igor.commun.TileSpec
import work.igor.commun.View
import work.igor.commun.disposition.Disposition
import work.igor.commun.maquette.PageMaquette
import work.igor.commun.rangeParFamille
import work.igor.commun.tileLook
import work.igor.telephone.Haptics
import work.igor.telephone.cards.CardEnv
import work.igor.telephone.maquette.LocalPlacables
import work.igor.telephone.maquette.PlanMaquette
import work.igor.telephone.maquette.TrouMaquette
import work.igor.telephone.maquette.maquetteIci
import work.igor.theme.AppuiIgor
import work.igor.theme.verre

/*
 * La maison (croquis 205) : la maquette, les tuiles des appareils, rangées par famille comme avant (la lumière d'abord), les scènes
 * en boutons. Sans maquette, les tuiles seules.
 */
@Composable
internal fun PageMaison(vue: View, env: CardEnv, visible: Boolean) {
    val cartes = remember(vue) { vue.cartes().filterIsInstance<Card.Tiles>() }
    val (scenes, appareils) = remember(cartes) {
        val (s, a) = cartes.flatMap { it.tiles }.partition { it.entity?.substringBefore('.') == "scene" }
        s to rangeParFamille(a).flatMap { it.tuiles }.ifEmpty { a }
    }
    val maquette = maquetteIci(visible)
    // « Placer » (croquis 208) : ce qui est ouvert, tant qu'on n'a pas terminé ou annulé.
    var placer by remember { mutableStateOf<EtatPlacer?>(null) }
    val modifiable = PlanMaquette.modifiable || LocalPlacables.current != null
    // « Modifier » (croquis 249) : la pilule d'ici, ou « Modifier la disposition » dans les options d'une commande.
    val place = LocalChemins.current.sorties.disposition?.takeIf { cartes.isNotEmpty() && Disposition.vueValable(vue.path) }
    if (place != null && visible) DisposableEffect(place, vue.path) { place.ici = vue.path; onDispose { if (place.ici == vue.path) place.ici = null } }
    PageObjet(if (maquette == null) null else ({
        Box {
            TrouMaquette(maquette, PageMaquette.MAISON, env, 610, visible, tuiles = tuilesDuTableau())
            Row(Modifier.align(Alignment.TopEnd).padding(top = 4.u), horizontalArrangement = Arrangement.spacedBy(14.u)) {
                if (place != null) Pilule("Modifier", trait = Traits205.grille, hauteur = 80) { place.ouverte = vue.path }
                if (modifiable) Pilule("Placer", trait = Traits205.reglages, hauteur = 80) { placer = EtatPlacer(maquette, PlanMaquette.rev) }
            }
        }
    })) {
        if (maquette == null && place != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { Pilule("Modifier", trait = Traits205.grille, hauteur = 80) { place.ouverte = vue.path } }
        if (appareils.isNotEmpty()) Grille(3, appareils.map { t -> { m: Modifier -> TuileMaison(t, env, m) } })
        if (scenes.isNotEmpty()) Carte("Scènes") { Pilules { scenes.forEach { Scene(it, env) } } }
        AutresCartes(vue, cartes, env)
    }
    placer?.let { p -> ParDessus(plein = true) { EcranPlacer(p, env) { placer = null } } }
    if (place != null && place.ouverte == vue.path) {
        val lues = LocalDispositions.current; val connues = tuilesDuTableau()
        val e = remember(place, vue.path) { EtatDisposition(place.tableau, vue.path, lues.orEmpty()) }
        ParDessus(plein = true) { EcranDisposition(e, place, connues, env) { place.ouverte = null } }
    }
}

/** Une scène : touchée, elle se joue ; tenue, ses options. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Scene(t: TileSpec, env: CardEnv) {
    val etat = t.entity?.let(env.states::get); val doigt = LocalView.current
    val look = tileLook(t, etat)
    Box(
        Modifier.height(72.u).verre(36.u).alpha(if (look.gone) .45f else if (t.entity in env.pending) .85f else 1f)
            .combinedClickable(interactionSource = null, indication = AppuiIgor.Muet, role = Role.Button, onClick = { env.onTap(t) }, hapticFeedbackEnabled = false, onLongClick = { Haptics.long(doigt); env.onLong(t) })
            .padding(horizontal = 30.u),
        contentAlignment = Alignment.Center,
    ) { Text(t.name ?: etat?.name ?: "", style = mots(25, Tons.clair, FontWeight.Medium), maxLines = 1) }
}
