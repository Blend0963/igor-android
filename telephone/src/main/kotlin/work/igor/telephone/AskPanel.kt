package work.igor.telephone

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** What the bottom panel (croquis 50, A) shows. */
sealed interface AskState {
    /** Listening; the words heard so far. */
    data class Listening(val partial: String) : AskState
    /** No microphone (refused, or none): the question is typed. */
    data class Typing(val text: String) : AskState
    data class Thinking(val question: String) : AskState
    data class Answered(val question: String, val answer: String, val done: List<String>) : AskState
    data class Failed(val question: String?, val reason: String) : AskState
}

private val base = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AskPanel(state: AskState, onTyped: (String) -> Unit, onSend: () -> Unit, onListen: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(IgorColors.fond)
            .navigationBarsPadding().imePadding().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 22.dp),
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(IgorColors.trait))
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Touching the eye listens again (after typing, or after a failure).
            // Touching the eye: listens (after typing, or a failure), or sends what was said.
            Eye(44.dp, if (state is AskState.Thinking) Modifier else Modifier.clickableNoRipple(onListen))
            Spacer(Modifier.width(16.dp))
            if (state is AskState.Listening || state is AskState.Thinking) Bars(active = state is AskState.Listening)
        }
        Spacer(Modifier.height(18.dp))
        when (state) {
            is AskState.Listening -> Text(state.partial.ifBlank { "Je vous écoute. Touchez l'œil quand vous avez fini." }, style = base.copy(fontSize = 18.sp, color = if (state.partial.isBlank()) IgorColors.pale else IgorColors.texte))
            is AskState.Typing -> Row(
                Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(IgorColors.carte).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = state.text, onValueChange = onTyped, singleLine = true,
                    textStyle = base.copy(fontSize = 17.sp), cursorBrush = SolidColor(IgorColors.texte),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { onSend() }),
                    decorationBox = { inner -> if (state.text.isEmpty()) Text("Demander à Igor…", style = base.copy(color = IgorColors.sourd, fontSize = 17.sp)); inner() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            is AskState.Thinking -> Text(state.question, style = base.copy(fontSize = 18.sp))
            is AskState.Answered -> {
                Text(state.question, style = base.copy(fontSize = 18.sp))
                Spacer(Modifier.height(8.dp))
                Text(state.answer, style = base.copy(color = IgorColors.pale, fontSize = 16.sp, lineHeight = 22.sp))
                if (state.done.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.done.forEach { Chip(it) }
                    }
                }
            }
            is AskState.Failed -> {
                state.question?.let { Text(it, style = base.copy(fontSize = 18.sp)); Spacer(Modifier.height(8.dp)) }
                Text(state.reason, style = base.copy(color = IgorColors.ambre, fontSize = 16.sp))
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Chip(label: String) {
    Row(Modifier.clip(RoundedCornerShape(12.dp)).background(IgorColors.texte).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(IgorColors.ambre))
        Spacer(Modifier.width(7.dp))
        Text(label, style = base.copy(color = IgorColors.fond, fontSize = 13.sp, fontWeight = FontWeight.Medium))
    }
}

/** The voice's bars, as on the site: they move while Igor listens, rest while he thinks. */
@Composable
private fun Bars(active: Boolean) {
    val t = rememberInfiniteTransition(label = "voix")
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(30.dp)) {
        repeat(7) { i ->
            val h by t.animateFloat(6f, 26f, infiniteRepeatable(tween(500, delayMillis = i * 120), RepeatMode.Reverse), label = "barre$i")
            Box(Modifier.width(3.5.dp).height((if (active) h else 6f).dp).clip(RoundedCornerShape(2.dp)).background(if (active) IgorColors.texte else IgorColors.sourd))
        }
    }
}

private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.clickable(interactionSource = null, indication = null, onClick = onClick)
