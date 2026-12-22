package work.igor.telephone

import work.igor.theme.fondEcran
import work.igor.theme.verre
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.BoardRef

private val style = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

/** « ⋯ › Tableaux »: the boards of this device's role; the one shown is marked. Null: being read. */
@Composable
fun BoardsView(boards: List<BoardRef>?, problem: String?, current: String?, onOpen: (BoardRef) -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(fondEcran()).statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("‹  Tableaux", style = style.copy(fontSize = 20.sp), modifier = Modifier.clickable(role = Role.Button, onClick = onBack).padding(vertical = 8.dp))
            Spacer(Modifier.height(12.dp))
            when {
                problem != null -> Text(problem, style = style.copy(color = IgorColors.ambre, fontSize = 15.sp))
                boards == null -> Text("Lecture des tableaux…", style = style.copy(color = IgorColors.pale, fontSize = 15.sp))
                boards.isEmpty() -> Text("Aucun tableau n'est ouvert à cet appareil.", style = style.copy(color = IgorColors.pale, fontSize = 15.sp))
            }
            boards.orEmpty().forEach { b ->
                val on = b.urlPath == current
                Row(
                    Modifier.padding(top = 8.dp).fillMaxWidth().height(56.dp).verre(14.dp)
                        .clickable(role = Role.Button) { onOpen(b) }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(b.title, style = style.copy(fontSize = 16.sp), modifier = Modifier.weight(1f))
                    Text(if (on) "affiché" else "›", style = style.copy(fontSize = if (on) 13.sp else 18.sp, color = IgorColors.pale))
                }
            }
        }
    }
}
