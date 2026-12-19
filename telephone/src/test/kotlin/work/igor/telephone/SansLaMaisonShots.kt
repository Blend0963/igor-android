package work.igor.telephone

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.Freshness
import work.igor.telephone.horsligne.BandeauMaison

/** L'application sans la maison (11 décembre 2026) : le bandeau fin, une fois, et la page du tableau qui attend seule. */
class SansLaMaisonShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    @Test fun bandeauSiteInjoignable() = paparazzi.snapshot {
        Column {
            BandeauMaison("Le site d'Igor ne répond pas · dernier relevé à 14 h 32") {}
            BoardView(Maquette.board, "commandes", {}, Maquette.env, Freshness.Lost, bottomBar = { AskBar({}) })
        }
    }

    @Test fun bandeauHomeAssistant() = paparazzi.snapshot {
        Column {
            BandeauMaison("Home Assistant ne répond pas · dernier relevé le 10 déc. à 22 h 05") {}
            BoardView(Maquette.board, "commandes", {}, Maquette.env, Freshness.Lost, bottomBar = { AskBar({}) })
        }
    }

    /** Premier lancement sans copie et sans site : la page Maison attend, Santé, Agenda, Notes restent à portée. */
    @Test fun tableauEnAttente() = paparazzi.snapshot {
        Column {
            BandeauMaison("Le site d'Igor ne répond pas") {}
            BoardView(SANS_TABLEAU, ONGLET_MAISON, {}, Maquette.env, Freshness.Live, bottomBar = { AskBar({}) },
                extraPages = listOf(
                    ExtraPage(ONGLET_MAISON, "Maison") { Waiting("Le site ne répond pas.") {} },
                    ExtraPage(ONGLET_SANTE, "Santé") {},
                    ExtraPage(ONGLET_SPORT, "Sport") {},
                    ExtraPage("igor:agenda", "Agenda") {},
                    ExtraPage("igor:notes", "Notes") {},
                ))
        }
    }
}
