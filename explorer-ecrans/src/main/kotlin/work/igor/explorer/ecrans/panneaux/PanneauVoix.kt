package work.igor.explorer.ecrans.panneaux

import work.igor.explorer.ecrans.ui.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.guidage.ChoixVoix
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.explorer.guidage.RefusVoix
import work.igor.commun.explorer.guidage.VoixIgor
import work.igor.explorer.ecrans.etat.EssaiVoix
import work.igor.explorer.ecrans.etat.EtatVoix
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Texte

/**
 * Onglet « Voix » : ce que le guidage dit (Tout, Alertes, Muet) et qui le dit (la voix d'Igor ou celle du téléphone),
 * gardés d'une fois sur l'autre ; la voix qui parle en ce moment ; « Essayer la voix ».
 */
@Composable
fun PanneauVoix(etat: ExplorerEtat, ctx: ContexteExplorer) {
    val mode by etat.voix.mode.collectAsState()
    TitrePanneau("Voix")
    // Croquis 172 : les mêmes cartes de verre que les itinéraires ; le choix retenu s'éclaire, sans couleur.
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ModeVoix.entries.forEach { m ->
            val choisi = m == mode
            Row(Modifier.fillMaxWidth().tuile(choisi, 20.dp)
                .clickable(role = Role.RadioButton) { etat.voix.choisis(m) }.semantics { selected = choisi }.padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Picto(when (m) { ModeVoix.TOUT -> "volume-high"; ModeVoix.ALERTES -> "volume-medium"; ModeVoix.MUET -> "volume-off" },
                    if (choisi) Couleurs.texte else Couleurs.pale, 21.dp)
                Spacer(Modifier.width(13.dp))
                Column(Modifier.weight(1f)) {
                    Texte(m.nom, Couleurs.texte, 16.sp, poids = FontWeight.Medium)
                    Texte(m.detail, Couleurs.pale, 12.5.sp)
                }
                if (choisi) Picto("check", Couleurs.texte, 18.dp)
            }
        }
    }
    SuiteVoix(etat, ctx)
}

/** Qui parle, l'essai de la voix et le diagnostic : sous le choix de ce qui se dit. */
@Composable
internal fun SuiteVoix(etat: ExplorerEtat, ctx: ContexteExplorer) {
    val mode by etat.voix.mode.collectAsState()
    val essai by etat.voix.essai.collectAsState()
    val qui by etat.voix.choix.collectAsState()
    val refus by etat.voix.refus.collectAsState()
    // Qui parle : la voix d'Igor (le site) ou celle du téléphone ; et celle qui parle en ce moment, avec la raison
    // quand le téléphone a pris le relais.
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChoixVoix.entries.forEach { c ->
            val choisi = c == qui
            Box(Modifier.weight(1f).height(48.dp).tuile(choisi)
                .clickable(role = Role.RadioButton) { etat.voix.choisisVoix(c) }.semantics { selected = choisi },
                contentAlignment = Alignment.Center) {
                Texte(c.nom, if (choisi) Couleurs.texte else Couleurs.pale, 12.5.sp, poids = FontWeight.Medium, lignes = 1)
            }
        }
    }
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        val repli = qui == ChoixVoix.IGOR && refus != null && refus != RefusVoix.PHRASE
        Picto(if (repli || qui == ChoixVoix.TELEPHONE) "cellphone" else "volume-high", if (repli) Couleurs.ambre else Couleurs.pale, 16.dp)
        Spacer(Modifier.width(6.dp))
        Texte("Parle : ${VoixIgor.quiParle(qui, refus)}", if (repli) Couleurs.ambre else Couleurs.pale, 13.sp)
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = etat.voix::essaie).padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Picto("volume-medium", if (mode == ModeVoix.MUET) Couleurs.sourd else Couleurs.texte, 20.dp)
        Spacer(Modifier.width(8.dp))
        Texte("Essayer la voix", if (mode == ModeVoix.MUET) Couleurs.sourd else Couleurs.texte, 15.sp, poids = FontWeight.Medium)
    }
    // Ce que l'essai a donné : surtout pourquoi la voix ne peut pas parler (au lieu de ne rien faire).
    when (val e = essai) {
        null -> {}
        EssaiVoix.Prepare -> Texte("La voix se prépare…", Couleurs.pale, 13.sp, Modifier.padding(top = 2.dp))
        EssaiVoix.Parle -> Texte("La voix parle : « ${EtatVoix.PHRASE} »", Couleurs.pale, 13.sp, Modifier.padding(top = 2.dp))
        EssaiVoix.Dit -> Texte("Phrase dite par : ${VoixIgor.quiParle(qui, refus)}. Rien entendu ? Vérifiez le volume « multimédia » et la sortie du son (Bluetooth).", Couleurs.pale, 13.sp, Modifier.padding(top = 2.dp))
        is EssaiVoix.Echec -> Texte(e.raison, Couleurs.ambre, 14.sp, Modifier.padding(top = 2.dp))
    }
    Texte("Virages à 450, 130 et 40 m ; radars, péages, ferries, zones à faibles émissions et météo en alertes.", Couleurs.sourd, 12.sp, Modifier.padding(top = 6.dp))
    Spacer(Modifier.height(10.dp))
    LigneDiagnosticCarte(etat, ctx)
}
