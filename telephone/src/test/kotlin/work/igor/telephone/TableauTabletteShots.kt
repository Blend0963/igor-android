package work.igor.telephone

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.Test
import work.igor.commun.Board
import work.igor.commun.EntityState
import work.igor.commun.Freshness
import work.igor.commun.RawBoard
import work.igor.commun.TileSpec
import work.igor.telephone.cards.CardEnv
import java.time.LocalDateTime

/** La tablette du croquis 172, planche B : 1180 × 760 dp, en paysage. */
internal val TABLETTE_CROQUIS = DeviceConfig.NEXUS_7.copy(
    screenWidth = 1770, screenHeight = 1140, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE,
)

/** Le tableau de la tablette (croquis 172, planche B) : le salon du croquis, les options de la lampe ouvertes à droite. */
class TableauTabletteShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(TABLETTE_CROQUIS))

    private fun s(id: String, state: String, attrs: String = "{}") = EntityState(id, state, Json.parseToJsonElement(attrs) as JsonObject)
    private val etats = listOf(
        s("light.salon", "on", """{"brightness":158,"color_mode":"color_temp","color_temp_kelvin":2900,"rgb_color":[255,176,92],"hs_color":[31,64],"supported_color_modes":["color_temp","hs"],"effect_list":["Lumière","Tamisée","Cinéma","Lecture"],"effect":"Tamisée","min_color_temp_kelvin":2200,"max_color_temp_kelvin":4000}"""),
        s("light.cuisine", "on", """{"rgb_color":[120,160,255],"brightness":199}"""),
        s("light.couloir", "off"),
        s("light.bandeau", "on", """{"rgb_color":[200,120,240],"brightness":120}"""),
        s("fan.ventilateur", "on", """{"percentage":50,"percentage_step":25,"preset_modes":["Normal","Nuit","Naturel"],"preset_mode":"Normal","oscillating":true}"""),
        s("cover.volet", "closed", """{"current_position":0}"""),
        s("input_boolean.cinema", "off"),
        s("scene.tamisee", "x"),
        s("media_player.enceinte", "playing", """{"media_title":"Un morceau","media_artist":"Un groupe","volume_level":0.3,"source_list":["Radio","Salon","Bluetooth"],"source":"Radio"}"""),
        s("media_player.projecteur", "off"),
        s("vacuum.aspirateur", "docked", """{"battery_level":100}"""),
    ).associateBy { it.entityId }
    private val tableau: Board = run {
        val vues = Json.parseToJsonElement("""[
          {"title":"Salon","path":"salon","cards":[{"type":"custom:igor-tiles-card","size":"big","states":true,"columns":4,"tiles":[
            {"entity":"light.salon","name":"Salon","icon":"mdi:lightbulb"},{"entity":"light.cuisine","name":"Cuisine","icon":"mdi:lightbulb"},
            {"entity":"light.couloir","name":"Couloir","icon":"mdi:lightbulb"},{"entity":"light.bandeau","name":"Bandeau","icon":"mdi:lightbulb"},
            {"entity":"fan.ventilateur","name":"Ventilateur","icon":"mdi:fan"},{"entity":"cover.volet","name":"Volet","icon":"mdi:window-shutter"},
            {"entity":"input_boolean.cinema","name":"Cinéma","icon":"mdi:movie-open"},{"entity":"scene.tamisee","name":"Tamisée","icon":"mdi:weather-night"},
            {"entity":"media_player.enceinte","name":"Enceinte","icon":"mdi:speaker"},{"entity":"media_player.projecteur","name":"Projecteur","icon":"mdi:projector"},
            {"entity":"vacuum.aspirateur","name":"Aspirateur","icon":"mdi:robot-vacuum"}]}]},
          {"title":"Cuisine","path":"cuisine","cards":[]},{"title":"Chambre","path":"chambre","cards":[]},
          {"title":"Sécurité","path":"securite","cards":[]},{"title":"Musique","path":"musique","cards":[]}
        ]""") as JsonArray
        Board.of(RawBoard("Maison", vues.toList(), Maquette.icons))
    }
    private val env = CardEnv(etats, tablet = true)
    private val heure = LocalDateTime.of(2026, 12, 2, 19, 32)

    /** Le tableau sur son fond, avec les lueurs que l'application lit dans les mêmes états. */
    private fun capture(contenu: @androidx.compose.runtime.Composable () -> Unit) = paparazzi.snapshot {
        androidx.compose.runtime.CompositionLocalProvider(work.igor.theme.LocalLueursFigees provides true) {
            work.igor.theme.SocleIgor { work.igor.theme.LueursDuFond(work.igor.commun.theme.LueursFond.maison(etats.values, enDirect = true)); contenu() }
        }
    }

    /** La tablette de rôle : onglets, tuiles sur tout l'écran, la feuille de la lampe à droite sur l'écran flouté. */
    @Test fun lampeOuverte() = capture {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().floueSousFeuille { 1f }) { BoardView(tableau, "salon", {}, env, Freshness.Live, fill = true, quiet = true, tablette = true, now = heure,
                bottomBar = { BarreTablette(onEteindre = {}, demander = {}, maintenant = heure) }) }
            OptionsACote(TileSpec("light.salon", "Salon", "mdi:lightbulb"), etats["light.salon"], onFermer = {}, recent = emptyList()) {}
        }
    }

    /** Sans feuille : les tuiles sur tout l'écran, l'heure en bas à gauche. */
    @Test fun ferme() = capture {
        BoardView(tableau, "salon", {}, env, Freshness.Live, fill = true, quiet = true, tablette = true, now = heure,
            bottomBar = { BarreTablette(onEteindre = {}, demander = {}, maintenant = heure) })
    }

    /** Un autre appareil dans la même feuille : le ventilateur (interrupteur en tête, vitesse, mode, oscillation). */
    @Test fun ventilateurOuvert() = capture {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().floueSousFeuille { 1f }) { BoardView(tableau, "salon", {}, env, Freshness.Live, fill = true, quiet = true, tablette = true, now = heure,
                bottomBar = { BarreTablette(onEteindre = {}, demander = {}, maintenant = heure) }) }
            OptionsACote(TileSpec("fan.ventilateur", "Ventilateur", "mdi:fan"), etats["fan.ventilateur"], onFermer = {}) {}
        }
    }

    /** Le lecteur : gestes de lecture, volume, sources. */
    @Test fun enceinteOuverte() = capture {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().floueSousFeuille { 1f }) { BoardView(tableau, "salon", {}, env, Freshness.Live, fill = true, quiet = true, tablette = true, now = heure,
                bottomBar = { BarreTablette(onEteindre = {}, demander = {}, maintenant = heure) }) }
            OptionsACote(TileSpec("media_player.enceinte", "Enceinte", "mdi:speaker"), etats["media_player.enceinte"], onFermer = {}) {}
        }
    }
}
