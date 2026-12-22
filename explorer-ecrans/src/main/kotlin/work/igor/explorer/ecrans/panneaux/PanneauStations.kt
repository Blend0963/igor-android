package work.igor.explorer.ecrans.panneaux

import work.igor.explorer.ecrans.ui.*
import work.igor.theme.Teintes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.guidage.LigneStation
import work.igor.commun.explorer.guidage.TriStations
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Texte

/**
 * Onglet « Stations » (inventaire § 13) : sur le trajet (pendant le guidage), les plus proches, les moins chères ;
 * le carburant choisi (un appui passe au suivant) ; le prix du ministère ou « rupture ». Une station touchée : y aller,
 * ou une étape pendant le guidage.
 */
@Composable
fun PanneauStations(etat: ExplorerEtat, ctx: ContexteExplorer) {
    val st = etat.stations
    val tri by st.tri.collectAsState()
    val carburant by st.carburant.collectAsState()
    val lignes by st.lignes.collectAsState()
    val note by st.note.collectAsState()
    val enCours by st.enCours.collectAsState()
    val guidage by etat.guidage.actif.collectAsState()
    LaunchedEffect(Unit) { st.cherche() }
    TitrePanneau("Stations") { Puce(carburant.nom, "fuel", true, Couleurs.vert, st::carburantSuivant) }
    Row(Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TriStations.entries.filter { it != TriStations.TRAJET || guidage }.forEach { t -> Puce(t.nom, null, t == tri, Couleurs.accent) { st.trie(t) } }
    }
    Spacer(Modifier.height(10.dp))
    if (lignes.isEmpty()) Texte(if (enCours) "Recherche des stations…" else note ?: "", Couleurs.pale, 15.sp, Modifier.padding(vertical = 14.dp))
    if (lignes.isNotEmpty()) Groupe {
        lignes.forEachIndexed { i, l -> LigneDeStation(l, i == 0) { st.prixDe.value = null; etat.itineraires.versStation(l) } }
    }
    if (lignes.isNotEmpty()) note?.let { Texte(it, Couleurs.sourd, 12.sp, Modifier.padding(top = 8.dp)) }
}

/** Une station (croquis 172, « e-l ») : le prix à droite, en Rubik ; le vert dit « la moins chère », le rouge « rupture ». */
@Composable
private fun LigneDeStation(l: LigneStation, premiere: Boolean, onClick: () -> Unit) {
    LigneGroupe(premiere, Modifier.clickable(role = Role.Button, onClick = onClick)) {
        Picto("gas-station", if (l.moinsChere) Couleurs.vert else Couleurs.pale, 21.dp)
        NomEtDetail(l.station.marque.ifBlank { l.station.nom }.ifBlank { "Station" }, l.detail, Modifier.weight(1f).padding(vertical = 9.dp))
        Chiffres(l.prixTexte, when { l.moinsChere -> Couleurs.vert; l.rupture != null -> Teintes.rougeClair; l.prix == null -> Couleurs.sourd; else -> Couleurs.texte }, 16.sp)
    }
}
