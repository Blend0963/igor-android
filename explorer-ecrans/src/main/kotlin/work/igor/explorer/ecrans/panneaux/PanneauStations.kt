package work.igor.explorer.ecrans.panneaux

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
    Row(verticalAlignment = Alignment.CenterVertically) {
        TitrePanneau("Stations")
        Spacer(Modifier.weight(1f))
        Puce(carburant.nom, "fuel", true, Couleurs.vert, st::carburantSuivant)
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TriStations.entries.filter { it != TriStations.TRAJET || guidage }.forEach { t -> Puce(t.nom, null, t == tri, Couleurs.accent) { st.trie(t) } }
    }
    Spacer(Modifier.height(10.dp))
    if (lignes.isEmpty()) Texte(if (enCours) "Recherche des stations…" else note ?: "", Couleurs.pale, 15.sp, Modifier.padding(vertical = 14.dp))
    Column {
        lignes.forEach { l -> LigneDeStation(l) { st.prixDe.value = null; etat.itineraires.versStation(l) } }
    }
    if (lignes.isNotEmpty()) note?.let { Texte(it, Couleurs.sourd, 12.sp, Modifier.padding(top = 8.dp)) }
}

@Composable
private fun LigneDeStation(l: LigneStation, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Picto("gas-station", if (l.moinsChere) Couleurs.vert else Couleurs.pale, 22.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Texte(l.station.marque.ifBlank { l.station.nom }.ifBlank { "Station" }, Couleurs.texte, 16.sp, lignes = 1)
            Texte(l.detail, Couleurs.pale, 13.sp, lignes = 1)
        }
        Spacer(Modifier.width(8.dp))
        Texte(l.prixTexte, when { l.moinsChere -> Couleurs.vert; l.rupture != null -> Couleurs.rouge; l.prix == null -> Couleurs.sourd; else -> Couleurs.texte },
            16.sp, poids = FontWeight.Medium)
    }
}
