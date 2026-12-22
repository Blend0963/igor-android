package work.igor.telephone

import work.igor.theme.fondEcran
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val style = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

/**
 * The keypad of croquis 51: to open Igor, or to choose a code. `length` dots
 * when the code's length is known (opening), else as many as typed (4 to 8).
 */
@Composable
fun CodePad(
    title: String,
    typed: String,
    length: Int?,
    message: String?,
    onDigit: (Char) -> Unit,
    onErase: () -> Unit,
    onBiometric: (() -> Unit)? = null,
    onOk: (() -> Unit)? = null,
) {
    val view = LocalView.current
    Column(
        Modifier.fillMaxSize().background(fondEcran()).statusBarsPadding().navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Eye(72.dp)
        Spacer(Modifier.height(20.dp))
        Text(title, style = style.copy(fontSize = 22.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Light))
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.semantics { contentDescription = "${typed.length} chiffres tapés" }) {
            repeat(length ?: maxOf(4, typed.length)) { i ->
                Box(Modifier.size(12.dp).clip(CircleShape).background(if (i < typed.length) IgorColors.texte else IgorColors.trait))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(message ?: " ", style = style.copy(color = IgorColors.ambre, fontSize = 14.sp), textAlign = TextAlign.Center, modifier = Modifier.height(40.dp))
        val rows = listOf("123", "456", "789")
        rows.forEach { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) { r.forEach { d -> Key(d.toString()) { Haptics.touch(view); onDigit(d) } } }
            Spacer(Modifier.height(14.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            when {
                onBiometric != null -> Key("empreinte", small = true, onClick = onBiometric)
                onOk != null -> Key("valider", small = true, onClick = onOk)
                else -> Box(Modifier.size(72.dp))
            }
            Key("0") { Haptics.touch(view); onDigit('0') }
            Key("effacer", small = true, onClick = onErase)
        }
    }
}

@Composable
private fun Key(label: String, small: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(72.dp).clip(CircleShape).background(IgorColors.carte).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = style.copy(fontSize = if (small) 13.sp else 26.sp, color = if (small) IgorColors.pale else IgorColors.texte)) }
}
