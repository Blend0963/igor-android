package work.igor.telephone.page205

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.BandeFavoris
import work.igor.commun.explorer.FavoriTransport
import work.igor.commun.explorer.Pastille
import work.igor.commun.explorer.PointGeo
import work.igor.telephone.Maquette
import work.igor.telephone.Pliant
import work.igor.telephone.cards.CardEnv
import java.time.ZoneId

/** Les pages de la maison sur le plan inventé, avec des données inventées. */
internal object MaisonEssai {
    val env: CardEnv = Maquette.env.copy(now = { Maquette.evening.atZone(ZoneId.of("Europe/Paris")) }, onExplorer = {}, onMeteo = {})
    private fun ligne(l: String, vers: String, fond: String, dans: String, direct: Boolean) = BandeFavoris.LigneFavori(
        FavoriTransport("Mairie", 48.0, 2.0, "bus", l, vers, fond), Pastille(l, fond, "#ffffff", true), BandeFavoris.Passage(dans, direct, false, 3), null)
    val lu = AccueilLu("pluie vers 23 h",
        BandeFavoris.Bande("Mairie", PointGeo(48.0, 2.0), "120 m", listOf(ligne("4", "Hôtel de ville", "#c04191", "3 min", true), ligne("B", "Aéroport", "#4b92db", "7 min", true)), 0, null, true),
        listOf(LigneJour(false, "Dîner chez Camille", "20:30"), LigneJour(true, "Sortir les poubelles", "21:00")))
    @Composable fun Vue(page: String, env: CardEnv = this.env) = CompositionLocalProvider(LocalAccueilLu provides lu) { MaquetteEssai.Avec { EcranEssai.Vue(page, env) } }
    @Composable fun Avec(sorties: SortiesTelephone) = CompositionLocalProvider(LocalAccueilLu provides lu) { MaquetteEssai.Avec { EcranEssai.Vue("commandes", env, sorties = sorties) } }
}

class PagesMaisonShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(Pliant.EXTERIEUR))
    @Test fun accueilPlie() = paparazzi.snapshot { MaisonEssai.Vue("pieces") }
    @Test fun maisonPlie() = paparazzi.snapshot { MaisonEssai.Vue("commandes") }
    /** Sans plan (ancien site, pas le droit, pas de carte graphique) : les tuiles seules, sans trou. */
    @Test fun accueilSansPlan() = paparazzi.snapshot { CompositionLocalProvider(LocalAccueilLu provides AccueilLu()) { EcranEssai.Vue("pieces", MaisonEssai.env) } }
    @Test fun maisonSansPlan() = paparazzi.snapshot { EcranEssai.Vue("commandes", MaisonEssai.env) }
}

class PagesMaisonDeplieShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(Pliant.DEPLIE))
    @Test fun accueilDeplie() = paparazzi.snapshot { MaisonEssai.Vue("pieces") }
    @Test fun maisonDeplie() = paparazzi.snapshot { MaisonEssai.Vue("commandes") }
}
