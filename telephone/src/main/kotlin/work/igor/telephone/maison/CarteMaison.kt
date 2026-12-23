package work.igor.telephone.maison

import work.igor.theme.interrupteur
import work.igor.theme.verre
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.maison.EtatMaison
import work.igor.commun.maison.Phrases
import work.igor.telephone.IgorColors
import work.igor.telephone.coeur.Bouton
import work.igor.telephone.coeur.SorteBouton
import work.igor.telephone.coeur.txt

// Le violet du thème (croquis 172) : la teinte du mode invité.
private val VIOLET = IgorColors.violet

/**
 * En tête de l'accueil (croquis 170, G4 ; croquis 167, S5) : le mode invité (activer d'un toucher, désactiver avec
 * l'empreinte) et la sourdine d'Igor (« Réveiller »). Rien tant que l'état n'est pas lu (téléphone qui n'y a pas droit,
 * site trop ancien).
 */
@Composable
fun CarteMaison() {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { MaisonTelephone.relis(ctx) }
    val e by MaisonTelephone.etat.collectAsState()
    val refus by MaisonTelephone.refus.collectAsState()
    CarteMaisonVue(e ?: return, refus,
        onActiverInvite = { MaisonTelephone.invite(ctx, true) },
        onDesactiverInvite = { ctx.startActivity(Intent(ctx, DesactiverInviteActivity::class.java)) },
        onReveiller = { MaisonTelephone.sourdine(ctx, false) },
    )
}

@Composable
fun CarteMaisonVue(e: EtatMaison, refus: String?, onActiverInvite: () -> Unit, onDesactiverInvite: () -> Unit, onReveiller: () -> Unit) {
    val forme = RoundedCornerShape(18.dp)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (e.invite) Column(
            Modifier.fillMaxWidth().clip(forme).background(VIOLET.copy(alpha = 0.14f)).border(1.dp, VIOLET.copy(alpha = 0.5f), forme).padding(16.dp),
        ) {
            Text(Phrases.titreInvite, style = txt.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium))
            Text(Phrases.detailInvite, style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            Bouton(Phrases.DESACTIVER, onDesactiverInvite, Modifier.fillMaxWidth(), SorteBouton.PRINCIPAL)
        } else Row(
            Modifier.fillMaxWidth().verre(18.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Mode invité", style = txt.copy(fontSize = 15.sp))
                Text("Activer : un toucher, sans empreinte (cela ne fait que fermer).", style = txt.copy(fontSize = 12.sp, color = IgorColors.pale))
            }
            // L'interrupteur d'Igor, le même que partout (il s'enfonce, sans l'ondulation de Material).
            Box(Modifier.size(52.dp, 48.dp).semantics { contentDescription = "Mode invité"; stateDescription = "éteint" }
                .interrupteur(false, onClick = onActiverInvite), contentAlignment = Alignment.Center) { work.igor.telephone.coeur.Interrupteur(false) }
        }
        e.sourdine?.let { s ->
            Row(
                Modifier.fillMaxWidth().clip(forme).background(IgorColors.ambre.copy(alpha = 0.12f)).border(1.dp, IgorColors.ambre.copy(alpha = 0.5f), forme)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(Phrases.titreSourdine, style = txt.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium))
                    Text(Phrases.detailSourdine(s, ReglesMaison.heure(s.jusquA)), style = txt.copy(fontSize = 12.sp, color = IgorColors.pale))
                }
                Bouton(Phrases.REVEILLER, onReveiller, Modifier.padding(start = 10.dp))
            }
        }
        refus?.let { Text(it, style = txt.copy(fontSize = 13.sp, color = IgorColors.ambre)) }
    }
}
