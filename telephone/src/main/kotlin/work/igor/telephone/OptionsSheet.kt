package work.igor.telephone

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.EntityState
import work.igor.commun.Option
import work.igor.commun.ServiceCall
import work.igor.commun.TileSpec
import work.igor.commun.lightColor
import work.igor.commun.optionsFor
import work.igor.commun.tileLook
import kotlin.math.roundToInt

private val style = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

/**
 * The long press (croquis 51): the thing's name and state, then only the
 * options it really has. A slider sends once, when let go.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OptionsPanel(spec: TileSpec?, state: EntityState, onCall: (ServiceCall) -> Unit) {
    val options = remember(state) { optionsFor(state) }
    val look = tileLook(spec ?: TileSpec(state.entityId, null, null), state)
    val name = spec?.name ?: state.name
    Column(
        Modifier.widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(IgorColors.fond)
            .navigationBarsPadding().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 24.dp),
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(IgorColors.trait))
        Spacer(Modifier.height(14.dp))
        Text(name, style = style.copy(fontSize = 20.sp))
        Text(look.detail, style = style.copy(color = IgorColors.pale, fontSize = 14.sp))
        if (options.isEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text(
                if (state.domain == "lock" || state.domain == "alarm_control_panel") "Se commande à part, avec son code." else "Rien à régler ici.",
                style = style.copy(color = IgorColors.pale, fontSize = 14.sp),
            )
        }
        options.forEach { o ->
            Spacer(Modifier.height(16.dp))
            when (o) {
                is Option.Slider -> if (o.label == "Luminosité") Level(o, if (state.state == "on") androidx.compose.ui.graphics.Color(lightColor(state)) else IgorColors.sourd, onCall)
                else LineSlider(o, onCall)
                is Option.Toggle -> Toggle(o, onCall)
                is Option.Choices -> {
                    Label(o.label)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        o.choices.forEach { c -> Pill(c.label, c.selected) { onCall(c.call) } }
                    }
                }
                is Option.Colors -> {
                    Label(o.label)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        o.colors.forEach { c ->
                            val view = LocalView.current
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).background(Color(c.argb))
                                    .semantics { contentDescription = "couleur" }
                                    .clickable(role = Role.Button) { Haptics.touch(view); onCall(c.call) },
                            )
                        }
                    }
                }
                is Option.Actions -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    o.actions.forEach { a ->
                        val view = LocalView.current
                        Column(
                            Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(14.dp)).background(IgorColors.carte2)
                                .clickable(role = Role.Button) { Haptics.touch(view); onCall(a.call) }.padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            MdiIcon(a.icon, IgorColors.texte, 20.dp)
                            Text(a.label, style = style.copy(fontSize = 12.sp, color = IgorColors.pale), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Label(t: String) = Text(t, style = style.copy(color = IgorColors.pale, fontSize = 13.sp), modifier = Modifier.padding(bottom = 6.dp))

@Composable
private fun Pill(label: String, on: Boolean, onClick: () -> Unit) {
    val view = LocalView.current
    Box(
        Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(if (on) IgorColors.texte else IgorColors.carte)
            .semantics { stateDescription = if (on) "choisi" else "" }
            .clickable(role = Role.RadioButton) { Haptics.touch(view); onClick() }.padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = style.copy(fontSize = 14.sp, color = if (on) IgorColors.fond else IgorColors.texte), maxLines = 1) }
}

@Composable
private fun Toggle(o: Option.Toggle, onCall: (ServiceCall) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(o.label, style = style.copy(fontSize = 15.sp), modifier = Modifier.weight(1f))
        Pill(if (o.on) "Oui" else "Non", o.on) { onCall(o.call) }
    }
}

/** The big bar of croquis 51: dragged up and down, sent when let go. */
@Composable
private fun Level(o: Option.Slider, color: Color, onCall: (ServiceCall) -> Unit) {
    var value by remember(o.value) { mutableFloatStateOf(o.value) }
    val view = LocalView.current
    fun at(y: Float, h: Float) = (o.max - (y / h).coerceIn(0f, 1f) * (o.max - o.min)).coerceIn(o.min, o.max)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${o.label} · ${value.roundToInt()} ${o.unit}", style = style.copy(color = IgorColors.pale, fontSize = 13.sp))
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.width(110.dp).height(180.dp).clip(RoundedCornerShape(28.dp)).background(IgorColors.carte2)
                .semantics { contentDescription = o.label; stateDescription = "${value.roundToInt()} ${o.unit}" }
                .pointerInput(o) {
                    detectVerticalDragGestures(
                        onDragEnd = { Haptics.touch(view); onCall(o.call(value)) },
                        onVerticalDrag = { change, _ -> value = at(change.position.y, size.height.toFloat()) },
                    )
                }
                .pointerInput(o) { detectTapGestures { p -> value = at(p.y, size.height.toFloat()); Haptics.touch(view); onCall(o.call(value)) } },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(Modifier.fillMaxWidth().fillMaxHeight(((value - o.min) / (o.max - o.min)).coerceIn(0.02f, 1f)).background(color))
        }
    }
}

@Composable
private fun LineSlider(o: Option.Slider, onCall: (ServiceCall) -> Unit) {
    var value by remember(o.value) { mutableFloatStateOf(o.value) }
    val steps = (((o.max - o.min) / o.step).roundToInt() - 1).coerceIn(0, 200)
    Label("${o.label} · ${if (o.step < 1f) value.toString().replace('.', ',') else value.roundToInt().toString()} ${o.unit}")
    Slider(
        value = value, onValueChange = { value = it }, valueRange = o.min..o.max, steps = if (steps <= 100) steps else 0,
        onValueChangeFinished = { onCall(o.call(value)) },
        colors = SliderDefaults.colors(thumbColor = IgorColors.texte, activeTrackColor = IgorColors.texte, inactiveTrackColor = IgorColors.carte2),
    )
}
