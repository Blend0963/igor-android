package work.igor.telephone

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity

/*
 * PROVISOIRE (socle A0) : « Mises à jour » (plan 7, § 1.3, lot A6 ; croquis 66). Le point de branchement est posé
 * (MainActivity, SettingsScreen) ; le lot A6 possède ce fichier et le remplace en gardant la signature de [MajPage].
 * Garde-fous à venir, comme ReglagesScreen.kt : sans verrou, l'écran l'exige (onChooseLock) ; le verrou est redemandé
 * entre « préparer » et « lancer ».
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun MajPage(activity: FragmentActivity, onBack: () -> Unit, onChooseLock: () -> Unit) {
    BackHandler(onBack = onBack)
    val style = TextStyle(fontFamily = Barlow, color = IgorColors.texte, fontSize = 16.sp)
    Column(Modifier.fillMaxSize().background(IgorColors.fond).statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
        Text("‹  Mises à jour", style = style.copy(fontSize = 20.sp), modifier = Modifier.clickable(role = Role.Button, onClick = onBack).padding(vertical = 8.dp))
        Text("Cet écran arrive avec la prochaine version de l'application.", style = style.copy(color = IgorColors.sourd), modifier = Modifier.padding(top = 12.dp))
    }
}
