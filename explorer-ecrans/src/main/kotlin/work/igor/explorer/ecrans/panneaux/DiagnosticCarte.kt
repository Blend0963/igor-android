package work.igor.explorer.ecrans.panneaux

import work.igor.explorer.ecrans.ui.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import work.igor.commun.explorer.DiagnosticCarte
import work.igor.commun.explorer.LigneDiagnostic
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Texte

/**
 * « Diagnostic de la carte » : une ligne discrète ; touchée, elle appelle quelques adresses d'igor-geo et liste pour
 * chacune « OK » ou la raison (commun : DiagnosticCarte, RaisonGeo). Aucune clé ni adresse n'est montrée.
 * [lignes] : un résultat déjà là (les captures).
 */
@Composable
fun LigneDiagnosticCarte(etat: ExplorerEtat, ctx: ContexteExplorer, lignes: List<LigneDiagnostic>? = null) {
    val scope = rememberCoroutineScope()
    var resultat by remember { mutableStateOf(lignes) }
    var enCours by remember { mutableStateOf(false) }
    var mot by remember { mutableStateOf<String?>(null) }
    Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = !enCours, role = Role.Button) {
        val geo = ctx.geo
        if (geo == null) { mot = "La carte n'est pas reliée au site d'Igor : ouvrez Igor pour appairer ce téléphone."; return@clickable }
        mot = null; enCours = true; resultat = emptyList()
        scope.launch {
            try { DiagnosticCarte.fais(geo, etat.carte.position.value?.point) { resultat = it } } finally { enCours = false }
        }
    }.padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Picto("map-marker-path", Couleurs.sourd, 18.dp)
        Spacer(Modifier.width(8.dp))
        Texte(if (enCours) "Diagnostic de la carte…" else "Diagnostic de la carte", Couleurs.pale, 14.sp)
    }
    mot?.let { Texte(it, Couleurs.ambre, 13.sp) }
    resultat?.takeIf { it.isNotEmpty() }?.let { l ->
        Column(Modifier.padding(start = 4.dp, top = 2.dp)) {
            l.forEach { Texte(it.texte, if (it.ok) Couleurs.vert else Couleurs.ambre, 13.sp, Modifier.padding(vertical = 2.dp)) }
            if (!enCours) Texte("Partager ce résultat", Couleurs.accent, 13.sp,
                Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { ctx.actions.partage("Diagnostic de la carte", DiagnosticCarte.texte(l)) }.padding(vertical = 6.dp))
        }
    }
}
