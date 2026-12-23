package work.igor.telephone

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.Freshness
import work.igor.telephone.coeur.LocalPageTableau
import work.igor.telephone.montre.MaquetteMontre
import work.igor.telephone.montre.DonneesSante
import work.igor.telephone.montre.OngletSante
import work.igor.telephone.montre.SanteVue
import work.igor.theme.SocleIgor
import work.igor.theme.Teintes
import work.igor.theme.fondIgor
import work.igor.theme.verre

/*
 * Les retours du vrai téléphone (23 décembre 2026), montrés là où les captures d'avant ne regardaient pas : une page EN
 * COURS de défilement (le contenu sous un élément fixe), un pager À MI-GLISSEMENT (deux pages côte à côte), un bouton
 * PRESSÉ. Les preuves chiffrées sur ces images sont dans RetoursAppareilPreuvesTest.
 */
/** Les pièces des essais de l'appui : un bouton arrondi en relief et une barre d'onglets à plat, comme en bas d'Explorer. */
internal class Bornes { var bouton = androidx.compose.ui.geometry.Rect.Zero; var onglet = androidx.compose.ui.geometry.Rect.Zero }

@Composable
internal fun PiecesAppui(presse: Boolean, bornes: Bornes = Bornes()) {
    val bouton = remember { MutableInteractionSource() }
    val onglet = remember { MutableInteractionSource() }
    // (Un instant d'attente : les pièces doivent être posées et à l'écoute avant le doigt.)
    if (presse) LaunchedEffect(Unit) { repeat(3) { kotlinx.coroutines.yield() }; bouton.emit(PressInteraction.Press(Offset(20f, 20f))); onglet.emit(PressInteraction.Press(Offset(20f, 20f))) }
    Column(Modifier.fillMaxSize().fondIgor(), verticalArrangement = Arrangement.SpaceBetween) {
        Box(Modifier.fillMaxWidth().padding(top = 80.dp), contentAlignment = Alignment.Center) {
            // Le toucher AVANT la forme, comme le bouton « Ajouter » du casier : un voile rectangulaire déborderait de l'arrondi.
            Box(Modifier.onGloballyPositioned { bornes.bouton = it.boundsInRoot() }.clickable(bouton, LocalIndication.current, role = Role.Button) {}
                .verre(26.dp, allume = Teintes.orange).padding(horizontal = 26.dp, vertical = 14.dp)) {
                Text("+  AJOUTER", style = TextStyle(color = Teintes.texte, fontSize = 17.sp))
            }
        }
        Row(Modifier.fillMaxWidth().height(84.dp)) {
            listOf("Stations", "Lieux", "Calques", "Trajets", "Voix").forEachIndexed { i, nom ->
                Column(Modifier.weight(1f).height(84.dp).then(if (i == 3) Modifier.onGloballyPositioned { bornes.onglet = it.boundsInRoot() } else Modifier)
                    .clickable(if (i == 3) onglet else remember { MutableInteractionSource() }, LocalIndication.current, role = Role.Tab) {},
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Box(Modifier.size(22.dp).verre(8.dp))
                    Text(nom, style = TextStyle(color = Teintes.pale, fontSize = 13.sp), modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

/**
 * L'ordre du vrai code : la matière PUIS le toucher (une tuile, un bouton). [seule] : une plaque touchée ; [parent] : une
 * carte qui contient [enfant], seul touché.
 */
@Composable
internal fun PiecesMatierePuisToucher(presse: Boolean, bornes: BornesPieces) {
    val seule = remember { MutableInteractionSource() }
    val enfant = remember { MutableInteractionSource() }
    if (presse) LaunchedEffect(Unit) { repeat(3) { kotlinx.coroutines.yield() }; seule.emit(PressInteraction.Press(Offset(20f, 20f))); enfant.emit(PressInteraction.Press(Offset(20f, 20f))) }
    Column(Modifier.fillMaxSize().fondIgor().padding(40.dp), verticalArrangement = Arrangement.spacedBy(60.dp)) {
        Box(Modifier.size(220.dp, 110.dp).onGloballyPositioned { bornes.seule = it.boundsInRoot() }.verre(20.dp, allume = Teintes.orange).clickable(seule, LocalIndication.current, role = Role.Button) {})
        Box(Modifier.size(260.dp, 160.dp).onGloballyPositioned { bornes.parent = it.boundsInRoot() }.verre(20.dp, allume = Teintes.orange), contentAlignment = Alignment.Center) {
            Box(Modifier.size(120.dp, 56.dp).onGloballyPositioned { bornes.enfant = it.boundsInRoot() }.verre(20.dp, allume = Teintes.orange).clickable(enfant, LocalIndication.current, role = Role.Button) {})
        }
    }
}
internal class BornesPieces { var seule = androidx.compose.ui.geometry.Rect.Zero; var parent = androidx.compose.ui.geometry.Rect.Zero; var enfant = androidx.compose.ui.geometry.Rect.Zero }

class RetoursAppareilShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.ou(Pliant.EXTERIEUR))

    // — Points 1 et 2 : un seul fond derrière les onglets et toutes les pages ; aucune couture entre deux pages glissées —
    @Test fun glissementAgendaNotes() = paparazzi.snapshot { MaquetteGlisse.Vue(ONGLET_AGENDA, 0.48f) }
    @Test fun glissementMaisonSante() = paparazzi.snapshot { MaquetteGlisse.Vue("pieces", 0.45f) }
    @Test fun glissementSanteAgenda() = paparazzi.snapshot { MaquetteGlisse.Vue(ONGLET_SANTE, 0.4f) }
    @Test fun sousLesOngletsMaison() = paparazzi.snapshot { MaquetteGlisse.Vue("pieces", 0f) }
    @Test fun sousLesOngletsAgenda() = paparazzi.snapshot { MaquetteGlisse.Vue(ONGLET_AGENDA, 0f) }
}

/** Le tableau à mi-glissement entre deux pages (les essais d'images et de preuves). */
internal object MaquetteGlisse {
    private val m = MaquetteMontre
    private val sante = DonneesSante(m.appairee, m.resume, zonesMax = 188)
    private val trois = Maquette.board.copy(views = Maquette.board.views.filter { it.path in setOf("pieces", "commandes", "musique") })

    @Composable fun Vue(depart: String, part: Float) = Glisse(depart, part)

    @Composable private fun Glisse(depart: String, part: Float, tablette: Boolean = false) {
        val pages = listOf(
            ExtraPage(ONGLET_SANTE, "Santé") { SanteVue(sante, OngletSante.Aujourdhui, {}, {}, m.h, m.zone) },
            ExtraPage(ONGLET_AGENDA, "Agenda") { CompositionLocalProvider(LocalPageTableau provides true) { work.igor.telephone.coeur.PageCoeur { Text("Agenda", style = TextStyle(color = Teintes.texte, fontSize = 26.sp), modifier = Modifier.padding(20.dp)) } } },
            ExtraPage(ONGLET_NOTES, "Notes") { CompositionLocalProvider(LocalPageTableau provides true) { work.igor.telephone.coeur.PageCoeur { Text("Notes", style = TextStyle(color = Teintes.texte, fontSize = 26.sp), modifier = Modifier.padding(20.dp)) } } },
        )
        BoardView(trois, depart, {}, Maquette.env.copy(tablet = tablette), Freshness.Live, bottomBar = if (tablette) null else ({ AskBar({}) }),
            extraPages = if (tablette) emptyList() else pages, fill = tablette, tablette = tablette, glissement = part)
    }
}

/** Point 3, sur un écran court (la page a de quoi défiler) : rien ne passe sur un élément fixe ; ce qui défile s'efface AVANT lui. */
class RetoursDefilementShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = Pliant.EXTERIEUR.copy(screenHeight = 1500))
    private val m = MaquetteMontre
    private val sante = DonneesSante(m.appairee, m.resume, zonesMax = 188)
    private val trois = Maquette.board.copy(views = Maquette.board.views.filter { it.path in setOf("pieces", "commandes", "musique") })

    /** Santé dans le tableau, comme sur le téléphone : les onglets, le titre, le sélecteur fixe, puis ce qui défile. */
    @Composable private fun Sante(defile: Int) {
        val pages = listOf(ExtraPage(ONGLET_SANTE, "Santé") {
            SanteVue(sante, OngletSante.Aujourdhui, {}, {}, m.h, m.zone, defilement = remember { ScrollState(defile) })
        })
        BoardView(trois, ONGLET_SANTE, {}, Maquette.env, Freshness.Live, bottomBar = { AskBar({}) }, extraPages = pages)
    }

    @Test fun santeAuRepos() = paparazzi.snapshot { Sante(0) }
    @Test fun santeDebutDeDefilement() = paparazzi.snapshot { Sante(24) }
    @Test fun santeEnDefilement() = paparazzi.snapshot { Sante(190) }

}

/** La feuille d'une lampe aux deux largeurs de téléphone demandées (360 et 412 dp) : rien ne dépasse, les libellés sont entiers. */
class OptionsLargeursShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 2340))

    private fun s(id: String, state: String, attrs: String) = work.igor.commun.EntityState(id, state, kotlinx.serialization.json.Json.parseToJsonElement(attrs) as kotlinx.serialization.json.JsonObject)
    private val cuisine = s("light.cuisine", "on", """{"brightness":255,"color_mode":"color_temp","color_temp_kelvin":2200,"hs_color":[30,60],"supported_color_modes":["color_temp","hs"],"effect_list":["Arc-en-ciel","Respire"],"min_color_temp_kelvin":2200,"max_color_temp_kelvin":6500}""")
    private val froide = s("light.cuisine", "on", """{"brightness":255,"color_mode":"color_temp","color_temp_kelvin":6500,"supported_color_modes":["color_temp","hs"],"min_color_temp_kelvin":2200,"max_color_temp_kelvin":6500}""")
    private val ventilo = s("fan.ventilo", "on", """{"percentage":50,"percentage_step":25,"preset_modes":["Normal","Nuit","Naturel"],"preset_mode":"Normal","oscillating":true}""")
    private val volet = s("cover.volet", "open", """{"current_position":60,"supported_features":15}""")
    private val enceinte = s("media_player.enceinte", "playing", """{"volume_level":0.4,"media_title":"FIP","supported_features":21437}""")
    private val spec = work.igor.commun.TileSpec("light.cuisine", "Cuisine", null)

    /** [dp] de large : le Pixel 5 à 440 dpi fait 393 dp ; 360 et 412 se règlent par la densité. */
    private fun large(dp: Int, contenu: @Composable () -> Unit) {
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 2340, density = com.android.resources.Density.create(1080 * 160 / dp), xdpi = 1080 * 160 / dp, ydpi = 1080 * 160 / dp))
        paparazzi.snapshot { Box(Modifier.fillMaxSize().fondIgor(), contentAlignment = Alignment.BottomCenter) { contenu() } }
    }

    @Test fun blancChaud360() = large(360) { OptionsPanel(spec, cuisine, page = "Blanc") {} }
    @Test fun blancChaud412() = large(412) { OptionsPanel(spec, cuisine, page = "Blanc") {} }
    @Test fun blancFroid360() = large(360) { OptionsPanel(spec, froide, page = "Blanc") {} }
    @Test fun couleur360() = large(360) { OptionsPanel(spec, cuisine, page = "Couleur") {} }
    @Test fun lampe360() = large(360) { OptionsPanel(spec, cuisine) {} }
    @Test fun lampe412() = large(412) { OptionsPanel(spec, cuisine) {} }
    @Test fun ventilateur360() = large(360) { OptionsPanel(work.igor.commun.TileSpec("fan.ventilo", "Ventilateur", null), ventilo) {} }
    @Test fun volet360() = large(360) { OptionsPanel(work.igor.commun.TileSpec("cover.volet", "Volet", null), volet) {} }
    @Test fun enceinte360() = large(360) { OptionsPanel(work.igor.commun.TileSpec("media_player.enceinte", "Enceinte", null), enceinte) {} }
}
