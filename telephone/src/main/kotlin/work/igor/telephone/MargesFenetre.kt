package work.igor.telephone

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed

/**
 * Les marges d'une page de l'application (21 décembre 2026 : en écran partagé sur le pliant, le titre passait sous la
 * poignée de la fenêtre et les boutons du bas sur la barre de geste). Quand l'application voisine cache les barres
 * d'Android, elles comptaient pour zéro ici ; la poignée de la fenêtre (caption bar) n'était pas comptée du tout.
 *
 * Désormais : la place des barres est gardée même cachées par une autre, plus la poignée et l'encoche. Seul le plein
 * écran voulu par Igor (tablette, autoradio : [LocalPleinEcran]) rend la place des barres qu'il a cachées lui-même.
 */
val LocalPleinEcran = compositionLocalOf { false }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun margesHaut(): WindowInsets {
    val barres = if (LocalPleinEcran.current) WindowInsets.statusBars else WindowInsets.statusBarsIgnoringVisibility
    return barres.union(WindowInsets.captionBar).union(WindowInsets.displayCutout).only(WindowInsetsSides.Top)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun margesBas(): WindowInsets {
    val barres = if (LocalPleinEcran.current) WindowInsets.navigationBars else WindowInsets.navigationBarsIgnoringVisibility
    return barres.union(WindowInsets.displayCutout).only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
}

/** En haut : la barre d'état (même cachée par une autre application), la poignée de la fenêtre, l'encoche. */
fun Modifier.margeHaut(): Modifier = composed { windowInsetsPadding(margesHaut()) }

/** En bas et sur les côtés : la barre de navigation ou de geste (même cachée par une autre application), l'encoche. */
fun Modifier.margeBas(): Modifier = composed { windowInsetsPadding(margesBas()) }

/** Les deux. */
fun Modifier.margesFenetre(): Modifier = margeHaut().margeBas()
