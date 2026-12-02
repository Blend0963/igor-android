package work.igor.telephone

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import work.igor.commun.VoiceLevel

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

/**
 * [voice]: the microphone's level, for the bars while Igor listens. [pop]: the
 * eye appears growing, with a small bounce, as the panel opens (croquis 53, A).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AskPanel(
    state: AskState,
    onTyped: (String) -> Unit,
    onSend: () -> Unit,
    onListen: () -> Unit,
    voice: VoiceLevel = VoiceLevel.Quiet,
    pop: Boolean = false,
) {
    // In a capture (no clock), everything is drawn as it ends.
    val still = LocalInspectionMode.current
    val eyeScale = remember { Animatable(if (pop && !still) 0.2f else 1f) }
    LaunchedEffect(Unit) {
        if (eyeScale.value < 1f) {
            delay(90)
            eyeScale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(IgorColors.fond)
            .navigationBarsPadding().imePadding().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 22.dp),
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(IgorColors.trait))
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Touching the eye: listens (after typing, or a failure), or sends what was said.
            Box(Modifier.offset(x = (-6).dp).size(56.dp).graphicsLayer { scaleX = eyeScale.value; scaleY = eyeScale.value }, contentAlignment = Alignment.Center) {
                Eye(44.dp, if (state is AskState.Thinking) Modifier else Modifier.clickableNoRipple(onListen))
                // The end of the sentence heard: Igor thinks, a ring turns around his eye.
                if (state is AskState.Thinking) ThinkingRing(56.dp)
            }
            Spacer(Modifier.width(10.dp))
            if (state is AskState.Listening || state is AskState.Thinking) VoiceBars(voice, active = state is AskState.Listening)
        }
        Spacer(Modifier.height(12.dp))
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
            is AskState.Thinking -> {
                Text(state.question, style = base.copy(fontSize = 18.sp))
                Text("Je réfléchis…", style = base.copy(color = IgorColors.pale, fontSize = 14.sp), modifier = Modifier.padding(top = 6.dp))
            }
            is AskState.Answered -> {
                Text(state.question, style = base.copy(fontSize = 18.sp))
                Spacer(Modifier.height(8.dp))
                // The answer rises, fading in.
                val shown = remember(state) { Animatable(if (still) 1f else 0f) }
                LaunchedEffect(state) { shown.animateTo(1f, tween(260)) }
                Column(Modifier.graphicsLayer { alpha = shown.value; translationY = (1f - shown.value) * 6.dp.toPx() }) {
                    Text(state.answer, style = base.copy(color = IgorColors.pale, fontSize = 16.sp, lineHeight = 22.sp))
                    if (state.done.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.done.forEach { Chip(it) }
                        }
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

private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.clickable(interactionSource = null, indication = null, onClick = onClick)
