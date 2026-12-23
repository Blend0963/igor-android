package work.igor.explorer.ecrans.panneaux

import work.igor.theme.interrupteur
import work.igor.explorer.ecrans.ui.*
import work.igor.theme.verre
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.FiltreTransports
import work.igor.commun.explorer.ModeTransport
import work.igor.commun.explorer.ReglagesCarte
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.basculeModeTransport
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Interrupteur
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Section
import work.igor.explorer.ecrans.ui.Texte

/**
 * Les calques de la carte (croquis 59, image 7 ; croquis 119) : chacun d'un interrupteur, gardés à chaque toucher, sauf
 * le relief, coupé à chaque ouverture d'Explorer. Plus de thème ni d'éclairage à choisir (12 décembre 2026) : la carte
 * est Mapbox, éclairée selon le soleil ; « Mes thèmes » (croquis 75) n'est plus dans Explorer. Au-dessus, la vue
 * satellite (12 décembre 2026), gardée.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun PanneauCalques(etat: ExplorerEtat, ctx: ContexteExplorer) {
    val r by etat.carte.reglages.collectAsState()
    val modes by etat.chercher.couche.modesTransport.collectAsState()
    VueCalques(r, onCalque = etat.carte::bascule, onZoomCarrefour = etat.carte::zoomCarrefour, onSatellite = etat.carte::satellite,
        modes = modes, onMode = { etat.basculeModeTransport(it) }, onCourbes = etat.carte::courbesSport)
}

/** Le panneau seul, sans état (captures). */
@Composable
fun VueCalques(
    r: ReglagesCarte, onCalque: (Calque, Boolean) -> Unit, onZoomCarrefour: (Boolean) -> Unit = {}, onSatellite: (Boolean) -> Unit = {},
    modes: Set<ModeTransport> = FiltreTransports.TOUT, onMode: (ModeTransport) -> Unit = {},
    onCourbes: (Boolean) -> Unit = {},
) {
    TitrePanneau("Calques")
    // Le fond (12 décembre 2026) : la vue satellite, juste au-dessus des calques ; gardée d'une ouverture à l'autre.
    Section("Le fond")
    Groupe { LigneReglage("earth", "Vue satellite", "photos aériennes", r.satellite, true, onSatellite) }
    Section("Sur la carte")
    val sport = r.mode == work.igor.commun.explorer.ModeCarte.SPORT
    val montres = work.igor.commun.explorer.ModeSport.calquesMontres(r)
    Groupe {
        // En Sport (croquis 148), sentiers, pistes et relief sont toujours montrés, le trafic caché : leurs lignes
        // disent ce que la carte montre et ne changent rien ; la Ville rend les choix de l'utilisateur.
        val offerts = work.igor.commun.explorer.ModeSport.calquesOfferts(r.mode)
        offerts.forEachIndexed { i, c ->
            val force = sport && (c in work.igor.commun.explorer.ModeSport.CALQUES || c in work.igor.commun.explorer.ModeSport.CACHES)
            LigneReglage(pictoDe(c), c.nom, c.detail, c in montres, i == 0) { if (!force) onCalque(c, it) }
            // Croquis 162 : les modes montrés (le même réglage que dans Lieux), sous le calque allumé ; le filet de la
            // ligne suivante les sépare de la suite.
            if (c == Calque.TRANSPORTS && c in montres) PucesModesTransport(modes, onMode)
        }
        // Croquis 178, planche C : en Sport, les courbes sont éteintes ; on peut les remettre.
        if (sport) LigneReglage("terrain", "Courbes de niveau", "une sur cinq, très pâles", r.courbesSport, false, onCourbes)
    }
    if (sport) Texte("Mode Sport : sentiers, pistes et relief toujours montrés, trafic caché.", Couleurs.pale, 12.sp, Modifier.padding(start = 4.dp, top = 8.dp))
    // Croquis 86 : le réglage qui coupe le zoom aux ronds-points et sorties (la carte reste en 3D qui suit).
    Section("En route")
    Groupe { LigneReglage("source-branch", "Zoom aux carrefours", "à plat sur les ronds-points et les sorties", r.zoomCarrefour, true, onZoomCarrefour) }
}

/**
 * Un calque et son interrupteur (croquis 172, « e-l ») : l'ambre de l'interrupteur dit « allumé » ; le pictogramme
 * d'un calque éteint s'efface d'un cran. Plus de couleur par calque : elle ne disait aucun état.
 */
@Composable
private fun LigneReglage(picto: String, nom: String, detail: String, allume: Boolean, premiere: Boolean, onChange: (Boolean) -> Unit) {
    LigneGroupe(premiere, Modifier.interrupteur(allume) { onChange(!allume) }) {
        Picto(picto, if (allume) Couleurs.texte else Couleurs.pale, 21.dp)
        // Croquis 175 : la ligne reste à 56 dp même quand le détail prend deux lignes (3 dp d'air).
        NomEtDetail(nom, detail, Modifier.weight(1f).padding(vertical = 3.dp), lignesDetail = 3)
        Interrupteur(allume, nom, onChange)
    }
}

private fun pictoDe(c: Calque) = when (c) {
    Calque.TRAFIC -> "traffic-light"
    Calque.SENTIERS -> "hiking"
    Calque.PISTES -> "ski"
    Calque.RELIEF -> "terrain"
    Calque.TRANSPORTS -> "subway-variant"
    Calque.SOUVENIRS -> "image-multiple"
    Calque.TRAJETS -> "map-marker-path"
}

