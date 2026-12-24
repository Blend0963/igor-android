package work.igor.telephone.page205

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import androidx.compose.foundation.layout.BoxScope
import work.igor.commun.Board
import work.igor.commun.Freshness
import work.igor.commun.ecran.OngletsTelephone
import work.igor.commun.ecran.RolePage
import work.igor.telephone.ExtraPage
import work.igor.telephone.Maquette
import work.igor.telephone.ONGLET_AGENDA
import work.igor.telephone.ONGLET_NOTES
import work.igor.telephone.Pliant
import work.igor.telephone.cards.CardEnv
import work.igor.theme.LocalFondPose
import work.igor.theme.SocleIgor

/** L'écran du téléphone dans son socle, comme dans MainActivity : le fond et la lueur derrière, les pages par-dessus. */
internal object EcranEssai {
    val sorties = SortiesTelephone(explorer = {}, sport = {}, meteo = {}, reveil = {}, rappels = {}, fils = {}, memoire = {}, couts = {}, reglages = {})
    @Composable fun Vue(page: String, env: CardEnv = Maquette.env, avis: String? = null, board: Board = Maquette.board, sorties: SortiesTelephone = this.sorties, aPart: List<PageSocle> = emptyList(), barreVisible: Boolean = true, dessus: (@Composable BoxScope.() -> Unit)? = null) = SocleIgor {
        // La lueur déjà posée : une capture ne montre que la première image, avant que le fondu ait commencé.
        val l = remember { LueurSocle(aPart.firstOrNull { it.cle == page }?.lueur ?: LueurMaison.lis(env.states.values, true).de(if (page == PAGE_SON) RolePage.SON else OngletsTelephone.roles(board)[page] ?: RolePage.AUTRE)) }
        Box(Modifier.fillMaxSize().fondSocle(l)) {
            CompositionLocalProvider(LocalLueurSocle provides l, LocalFondPose provides true) {
                EcranTelephone(board, null, page, {}, {}, env, Freshness.Live, avis,
                    listOf(ExtraPage(ONGLET_AGENDA, "Agenda") {}, ExtraPage(ONGLET_NOTES, "Notes") {}), sorties, LueurMaison.lis(env.states.values, true), {}, aPart = aPart, barreVisible = barreVisible, dessus = dessus)
            }
        }
    }
}

class SocleShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(Pliant.EXTERIEUR))
    @Test fun toutPlie() = paparazzi.snapshot { EcranEssai.Vue(PAGE_TOUT) }
    /** Une page d'avant, telle quelle dans le socle. */
    @Test fun existantePlie() = paparazzi.snapshot { EcranEssai.Vue("reseau") }
    @Test fun avisPlie() = paparazzi.snapshot { EcranEssai.Vue("reseau", avis = "Cet appareil ne répond pas.") }
    @Test fun sousVuePlie() = paparazzi.snapshot { EcranEssai.Vue("wifi") }
}

class SocleDeplieShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(Pliant.DEPLIE))
    @Test fun toutDeplie() = paparazzi.snapshot { EcranEssai.Vue(PAGE_TOUT) }
    @Test fun existanteDeplie() = paparazzi.snapshot { EcranEssai.Vue("reseau") }
}
