package work.igor.explorer.ecrans.panneaux

import work.igor.explorer.ecrans.ui.*
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.Carnet
import work.igor.commun.explorer.Formats
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Texte

/** Un trajet de la liste : son jour, ses chiffres (et ceux de la voiture), son tracé sur la carte. */
@Composable
fun PanneauTrajet(etat: ExplorerEtat, ctx: ContexteExplorer) {
    val t = etat.trajets
    val x by t.choisi.collectAsState()
    val traces by t.traces.collectAsState()
    val trajet = x ?: run { TitrePanneau("Un trajet", dessous = 12.dp); Mot("Choisissez un trajet dans « Mes trajets »."); return }
    val trace = trajet.trace.ifEmpty { traces[trajet.cle].orEmpty() }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Texte(Carnet.titre(trajet, t.zone), Couleurs.texte, 20.sp)
            Texte(Carnet.jour(trajet.debut, t.maintenant(), t.zone), Couleurs.pale, 13.sp)
        }
        PuceSource(t.estEnAttente(trajet), trajet.source)
    }
    Spacer(Modifier.height(10.dp))
    val vmax = trajet.vitesses.filterNotNull().maxOrNull()
    val moyenne = if (trajet.dureeS > 0) trajet.distanceM / trajet.dureeS * 3.6 else null
    val rangees = buildList {
        add("Distance" to Formats.distance(trajet.distanceM))
        add("Durée" to Formats.duree(trajet.dureeS))
        moyenne?.takeIf { it > 0 }?.let { add("Vitesse moyenne" to "${Math.round(it)} km/h") }
        vmax?.takeIf { it > 0 }?.let { add("Vitesse maximale" to "${Math.round(it)} km/h") }
        trajet.obd.forEach { (k, v) -> OBD[k]?.let { add(it to v.replace('.', ',') + (UNITES[k] ?: "")) } }
    }
    Bloc {
        rangees.forEachIndexed { i, (k, v) ->
            Rangee(derniere = i == rangees.lastIndex) {
                Texte(k, Couleurs.pale, 14.5.sp, Modifier.weight(1f))
                Texte(v, Couleurs.texte, 14.5.sp)
            }
        }
    }
    if (t.estEnAttente(trajet)) Texte("Pas encore reçu par Igor : il partira au retour du réseau.", Couleurs.ambre, 13.5.sp, Modifier.padding(top = 8.dp))
    Boutons(
        Triple("Voir le tracé", "eye-outline") { if (trace.size >= 2) ctx.carte.cadre(trace) },
        Triple("Mes trajets", "chevron-left") { etat.panneaux.retour() },
    )
    Spacer(Modifier.height(4.dp))
}

/** Les chiffres de l'autoradio qu'on sait nommer. */
private val OBD = mapOf("fuel_l" to "Carburant", "litres" to "Carburant", "cout" to "Coût", "cost" to "Coût", "cost_eur" to "Coût",
    "l_100" to "Consommation", "eco" to "Conduite douce")
private val UNITES = mapOf("fuel_l" to " L", "litres" to " L", "cout" to " €", "cost" to " €", "cost_eur" to " €", "l_100" to " L/100 km", "eco" to " %")
