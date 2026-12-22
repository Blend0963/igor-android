package work.igor.telephone

import work.igor.theme.fondEcran
import work.igor.theme.verre
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Le verrou est un choix (6 décembre) : sans verrou réglé, un geste sensible (appareils, réglages d'Igor)
 * passe après cette confirmation à l'écran ; avec un verrou, c'est lui qui est redemandé (LockAgain, l'empreinte).
 * La règle est LockRules.garde (commun, essayée).
 */

private val style = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

/** La confirmation à l'écran d'un geste, quand aucun verrou n'est réglé. */
@Composable
fun ConfirmeGeste(question: String, onOui: () -> Unit, onNon: () -> Unit) {
    BackHandler { onNon() }
    Column(Modifier.fillMaxSize().background(fondEcran()).statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(24.dp)) {
            Eye(44.dp)
            Text(question, style = style.copy(fontSize = 22.sp), modifier = Modifier.padding(top = 18.dp))
            Text("Aucun verrou n'est réglé sur ce téléphone : une confirmation suffit. Si vous en mettez un (Réglages, « Verrou de l'application »), il vous sera redemandé ici.",
                style = style.copy(color = IgorColors.pale, fontSize = 14.sp), modifier = Modifier.padding(top = 10.dp))
            Row(Modifier.padding(top = 22.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Confirmer", style = style.copy(fontSize = 16.sp, color = IgorColors.fond, fontWeight = FontWeight.Medium),
                    modifier = Modifier.clip(RoundedCornerShape(24.dp)).background(IgorColors.texte).clickable(role = Role.Button, onClick = onOui).padding(horizontal = 22.dp, vertical = 12.dp))
                Text("Annuler", style = style.copy(fontSize = 16.sp),
                    modifier = Modifier.verre(24.dp).clickable(role = Role.Button, onClick = onNon).padding(horizontal = 22.dp, vertical = 12.dp))
            }
        }
    }
}
