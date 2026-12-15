package work.igor.telephone

import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.Canvas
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
import work.igor.commun.coeur.LireAVoixHaute
import work.igor.commun.musique.MusiqueParIgor
import work.igor.voiture.ecrans.parler.CHERCHE_MORCEAU
import work.igor.voiture.ecrans.parler.CompteRebours
import work.igor.voiture.ecrans.parler.CourbeVoix
import work.igor.voiture.ecrans.parler.DisqueMusique
import work.igor.voiture.ecrans.parler.ECOUTE_MORCEAU
import work.igor.voiture.ecrans.parler.EXTRAIT_MS
import work.igor.voiture.ecrans.parler.Egaliseur
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot

/** What the bottom panel (croquis 50, A) shows. */
sealed interface AskState {
    /** Listening; the words heard so far. [essai] : ce que le petit modèle entend, en mode essai (croquis 83). */
    data class Listening(val partial: String, val essai: String? = null) : AskState
    /** Igor écoute un morceau (croquis 83, 1) : le disque tourne ; [cherche] : l'extrait est parti. */
    data class Musique(val cherche: Boolean = false) : AskState
    /** No microphone (refused, or none): the question is typed. */
    data class Typing(val text: String) : AskState
    data class Thinking(val question: String) : AskState
    /** [deezer] : le numéro du morceau reconnu chez Deezer (revalidé) : le bouton « Ouvrir dans Deezer ». */
    /** [degrade] : répondu en mode dégradé (Mistral depuis l'appareil, le site injoignable) ; un petit signe le dit. */
    data class Answered(
        val question: String, val answer: String, val done: List<String>, val deezer: String? = null, val degrade: Boolean = false,
        /** « local » / « en_ligne » : qui a répondu, quand le cœur le dit (lot 2) ; montré discrètement sous la réponse. */
        val modele: String? = null,
        /** Les pièces d'Igor sous la réponse dite (coeur/pieces/) ; la voix ne dit que la phrase. */
        val composition: work.igor.commun.coeur.Composition? = null,
    ) : AskState
    data class Failed(val question: String?, val reason: String) : AskState
}

private val base = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

/** Le diamètre de l'œil du volet (celui que la fin ferme et descend). */
internal val OEIL = 44.dp

/**
 * [voice]: the microphone's level, for the pupil of the slit while Igor listens (croquis 74, 2.1). [pop]: the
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
    /** Le bouton clavier : écrire la question au lieu de la dire (l'écoute s'arrête). */
    onKeyboard: () -> Unit = {},
    /** Le bouton clavier est montré (pas sur l'autoradio : la voix seulement). */
    clavier: Boolean = true,
    /** Le seuil d'une voix (0 à 1, [Micro.seuil]) : le cercle pointillé autour de la fente. */
    seuil: Float = Micro.seuil(autoradio = false),
    /** « Supprimer les animations » d'Android : la paupière s'ouvre d'un coup. */
    reduit: Boolean = false,
    /** La fin du volet se joue ([FinVolet]) : l'œil n'est plus dessiné ici (c'est la fin qui le ferme et le descend). */
    fin: Boolean = false,
    /** Le centre de l'œil (pixels, dans la fenêtre) : d'où part la fin. */
    onOeil: (Offset) -> Unit = {},
    /** « Ouvrir dans Deezer » touché, avec le numéro du morceau ([AskState.Answered.deezer]). */
    onDeezer: (String) -> Unit = {},
    pieces: work.igor.telephone.coeur.pieces.ActionsPieces = work.igor.telephone.coeur.pieces.ActionsPieces(),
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
            Box(
                Modifier.offset(x = (-6).dp).size(56.dp).graphicsLayer { scaleX = eyeScale.value; scaleY = eyeScale.value }
                    .onGloballyPositioned { c -> val p = c.positionInRoot(); onOeil(Offset(p.x + c.size.width / 2f, p.y + c.size.height / 2f)) },
                contentAlignment = Alignment.Center,
            ) {
                when {
                    fin -> {}
                    // Croquis 83, 1 : l'œil d'avant pendant l'écoute (la courbe de la voix est à côté) ; pour un
                    // morceau, la pupille devient le disque qui tourne, et il reste arrêté sur le morceau trouvé.
                    state is AskState.Musique -> DisqueMusique(OEIL, tourne = !reduit)
                    state is AskState.Answered && state.deezer != null -> DisqueMusique(OEIL, tourne = false, modifier = Modifier.clickableNoRipple(onListen))
                    else -> Eye(OEIL, if (state is AskState.Thinking) Modifier else Modifier.clickableNoRipple(onListen))
                }
                // The end of the sentence heard: Igor thinks, a ring turns around his eye.
                if ((state is AskState.Thinking || (state is AskState.Musique && state.cherche)) && !fin) ThinkingRing(56.dp)
                // Les 10 s d'écoute du morceau : un arc clair fait le tour.
                if (state is AskState.Musique && !state.cherche && !fin) CompteRebours(56.dp, EXTRAIT_MS, Unit, epaisseur = 2.5f)
            }
            Spacer(Modifier.width(14.dp))
            // À côté de l'œil (croquis 83, 1) : la courbe suit la voix ; pour un morceau, elle se casse en barres rouges.
            when {
                fin -> {}
                state is AskState.Listening -> CourbeVoix(voice.level, 120.dp, 34.dp)
                state is AskState.Musique -> Egaliseur(if (state.cherche) 0f else voice.level, voice.tick, 120.dp, 34.dp)
            }
            Spacer(Modifier.weight(1f))
            // À côté de l'œil : écrire plutôt que parler (pas pendant qu'Igor réfléchit, ni quand on écrit déjà).
            if (clavier && state !is AskState.Thinking && state !is AskState.Typing && state !is AskState.Musique) Box(
                Modifier.size(48.dp).clip(CircleShape).background(IgorColors.carte)
                    .semantics { contentDescription = "Écrire au clavier" }.clickable(role = Role.Button, onClick = onKeyboard),
                contentAlignment = Alignment.Center,
            ) { KeyboardGlyph(IgorColors.pale) }
        }
        Spacer(Modifier.height(12.dp))
        when (state) {
            is AskState.Listening -> {
                Text(state.partial.ifBlank { "Je vous écoute. Touchez l'œil quand vous avez fini." }, style = base.copy(fontSize = 18.sp, color = if (state.partial.isBlank()) IgorColors.pale else IgorColors.texte))
                // Le mode essai de « Musique entendue » : ce que le petit modèle entend, sans rien lancer.
                state.essai?.let { Text("essai · $it", style = base.copy(color = IgorColors.cyan, fontSize = 13.sp), modifier = Modifier.padding(top = 6.dp)) }
            }
            is AskState.Musique -> Text(if (state.cherche) CHERCHE_MORCEAU else ECOUTE_MORCEAU, style = base.copy(fontSize = 18.sp))
            is AskState.Typing -> Row(
                Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(IgorColors.carte).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Le champ prend la main et ouvre le clavier ; le volet monte au-dessus (imePadding, fenêtre en adjustResize).
                val focus = remember { FocusRequester() }
                val keyboard = LocalSoftwareKeyboardController.current
                LaunchedEffect(Unit) { if (!still) { focus.requestFocus(); keyboard?.show() } }
                BasicTextField(
                    value = state.text, onValueChange = onTyped, singleLine = true,
                    textStyle = base.copy(fontSize = 17.sp), cursorBrush = SolidColor(IgorColors.texte),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, capitalization = KeyboardCapitalization.Sentences),
                    keyboardActions = KeyboardActions(onSend = { onSend() }),
                    decorationBox = { inner -> if (state.text.isEmpty()) Text("Demander à Igor…", style = base.copy(color = IgorColors.sourd, fontSize = 17.sp)); inner() },
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
                val ready = state.text.isNotBlank()
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(if (ready) IgorColors.texte else IgorColors.carte2)
                        .semantics { contentDescription = "Envoyer" }.clickable(enabled = ready, role = Role.Button, onClick = onSend),
                    contentAlignment = Alignment.Center,
                ) { SendGlyph(if (ready) IgorColors.fond else IgorColors.sourd) }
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
                    Text(LireAVoixHaute.affiche(state.answer), style = base.copy(color = IgorColors.pale, fontSize = 16.sp, lineHeight = 22.sp))
                    if (state.degrade) Text(MODE_DEGRADE, style = base.copy(color = IgorColors.sourd, fontSize = 12.sp), modifier = Modifier.padding(top = 6.dp))
                    else work.igor.commun.Talk.libelleModele(state.modele)?.let { Text(it, style = base.copy(color = IgorColors.sourd, fontSize = 12.sp), modifier = Modifier.padding(top = 6.dp)) }
                    if (state.done.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.done.forEach { Chip(it) }
                        }
                    }
                    state.deezer?.let { n ->
                        Spacer(Modifier.height(16.dp))
                        BoutonDeezer { onDeezer(n) }
                    }
                    state.composition?.let { work.igor.telephone.coeur.pieces.CompositionIgor(it, actif = true, actions = pieces, modifier = Modifier.padding(top = 12.dp)) }
                }
            }
            is AskState.Failed -> {
                state.question?.let { Text(it, style = base.copy(fontSize = 18.sp)); Spacer(Modifier.height(8.dp)) }
                Text(LireAVoixHaute.affiche(state.reason), style = base.copy(color = IgorColors.ambre, fontSize = 16.sp))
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

/** « Ouvrir dans Deezer » : le texte seul, aux couleurs d'Igor (ni le logo ni les couleurs de Deezer). */
@Composable
private fun BoutonDeezer(onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(IgorColors.carte)
            .clickable(role = Role.Button, onClickLabel = MusiqueParIgor.OUVRIR_DEEZER, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(MusiqueParIgor.OUVRIR_DEEZER, style = base.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium))
    }
}

/** Un clavier, dessiné : le cadre, deux rangées de touches, la barre d'espace. */
@Composable
private fun KeyboardGlyph(tint: Color) {
    Canvas(Modifier.size(width = 24.dp, height = 18.dp)) {
        val u = size.width / 24f
        drawRoundRect(tint, cornerRadius = CornerRadius(3 * u), style = Stroke(1.6f * u))
        for (row in 0..1) for (k in 0..4) drawCircle(tint, radius = 1.1f * u, center = Offset((4.5f + k * 3.75f) * u, (5f + row * 3.5f) * u))
        drawLine(tint, Offset(7.5f * u, 13.5f * u), Offset(16.5f * u, 13.5f * u), strokeWidth = 1.6f * u, cap = StrokeCap.Round)
    }
}

/** Envoyer : une flèche vers le haut. */
@Composable
private fun SendGlyph(tint: Color) {
    Canvas(Modifier.size(18.dp)) {
        val w = size.width
        val stroke = Stroke(w * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(tint, Offset(w / 2, w * 0.85f), Offset(w / 2, w * 0.18f), strokeWidth = stroke.width, cap = StrokeCap.Round)
        drawPath(Path().apply { moveTo(w * 0.2f, w * 0.45f); lineTo(w / 2, w * 0.15f); lineTo(w * 0.8f, w * 0.45f) }, tint, style = stroke)
    }
}

private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.clickable(interactionSource = null, indication = null, onClick = onClick)
