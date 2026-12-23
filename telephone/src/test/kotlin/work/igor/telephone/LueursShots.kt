package work.igor.telephone

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import app.cash.paparazzi.Paparazzi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.Test
import work.igor.commun.EntityState
import work.igor.commun.Freshness
import work.igor.commun.theme.LueursFond
import work.igor.theme.LocalLueursFigees
import work.igor.theme.LueursDuFond
import work.igor.theme.SocleIgor

/** La maison des captures, dans quatre états : tout éteint, des lampes, des lampes et de la musique, une alerte. */
internal object MaisonLueurs {
    private fun e(id: String, etat: String, attrs: String = "{}") = id to EntityState(id, etat, Json.parseToJsonElement(attrs) as JsonObject)
    /** Tout ce qui allume une lueur, éteint : les lampes, les enceintes, les ventilateurs. */
    val eteinte: Map<String, EntityState> = Maquette.states.mapValues { (_, s) ->
        when (s.domain) { "light", "fan" -> s.copy(state = "off"); "media_player" -> s.copy(state = "paused"); else -> s }
    }
    private fun vrai(id: String) = id to Maquette.states.getValue(id)
    val lampes = eteinte + vrai("light.light_1") + vrai("light.light_2")
    val musique = lampes + ("media_player.player_1" to Maquette.states.getValue("media_player.player_1").copy(state = "playing"))
    val ventilateur = eteinte + vrai("fan.fan_1")
    val alerte = musique + e("binary_sensor.fumee_couloir", "on", """{"device_class":"smoke","friendly_name":"Fumée du couloir"}""")

    /** Le tableau, comme dans l'application : le socle, la règle lue dans les états, les lueurs une fois posées. */
    @Composable fun Tableau(etats: Map<String, EntityState>, fraicheur: Freshness = Freshness.Live, tablette: Boolean = false) =
        CompositionLocalProvider(LocalLueursFigees provides true) {
            SocleIgor {
                LueursDuFond(LueursFond.maison(etats.values, enDirect = fraicheur == Freshness.Live || fraicheur == Freshness.Reading))
                if (tablette) BoardView(Maquette.board, "commandes", {}, Maquette.env.copy(states = etats, tablet = true), fraicheur, showTabs = false, fill = true, quiet = true, tablette = true, now = Maquette.evening,
                    bottomBar = { BarreTablette(onEteindre = {}, demander = {}) })
                else BoardView(Maquette.board, "pieces", {}, Maquette.env.copy(states = etats), fraicheur, bottomBar = { AskBar({}) }, now = Maquette.evening)
            }
        }
}

/** Croquis 177, planche A : les lueurs du fond au téléphone. « Pas d'information, pas de lueur. » */
class LueursShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(Pliant.EXTERIEUR))
    @Test fun maisonEteinte() = paparazzi.snapshot { MaisonLueurs.Tableau(MaisonLueurs.eteinte) }
    @Test fun lampes() = paparazzi.snapshot { MaisonLueurs.Tableau(MaisonLueurs.lampes) }
    @Test fun lampesEtMusique() = paparazzi.snapshot { MaisonLueurs.Tableau(MaisonLueurs.musique) }
    @Test fun ventilateur() = paparazzi.snapshot { MaisonLueurs.Tableau(MaisonLueurs.ventilateur) }
    @Test fun alerte() = paparazzi.snapshot { MaisonLueurs.Tableau(MaisonLueurs.alerte) }
    /** La maison ne répond plus : les lueurs sont éteintes, même si le dernier état connu avait des lampes et de la musique. */
    @Test fun horsConnexion() = paparazzi.snapshot { MaisonLueurs.Tableau(MaisonLueurs.musique, Freshness.Lost) }
}

/** Croquis 177, planche B : les mêmes lueurs sur la tablette. */
class LueursTabletteShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = TABLETTE_CROQUIS)
    @Test fun maisonEteinte() = paparazzi.snapshot { MaisonLueurs.Tableau(MaisonLueurs.eteinte, tablette = true) }
    @Test fun lampesEtMusique() = paparazzi.snapshot { MaisonLueurs.Tableau(MaisonLueurs.musique, tablette = true) }
    @Test fun alerte() = paparazzi.snapshot { MaisonLueurs.Tableau(MaisonLueurs.alerte, tablette = true) }
}
