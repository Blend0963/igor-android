package work.igor.explorer.ecrans.panneaux

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.Formats
import work.igor.explorer.ecrans.etat.chercherEtape
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Section
import work.igor.explorer.ecrans.ui.Texte

/** Le détail du guidage (la feuille du bas touchée) : l'arrivée, les étapes (à retirer), les stations, la voix, Arrêter. */
@Composable
fun PanneauGuidage(etat: ExplorerEtat, ctx: ContexteExplorer) {
    val nom by etat.guidage.nomDestination.collectAsState()
    val restant by etat.guidage.restant.collectAsState()
    val d by etat.itineraires.destination.collectAsState()
    val voix by etat.voix.mode.collectAsState()
    // En transports (croquis 122, écran 4) : le trajet en entier, arrêts à déplier, puis Arrêter.
    val dt by etat.guidage.detailTransports.collectAsState()
    dt?.let { t ->
        TitrePanneau("Votre trajet · ${work.igor.commun.explorer.Formats.duree(t.trajetS ?: t.etapes.sumOf { it.dureeS })}")
        // Les arrêts de la ligne où l'on est (ou de la prochaine) sont dépliés : le pas k de la frise est le départ de l'étape k.
        val enRoute by etat.guidage.transports.collectAsState()
        val ici = enRoute?.etape ?: 0
        val ligne = (ici until t.etapes.size).firstOrNull { !t.etapes[it].aPied }
        FriseTransports(work.igor.commun.explorer.guidage.ItineraireTransports.frise(t, nom.ifBlank { "Arrivée" }), deplies = setOfNotNull(ligne))
        Spacer(Modifier.height(14.dp))
        BoutonArreter(etat)
        return
    }
    TitrePanneau(nom.ifBlank { "Guidage" })
    restant?.let { r ->
        Texte("Arrivée à ${Formats.heure(r.arriveeMs)} · ${Formats.duree(r.secondes)} · ${Formats.distance(r.metres)}", Couleurs.pale, 15.sp)
        if (r.bouchonsMin > 0) Texte("dont ${r.bouchonsMin} min de bouchons", Couleurs.rouge, 14.sp)
    }
    val etapes = d?.etapes.orEmpty()
    if (etapes.isNotEmpty()) {
        Section("Étapes")
        etapes.forEachIndexed { i, e ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Picto("flag-variant", Couleurs.trajetEtape, 20.dp)
                Spacer(Modifier.width(10.dp))
                Texte(e.nom, Couleurs.texte, 15.sp, Modifier.weight(1f), lignes = 1)
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { etat.itineraires.retireEtape(i) }
                    .semantics { contentDescription = "Retirer l'étape" }, contentAlignment = Alignment.Center) { Picto("delete-outline", Couleurs.pale, 20.dp) }
            }
        }
    }
    if (etapes.size < 3) LigneChercherEtape { etat.chercherEtape() }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Ligne("gas-station", "Stations", Couleurs.vert, Modifier.weight(1f)) { etat.panneaux.ouvre(Panneau.STATIONS) }
        Ligne("volume-high", "Voix : ${voix.nom}", Couleurs.accent, Modifier.weight(1f)) { etat.panneaux.ouvre(Panneau.VOIX) }
    }
    Spacer(Modifier.height(10.dp))
    BoutonArreter(etat)
}

@Composable
private fun BoutonArreter(etat: ExplorerEtat) =
    Row(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(16.dp)).background(Couleurs.teinte(Couleurs.rouge, 0.25f))
        .clickable(role = Role.Button) { etat.panneaux.fermeTout(); etat.itineraires.arreter() },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Picto("close", Couleurs.rouge, 22.dp)
        Spacer(Modifier.width(8.dp))
        Texte("Arrêter le guidage", Couleurs.rouge, 17.sp, poids = FontWeight.Medium)
    }

@Composable
private fun Ligne(picto: String, nom: String, k: androidx.compose.ui.graphics.Color, modifier: Modifier, onClick: () -> Unit) =
    Row(modifier.height(48.dp).clip(RoundedCornerShape(14.dp)).background(Couleurs.carte2).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Picto(picto, k, 20.dp); Spacer(Modifier.width(8.dp)); Texte(nom, Couleurs.texte, 15.sp, lignes = 1)
    }
