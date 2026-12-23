package work.igor.voiture.ecrans

import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier

/*
 * Glisser du doigt d'un onglet à l'autre (Route, Télémétrie, Diagnostic, Carnet, Réglages), comme l'application du
 * téléphone et le site (demande de l'utilisateur, 6 décembre). Les onglets du bandeau marchent comme avant : un onglet
 * touché pose sa page d'un coup, sans faire défiler les écrans entre deux.
 *
 * Léger pour l'Unisoc de l'autoradio : aucun écran voisin n'est préparé à l'avance (`beyondViewportPageCount = 0`) ;
 * le voisin n'est composé que pendant le glissé, puis lâché. Les listes qui défilent (verticales) et les rangées qui
 * glissent de côté (barre du GPS, réglage des lanceurs) gardent leur geste : la page ne prend que ce qu'elles laissent.
 */
@Composable
internal fun PagesOnglets(
    v: Vue, route: RouteVue, modifier: Modifier = Modifier, chercheur: work.igor.voiture.ecrans.route.ChercheurLieux? = null,
    trajets: TrajetsCarnet? = null, lisTrajets: () -> Unit = {},
) {
    val e = v.etat
    val pages = rememberPagerState(initialPage = e.onglet.ordinal) { Onglet.entries.size }
    // Un onglet touché dans le bandeau : la page y saute d'un coup.
    // Croquis 176 : « en voiture, rien ne glisse : les onglets s'enchaînent par un fondu court (160 ms) ». L'opacité
    // seule, rien à mesurer ni à redessiner ; d'un coup si les animations sont supprimées.
    val reduits = work.igor.theme.animationsReduites()
    val fondu = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(e.onglet) {
        if (pages.currentPage != e.onglet.ordinal && !pages.isScrollInProgress) {
            if (!reduits) fondu.snapTo(0f)
            pages.scrollToPage(e.onglet.ordinal)
            fondu.animateTo(1f, androidx.compose.animation.core.tween(work.igor.commun.theme.Mouvement.FONDU_AUTO_MS))
        } else if (fondu.value < 1f) fondu.animateTo(1f, androidx.compose.animation.core.tween(work.igor.commun.theme.Mouvement.FONDU_AUTO_MS))   // un fondu interrompu (deux touchers, un glissé) finit toujours
    }
    // Un glissé posé sur une autre page : l'onglet suit (fenêtres fermées, réglages à l'accueil, comme un toucher).
    LaunchedEffect(pages) { snapshotFlow { pages.settledPage }.collect { e.glisseVers(it) } }
    HorizontalPager(pages, modifier.fillMaxSize().graphicsLayer { val a = fondu.value; if (a < 1f) alpha = a }, beyondViewportPageCount = 0) { i ->
        when (Onglet.entries[i]) {
            Onglet.Route -> EcranRoute(v, route)
            // Hors de l'écran Route, toute la page passe sous la vitre de « Parler à Igor » (croquis 170).
            Onglet.Telemetrie -> Box(Modifier.fillMaxSize().sousVitre()) { EcranTelemetrie(v) }
            Onglet.Diagnostic -> Box(Modifier.fillMaxSize().sousVitre()) { EcranDiagnostic(v) }
            Onglet.Carnet -> Box(Modifier.fillMaxSize().sousVitre()) { EcranCarnet(v, chercheur, trajets, lisTrajets) }
            Onglet.Reglages -> Box(Modifier.fillMaxSize().sousVitre()) { EcranReglages(v) }
        }
    }
}
