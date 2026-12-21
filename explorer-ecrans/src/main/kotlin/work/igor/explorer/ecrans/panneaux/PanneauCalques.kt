package work.igor.explorer.ecrans.panneaux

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
        modes = modes, onMode = { etat.basculeModeTransport(it) })
}

/** Le panneau seul, sans état (captures). */
@Composable
fun VueCalques(
    r: ReglagesCarte, onCalque: (Calque, Boolean) -> Unit, onZoomCarrefour: (Boolean) -> Unit = {}, onSatellite: (Boolean) -> Unit = {},
    modes: Set<ModeTransport> = FiltreTransports.TOUT, onMode: (ModeTransport) -> Unit = {},
) {
    TitrePanneau("Calques")
    // Le fond (12 décembre 2026) : la vue satellite, juste au-dessus des calques ; gardée d'une ouverture à l'autre.
    Section("Le fond")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Couleurs.carte2).padding(horizontal = 14.dp)) {
        LigneReglage("earth", "Vue satellite", "photos aériennes", r.satellite, Couleurs.accent, onSatellite)
    }
    Section("Sur la carte", Modifier.padding(top = 6.dp))
    val sport = r.mode == work.igor.commun.explorer.ModeCarte.SPORT
    val montres = work.igor.commun.explorer.ModeSport.calquesMontres(r)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Couleurs.carte2).padding(horizontal = 14.dp)) {
        // En Sport (croquis 148), sentiers, pistes et relief sont toujours montrés, le trafic caché : leurs lignes
        // disent ce que la carte montre et ne changent rien ; la Ville rend les choix de l'utilisateur.
        val offerts = work.igor.commun.explorer.ModeSport.calquesOfferts(r.mode)
        offerts.forEachIndexed { i, c ->
            val force = sport && (c in work.igor.commun.explorer.ModeSport.CALQUES || c in work.igor.commun.explorer.ModeSport.CACHES)
            // Croquis 162 : les modes montrés (le même réglage que dans Lieux), sous le calque allumé, avant son trait.
            val puces = c == Calque.TRANSPORTS && c in montres
            val derniere = i == offerts.lastIndex
            Ligne(c, c in montres, derniere = derniere || puces) { if (!force) onCalque(c, it) }
            if (puces) {
                PucesModesTransport(modes, onMode)
                if (!derniere) Box(Modifier.fillMaxWidth().height(1.dp).background(Couleurs.trait))
            }
        }
    }
    if (sport) Texte("Mode Sport : sentiers, pistes et relief toujours montrés, trafic caché.", Couleurs.pale, 12.sp, Modifier.padding(start = 4.dp, top = 8.dp))
    // Croquis 86 : le réglage qui coupe le zoom aux ronds-points et sorties (la carte reste en 3D qui suit).
    Section("En route", Modifier.padding(top = 6.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Couleurs.carte2).padding(horizontal = 14.dp)) {
        LigneReglage("source-branch", "Zoom aux carrefours", "à plat sur les ronds-points et les sorties", r.zoomCarrefour, Couleurs.cyan, onZoomCarrefour)
    }
}

@Composable
private fun LigneReglage(picto: String, nom: String, detail: String, allume: Boolean, couleur: Color, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!allume) }.padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Picto(picto, if (allume) couleur else Couleurs.pale, 22.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Texte(nom, Couleurs.texte, 15.5.sp)
            Texte(detail, Couleurs.sourd, 12.5.sp)
        }
        Interrupteur(allume, nom, onChange)
    }
}

@Composable @ReadOnlyComposable
private fun couleurDe(c: Calque): Color = when (c) {
    Calque.TRAFIC, Calque.TRAJETS -> Couleurs.rouge
    Calque.RELIEF -> Couleurs.vert
    else -> Couleurs.accent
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

@Composable
private fun Ligne(c: Calque, allume: Boolean, derniere: Boolean, onChange: (Boolean) -> Unit) {
    val trait = Couleurs.trait
    Row(
        Modifier.fillMaxWidth()
            .drawBehind { if (!derniere) drawLine(trait, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
            .clickable(role = Role.Switch) { onChange(!allume) }
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Picto(pictoDe(c), if (allume) couleurDe(c) else Couleurs.pale, 22.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Texte(c.nom, Couleurs.texte, 15.5.sp)
            Texte(c.detail, Couleurs.sourd, 12.5.sp)
        }
        Interrupteur(allume, c.nom, onChange)
    }
}

