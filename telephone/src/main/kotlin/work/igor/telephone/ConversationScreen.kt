package work.igor.telephone

import work.igor.theme.clavier.auDessusDuClavier
import work.igor.theme.clavier.placeDuClavier
import work.igor.theme.ListeSansCouper
import androidx.compose.ui.layout.layout
import work.igor.theme.fondDePageIgor
import work.igor.theme.verre
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import work.igor.commun.Busy
import work.igor.commun.Said
import work.igor.commun.VoiceLevel
import work.igor.telephone.cards.AnyCard
import work.igor.telephone.cards.CardEnv

private val style = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

/**
 * The conversation, in the application (croquis 51): the thread, the cards
 * that answer, drawn as on the board and live, the field to write, the eye to
 * speak (touch to start, touch again to send).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConversationView(
    lines: List<Said>,
    busy: Busy?,
    recording: Boolean,
    typed: String,
    onTyped: (String) -> Unit,
    onSend: () -> Unit,
    onEye: () -> Unit,
    onBack: () -> Unit,
    env: CardEnv,
    icons: Map<String, String>,
    /** The microphone's level for the bars (null: the recorder's own). */
    voice: VoiceLevel? = null,
    /** Les images jointes et « Lire à voix haute » (lot T du cœur) ; null : la conversation d'avant. */
    extras: ExtrasConversation? = null,
    /** Les boutons des pièces d'Igor sous les réponses (coeur/pieces/). */
    pieces: work.igor.telephone.coeur.pieces.ActionsPieces = work.igor.telephone.coeur.pieces.ActionsPieces(),
) {
    val live by Recorder.level.collectAsState()
    val heard = voice ?: live
    val list = rememberLazyListState()
    // Le clavier qui s'ouvre raccourcit la liste (imePadding, la fenêtre en adjustResize) : le dernier message reste en vue.
    val keyboard = (placeDuClavier().getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0)
    LaunchedEffect(lines.size, busy, keyboard) { if (lines.isNotEmpty()) list.animateScrollToItem(lines.size - 1 + if (busy != null) 1 else 0) }
    CompositionLocalProvider(LocalIcons provides icons) {
        Column(Modifier.fillMaxSize().fondDePageIgor().margeHaut().margeBas().auDessusDuClavier(), horizontalAlignment = Alignment.CenterHorizontally) {
            // Croquis 172, planche B : sur une tablette, la phrase à gauche et les pièces à droite, sur toute la largeur.
            val large = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 900
            Column(Modifier.widthIn(max = if (large) 1180.dp else READING).fillMaxWidth().weight(1f)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("‹", style = style.copy(fontSize = 28.sp, color = IgorColors.pale),
                        modifier = Modifier.semantics { contentDescription = "Retour au tableau" }.clickable(role = Role.Button, onClick = onBack).padding(horizontal = 12.dp, vertical = 4.dp))
                    Text("Igor", style = style.copy(fontSize = 15.sp, color = IgorColors.pale))
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val cardWidth = min(maxWidth, READING) - 32.dp
                    // Croquis 175, planche B : sur la tablette, 28 de marge de chaque côté.
                    val bord = if (large) 28.dp else 16.dp
                    val pleine = maxWidth - bord * 2
                    ListeSansCouper(state = list, modifier = Modifier.fillMaxSize().padding(horizontal = bord), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (lines.isEmpty()) item { Text("Écrivez, ou touchez l'œil pour parler.", style = style.copy(color = IgorColors.sourd, fontSize = 15.sp), modifier = Modifier.padding(top = 24.dp)) }
                        itemsIndexed(lines) { i, s ->
                            val enPieces = large && !s.fromMe && s.composition?.vide == false
                            // Croquis 175, planche B : sur la tablette, la bulle de la demande monte en tête de la colonne de gauche de la
                            // réponse en pièces, pour que les pièces de droite commencent à sa hauteur.
                            fun montee(j: Int) = large && lines.getOrNull(j)?.let { it.fromMe && it.pieces == 0 && it.done.isEmpty() && it.scene.isEmpty() && it.composition == null } == true &&
                                lines.getOrNull(j + 1)?.let { !it.fromMe && it.composition?.vide == false } == true
                            if (montee(i)) return@itemsIndexed
                            val bulle: @Composable (Int) -> Unit = { j ->
                                val b = lines[j]
                                Text(
                                    b.text,
                                    style = style.copy(fontSize = if (large) 17.sp else 15.sp, lineHeight = if (large) 22.sp else 21.sp, color = if (b.failed) IgorColors.ambre else IgorColors.texte,
                                        lineHeightStyle = if (large) androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.None) else style.lineHeightStyle),
                                    // Croquis 175 (`.bulle`) : ce que l'on a dit est une bulle en relief, rayon 20.
                                    modifier = Modifier.widthIn(max = cardWidth * 0.82f).then(if (b.fromMe) Modifier.verre(20.dp).padding(horizontal = 18.dp, vertical = 12.dp)
                                        else Modifier.clip(RoundedCornerShape(16.dp)).background(IgorColors.carte).padding(horizontal = 14.dp, vertical = 10.dp)),
                                )
                            }
                            val avecBulle = enPieces && montee(i - 1)
                            // En large, les bulles restent dans la colonne de gauche : celle de droite est aux pièces.
                            Column(Modifier.fillMaxWidth()
                                // (La bulle montée laisse un rang vide dans la liste : son espace de 10 est repris ici.)
                                .then(if (!avecBulle) Modifier else Modifier.layout { m, c ->
                                    val p = m.measure(c); val e = 10.dp.roundToPx()
                                    layout(p.width, (p.height - e).coerceAtLeast(0)) { p.place(0, -e) }
                                })
                                .padding(end = if (large && !enPieces) pleine * 0.4565f + 28.dp * 0.5435f else 0.dp), horizontalAlignment = if (s.fromMe) Alignment.End else Alignment.Start) {
                                if (!enPieces) bulle(i)
                                // Le mode dégradé (Mistral depuis l'appareil, le site injoignable) : un petit signe sous la réponse.
                                if (!s.fromMe && s.degrade) Text(MODE_DEGRADE, style = style.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 3.dp))
                                else if (!s.fromMe) work.igor.commun.Talk.libelleModele(s.modele)?.let { Text(it, style = style.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 3.dp)) }
                                if (s.fromMe && s.pieces > 0) Text(if (s.pieces == 1) "1 image" else "${s.pieces} images", style = style.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 3.dp))
                                if (!s.fromMe && !s.failed && extras != null && s.text.isNotBlank()) {
                                    val lit = extras.lecture == s.text
                                    Text(if (lit) "■ Arrêter la lecture" else "Lire à voix haute", style = style.copy(fontSize = 12.sp, color = IgorColors.pale),
                                        modifier = Modifier.clickable(role = Role.Button) { extras.onLire(s.text) }.padding(top = 4.dp, bottom = 2.dp))
                                }
                                if (s.done.isNotEmpty()) FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    s.done.forEach { d ->
                                        Text(d, style = style.copy(fontSize = 13.sp, color = IgorColors.fond, fontWeight = FontWeight.Medium),
                                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(IgorColors.ambre).padding(horizontal = 10.dp, vertical = 5.dp))
                                    }
                                }
                                s.scene.forEach { c -> Box(Modifier.padding(top = 8.dp)) { AnyCard(c, env, cardWidth) } }
                                s.composition?.let { work.igor.telephone.coeur.pieces.CompositionIgor(it, i == lines.lastIndex && busy == null, pieces, Modifier.padding(top = if (avecBulle) 0.dp else 8.dp), if (large) pleine else cardWidth, large = large, phrase = s.text, tete = if (avecBulle) ({ bulle(i - 1) }) else null) }
                            }
                        }
                        if (busy != null) item {
                            Text(if (busy == Busy.Transcribing) "J'écoute ce que vous avez dit…" else "Igor réfléchit…", style = style.copy(color = IgorColors.pale, fontSize = 14.sp))
                        }
                    }
                }
                if (extras != null && extras.images.isNotEmpty()) Row(Modifier.padding(horizontal = 16.dp).padding(top = 6.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    extras.images.forEachIndexed { i, im ->
                        Text("Image ${i + 1} · ${(im.octets.size + 1023) / 1024} Ko  ×", style = style.copy(fontSize = 12.sp),
                            modifier = Modifier.semantics { contentDescription = "Retirer l'image ${i + 1}" }.verre(10.dp)
                                .clickable(role = Role.Button) { extras.onRetire(i) }.padding(horizontal = 9.dp, vertical = 5.dp))
                    }
                }
                Row(
                    // Croquis 175, planche B (`.saisie`) : sur la tablette, 58 de haut, à 28 des bords et 22 du bas, l'œil plein de 42.
                    (if (large) Modifier.padding(start = 28.dp, end = 28.dp, top = 10.dp, bottom = 22.dp).fillMaxWidth().height(58.dp).verre(29.dp)
                    else Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().height(52.dp).verre(26.dp)).padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.semantics { contentDescription = if (recording) "Envoyer ce que j'ai dit" else "Parler à Igor" }.clickable(interactionSource = null, indication = work.igor.theme.AppuiIgor.Muet, role = Role.Button, onClick = onEye)) {
                        if (recording) Box(Modifier.size(34.dp).clip(RoundedCornerShape(17.dp)).background(IgorColors.rouge)) else if (large) EyePlein(42.dp) else Eye(34.dp)
                    }
                    Spacer(Modifier.width(10.dp))
                    // Listening: the bars follow the voice, as in the bottom panel.
                    if (recording) { VoiceBars(heard, active = true, height = 24.dp, barWidth = 3.dp, gap = 3.dp); Spacer(Modifier.width(10.dp)) }
                    BasicTextField(
                        value = typed, onValueChange = onTyped, singleLine = true, enabled = !recording,
                        textStyle = style.copy(fontSize = 16.sp), cursorBrush = SolidColor(IgorColors.texte),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { onSend() }),
                        decorationBox = { inner ->
                            if (typed.isEmpty()) Text(if (recording) "Je vous écoute…" else "Écrire ou toucher l'œil pour parler…", style = style.copy(color = IgorColors.sourd, fontSize = 15.sp), maxLines = 1)
                            inner()
                        },
                        modifier = Modifier.weight(1f),
                    )
                    if (extras != null && !recording) {
                        Text("+", style = style.copy(fontSize = 24.sp, color = IgorColors.pale),
                            modifier = Modifier.semantics { contentDescription = "Joindre une image" }.clickable(role = Role.Button, onClick = extras.onJoindre).padding(horizontal = 8.dp))
                        Text("◉", style = style.copy(fontSize = 18.sp, color = IgorColors.pale),
                            modifier = Modifier.semantics { contentDescription = "Prendre une photo" }.clickable(role = Role.Button, onClick = extras.onPhoto).padding(horizontal = 6.dp))
                    }
                }
            }
        }
    }
}

/** Le signe du mode dégradé, sous une réponse d'Igor et dans le volet. */
const val MODE_DEGRADE = "Mode dégradé · sans la maison ni la mémoire"

/** Ce que le lot T ajoute à la conversation : les images qui partiront avec la question, et la lecture à voix haute. */
class ExtrasConversation(
    val images: List<work.igor.commun.coeur.ImageJointe>,
    val onJoindre: () -> Unit,
    val onPhoto: () -> Unit,
    val onRetire: (Int) -> Unit,
    val onLire: (String) -> Unit,
    /** La réponse en cours de lecture. */
    val lecture: String?,
)
