package work.igor.telephone.page205.musique

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import work.igor.telephone.cards.LocalCardsShown
import work.igor.telephone.margesBas
import work.igor.telephone.margesHaut
import work.igor.telephone.musique.MusiqueTelephone
import work.igor.telephone.page205.AuxMesures
import work.igor.telephone.page205.DessusSocle
import work.igor.telephone.page205.HoteDessus
import work.igor.telephone.page205.LocalDessusSocle
import work.igor.telephone.page205.LocalMargesSocle
import work.igor.telephone.page205.MargesSocle
import work.igor.commun.ecran.MesuresCroquis
import work.igor.telephone.page205.PageMusiqueMaison
import work.igor.telephone.page205.fondSocle
import work.igor.telephone.page205.rememberLueurSocle
import work.igor.telephone.page205.u
import work.igor.theme.LocalFondPose

/** L'application « Musique » : la page Musique seule, sans les autres onglets ni la barre d'Igor, qui lui laissent leur place. */
@Composable
internal fun MusiqueSeule(m: MusiqueTelephone, horloge: () -> Long = System::currentTimeMillis) = BoxWithConstraints(
    Modifier.fillMaxSize().fondSocle(rememberLueurSocle()).windowInsetsPadding(margesBas().only(WindowInsetsSides.Horizontal)),
) {
    AuxMesures(maxWidth, maxHeight) {
        val haut = maxOf(MesuresCroquis.ONGLETS_HAUT.u, margesHaut().asPaddingValues().calculateTopPadding() + 4.dp) + MesuresCroquis.ONGLETS_HAUTEUR.u
        // Les pages posent ce qui flotte 46 points au-dessus de leur marge : ici, au ras de la barre d'Android.
        val bas = margesBas().asPaddingValues().calculateBottomPadding() + 46.u
        val dessus = remember { DessusSocle() }
        CompositionLocalProvider(LocalFondPose provides true, LocalMargesSocle provides MargesSocle(haut, bas), LocalDessusSocle provides dessus, LocalCardsShown provides true) {
            HoteDessus(dessus) { PageMusiqueMaison(m, horloge, visible = true) }
        }
    }
}
