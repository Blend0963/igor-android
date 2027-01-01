package work.igor.telephone.page205

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import java.time.ZoneId
import work.igor.commun.voiture.DepensesRoute
import work.igor.commun.voiture.MotsSante
import work.igor.commun.voiture.TrajetVu
import work.igor.commun.voiture.VoitureEnBref

/*
 * ===== Voiture (croquis 246 D) =====
 * Le kilométrage, ce qui est à surveiller, le dernier trajet, le mois, la consommation ; la santé, le plein et le dossier
 * du garage à un geste. Le détail reste celui de « Dépenses de route » et de « Santé de la voiture ».
 */

/** [v] : null tant que le carnet n'est pas lu ; [surveiller] : « 1 point à surveiller · batterie ». */
class EtatPageVoiture(val v: VoitureEnBref?, val probleme: String? = null, val surveiller: String? = null, val points: Int = 0, val sante: Boolean = false)
class GestesVoiture(
    val onTrajet: (TrajetVu) -> Unit = {}, val onTous: () -> Unit = {}, val onSante: () -> Unit = {}, val onPlein: () -> Unit = {}, val onGarage: () -> Unit = {}, val onReessayer: () -> Unit = {},
)

@Composable
fun PageVoiture(e: EtatPageVoiture, g: GestesVoiture, maintenant: Long, zone: ZoneId) {
    val v = e.v
    PageObjet(objet = {
        when {
            v == null && e.probleme != null -> CarteFeuille { Souci(e.probleme, g.onReessayer) }
            v == null -> CarteFeuille { Text("Lecture des trajets", style = mots(26, Tons.pale)) }
            v.dernier == null && v.km == null -> PageVide("Aucun trajet", "Chaque trajet de la voiture entre ici tout seul.")
            else -> {
                if (v.sous.isNotEmpty()) Text(v.sous, style = mots(25, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis)
                v.km?.let { GrosChiffre(MotsSante.nombre(it), "km") }
                e.surveiller?.let { Text(it, style = mots(27, Tons.ambre), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.clickable(role = Role.Button, onClick = g.onSante)) }
            }
        }
    }) {
        if (v == null) return@PageObjet
        // Ce qui s'affiche date de la dernière lecture réussie : la raison est dite.
        e.probleme?.let { Text(it, style = mots(22, Tons.ambre), maxLines = 2, overflow = TextOverflow.Ellipsis) }
        v.dernier?.let { t ->
            Carte {
                EtiquetteEt("Dernier trajet", VoitureEnBref.quand(t, maintenant, zone))
                LigneTrajet205(t, VoitureEnBref.detail(t), false) { g.onTrajet(t) }
            }
        }
        if (v.mois != null || v.conso != null) Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.u)) {
            v.mois?.let { m -> Chiffre(DepensesRoute.moisLong(m.mois), VoitureEnBref.euros(m.total), VoitureEnBref.partage(m), Modifier.weight(1f), g.onTous) }
            v.conso?.let { Chiffre("Consommation", VoitureEnBref.litres(it), "L/100 · 30 derniers jours", Modifier.weight(1f)) }
        }
        if (v.trajets.isNotEmpty()) Carte {
            EtiquetteEt("Trajets", "Tous les trajets", g.onTous)
            v.trajets.forEachIndexed { i, t -> LigneTrajet205(t, VoitureEnBref.court(t, maintenant, zone), i > 0) { g.onTrajet(t) } }
        }
        Grille(3, listOfNotNull(
            if (!e.sante) null else { m -> Tuile(Traits205.moteur, "Santé", if (e.points == 0) "" else if (e.points == 1) "1 point" else "${e.points} points", m, onClick = g.onSante) },
            { m -> Tuile(Traits205.pompe, "Plein fait", "à noter", m, onClick = g.onPlein) },
            if (!e.sante) null else { m -> Tuile(Traits205.notes, "Garage", "PDF, Excel", m, onClick = g.onGarage) },
        ))
    }
}

@Composable
private fun Chiffre(nom: String, valeur: String, detail: String, modifier: Modifier, onClick: (() -> Unit)? = null) = Carte(nom, modifier.fillMaxHeight(), onClick) {
    Text(valeur, style = chiffres(44, Tons.clair), maxLines = 1)
    Text(detail, style = mots(20, Tons.pale, ligne = 1.3f), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.u))
}

@Composable
private fun LigneTrajet205(t: TrajetVu, detail: String, filet: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().filetHaut(filet).clickable(role = Role.Button, onClick = onClick).heightIn(min = 88.u).padding(vertical = 12.u),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.u),
) {
    Column(Modifier.weight(1f)) {
        Text(DepensesRoute.titre(t), style = mots(25, Tons.clair, FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (detail.isNotEmpty()) Text(detail, style = mots(20, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.u))
    }
    t.totalEur?.let { Text(DepensesRoute.eur(it), style = chiffres(24, Tons.clair), maxLines = 1) }
}
