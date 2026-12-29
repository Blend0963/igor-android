package work.igor.telephone.page205

import work.igor.theme.clavier.auDessusDuClavier
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.delay
import work.igor.commun.Talk
import work.igor.commun.VoiceLevel
import work.igor.commun.coeur.LireAVoixHaute
import work.igor.commun.ecran.MesuresCroquis
import work.igor.commun.reseau.epaisseur
import work.igor.commun.theme.TextesVolet
import work.igor.commun.theme.VerreAssistant
import work.igor.telephone.AskState
import work.igor.telephone.BoutonDeezer
import work.igor.telephone.Eye
import work.igor.telephone.IgorColors
import work.igor.telephone.MODE_DEGRADE
import work.igor.telephone.PuceFaite
import work.igor.telephone.ThinkingRing
import work.igor.telephone.coeur.pieces.ActionsPieces
import work.igor.telephone.coeur.pieces.CompositionIgor
import work.igor.theme.AppuiIgor
import work.igor.voiture.ecrans.parler.CHERCHE_MORCEAU
import work.igor.voiture.ecrans.parler.CompteRebours
import work.igor.voiture.ecrans.parler.CourbeVoix
import work.igor.voiture.ecrans.parler.DisqueMusique
import work.igor.voiture.ecrans.parler.ECOUTE_MORCEAU
import work.igor.voiture.ecrans.parler.EXTRAIT_MS

/*
 * Le volet d'Igor au téléphone (croquis 205) : une carte de verre posée au-dessus de la page, à la place de la barre. L'œil et ce qui
 * est dit à côté, la réponse dessous, les boutons en bas. Les états et les animations sont ceux d'avant ([AskPanel], gardé par
 * l'autoradio) : l'œil qui respire et s'ouvre avec la voix, l'onde, l'anneau de la réflexion, le disque d'un morceau, la réponse qui
 * monte. Le verre reste au moins aussi plein que l'assistant l'exige, pour se lire sur une page blanche.
 */

/** La carte, dans la fenêtre du volet : sa largeur, sa marge du bas et son arrondi (points de l'écran). */
class PlaceVolet(val largeur: Float, val bas: Float, val rayon: Float) {
    companion object {
        /** [ecran], [hauteur] : l'écran entier (dp) ; [barre] : la barre de geste d'Android. */
        fun de(ecran: Float, barre: Float): PlaceVolet {
            val u = MesuresCroquis.unite(ecran)
            return PlaceVolet(if (MesuresCroquis.deplie(ecran)) minOf(760 * u, ecran - 44 * u) else ecran - 44 * u, maxOf(26 * u, barre + 4), 48 * u)
        }
    }
}

@Composable
internal fun VoletIgor(
    state: AskState, onTyped: (String) -> Unit, onSend: () -> Unit, onListen: () -> Unit, voice: VoiceLevel, reduit: Boolean, fin: Boolean, onOeil: (Offset) -> Unit,
    onKeyboard: () -> Unit, onFermer: () -> Unit, onDiscussion: (() -> Unit)?, onDeezer: (String) -> Unit, pieces: ActionsPieces, verre: () -> Float, monte: () -> Float,
) {
    val fige = LocalInspectionMode.current
    val rayon = 48.u; val forme = RoundedCornerShape(rayon)
    Column(
        Modifier.fillMaxWidth().clip(forme).drawBehind {
            val o = VerreAssistant.opacite(verre())
            drawRect(Brush.verticalGradient(listOf(Color(52, 52, 52).copy(alpha = o), Color(26, 26, 26).copy(alpha = maxOf(o, .86f)))))
        }.border(1.dp, Color.White.copy(alpha = .1f), forme).graphicsLayer { translationY = monte() * density }.auDessusDuClavier().padding(34.u),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(30.u)) {
            Oeil(state, voice, reduit || fige, fin, onListen, onOeil)
            Column(Modifier.weight(1f)) { ACote(state, onTyped, onSend, reduit) }
        }
        when (state) {
            is AskState.Listening -> {
                CourbeVoixPleine(voice.level, reduit)
                state.essai?.let { Text("essai · $it", style = mots(21, Color(TextesVolet.CYAN))) }
            }
            is AskState.Answered -> Reponse(state, fige, onDeezer, pieces)
            is AskState.Failed -> Text(LireAVoixHaute.affiche(state.reason), style = mots(28, Color(TextesVolet.AMBRE), ligne = 1.35f), modifier = Modifier.padding(top = 18.u))
            else -> {}
        }
        Pilules(Modifier.padding(top = 28.u)) {
            if (state is AskState.Listening || state is AskState.Answered || state is AskState.Failed) Pilule("Clavier", Modifier.semantics { contentDescription = "Écrire au clavier" }, onClick = onKeyboard)
            if (state is AskState.Typing) Pilule("Envoyer", ton = TonPilule.FORT, actif = state.text.isNotBlank(), onClick = onSend)
            Pilule("Fermer", onClick = onFermer)
            // La conversation entière (le fil, les pièces jointes) : un mot discret, au bout.
            if (onDiscussion != null && state !is AskState.Musique) Box(Modifier.heightIn(min = 72.u).clickable(role = Role.Button, onClick = onDiscussion).padding(horizontal = 14.u), contentAlignment = Alignment.Center) {
                Text("Discussion ›", style = mots(23, Color(TextesVolet.PALE)))
            }
        }
    }
}

/** L'œil : il écoute, il réfléchit, ou il devient le disque d'un morceau. Touché, il écoute ou envoie ce qui est dit. */
@Composable
private fun Oeil(state: AskState, voice: VoiceLevel, calme: Boolean, fin: Boolean, onListen: () -> Unit, onOeil: (Offset) -> Unit) {
    val fige = LocalInspectionMode.current
    val pose = remember { Animatable(if (fige) 1f else .2f) }
    LaunchedEffect(Unit) { if (pose.value < 1f) { delay(90); pose.animateTo(1f, spring(dampingRatio = .45f, stiffness = Spring.StiffnessMediumLow)) } }
    val respire = if (state is AskState.Listening && !calme) {
        val s by rememberInfiniteTransition(label = "écoute").animateFloat(1f, 1.147f, infiniteRepeatable(tween(750), RepeatMode.Reverse), label = "souffle"); s
    } else 1f
    val d = 66.u; val place = 90.u; val trait = 5.25.u
    val touche = Modifier.clickable(interactionSource = null, indication = AppuiIgor.MuetSansDessin, role = Role.Button, onClickLabel = "Parler à Igor", onClick = onListen)
    Box(
        Modifier.size(d).wrapContentSize(unbounded = true).size(place).graphicsLayer { scaleX = pose.value * respire; scaleY = pose.value * respire }
            .onGloballyPositioned { c -> val p = c.positionInRoot(); onOeil(Offset(p.x + c.size.width / 2f, p.y + c.size.height / 2f)) },
        contentAlignment = Alignment.Center,
    ) {
        val rouge = Color(0xFFFF4D57)
        when {
            fin -> {}
            state is AskState.Musique -> DisqueMusique(d, tourne = !calme)
            state is AskState.Answered && state.deezer != null -> DisqueMusique(d, tourne = false, modifier = touche)
            state is AskState.Listening -> Eye(d, touche, trait = trait, pupille = 24.u + 14.u * voice.level.coerceIn(0f, 1f), couleur = rouge)
            else -> Eye(d, if (state is AskState.Thinking) Modifier else touche, trait = trait, pupille = 24.u, couleur = rouge)
        }
        if ((state is AskState.Thinking || (state is AskState.Musique && state.cherche)) && !fin) ThinkingRing(place)
        if (state is AskState.Musique && !state.cherche && !fin) CompteRebours(place, EXTRAIT_MS, Unit, epaisseur = 2.5f)
    }
}

/** À côté de l'œil : ce qu'Igor fait, et ce qui a été dit. */
@Composable
private fun ACote(state: AskState, onTyped: (String) -> Unit, onSend: () -> Unit, reduit: Boolean) {
    val pale = Color(TextesVolet.PALE); val dit = mots(38, Tons.clair, FontWeight.Light, ligne = 1.25f)
    when (state) {
        is AskState.Listening -> {
            Text("Je vous écoute", style = mots(24, pale), maxLines = 1)
            if (state.partial.isBlank()) Text("Touchez l'œil quand vous avez fini.", style = mots(24, pale), modifier = Modifier.heightIn(min = 48.u).padding(top = 6.u))
            else MotsDits(state.partial, dit)
        }
        is AskState.Musique -> { Text(if (state.cherche) CHERCHE_MORCEAU else ECOUTE_MORCEAU, style = mots(28, Tons.clair, ligne = 1.3f)) }
        is AskState.Typing -> {
            val foyer = remember { FocusRequester() }; val clavier = LocalSoftwareKeyboardController.current; val fige = LocalInspectionMode.current
            LaunchedEffect(Unit) { if (!fige) { foyer.requestFocus(); clavier?.show() } }
            BasicTextField(
                state.text, onTyped, singleLine = false, maxLines = 4, textStyle = mots(32, Tons.clair, FontWeight.Light, ligne = 1.25f), cursorBrush = SolidColor(Tons.rouge),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, capitalization = KeyboardCapitalization.Sentences), keyboardActions = KeyboardActions(onSend = { onSend() }),
                decorationBox = { champ -> if (state.text.isEmpty()) Text("Demander à Igor…", style = mots(32, pale, FontWeight.Light)); champ() }, modifier = Modifier.fillMaxWidth().focusRequester(foyer),
            )
        }
        is AskState.Thinking -> { Text("Je réfléchis…", style = mots(24, pale)); Text(state.question, style = dit, maxLines = 4, overflow = TextOverflow.Ellipsis) }
        is AskState.Answered -> Text(state.question, style = dit, maxLines = 4, overflow = TextOverflow.Ellipsis)
        is AskState.Failed -> state.question?.let { Text(it, style = dit, maxLines = 4, overflow = TextOverflow.Ellipsis) }
    }
}

/** Les mots de la dictée : d'une longue phrase, ses trois dernières lignes ; le trait rouge au bout du dernier mot. */
@Composable
private fun MotsDits(texte: String, style: TextStyle) {
    var pose by remember { mutableStateOf<TextLayoutResult?>(null) }
    val ligne = with(LocalDensity.current) { style.lineHeight.toDp() }
    Box(Modifier.fillMaxWidth().heightIn(max = ligne * 3).clipToBounds()) {
        Text(texte, style = style, onTextLayout = { pose = it }, modifier = Modifier.fillMaxWidth()
            .layout { m, c -> val p = m.measure(c.copy(minHeight = 0, maxHeight = Constraints.Infinity)); val h = minOf(p.height, c.maxHeight); layout(p.width, h) { p.place(0, h - p.height) } }
            .drawWithContent {
                drawContent()
                val p = pose?.takeIf { it.layoutInput.text.length <= texte.length } ?: return@drawWithContent
                val c = p.getCursorRect(p.layoutInput.text.length); val x = (c.left + 4.dp.toPx()).coerceAtMost(size.width - 2.dp.toPx())
                drawRect(IgorColors.rouge, Offset(x, c.center.y - 11.dp.toPx()), Size(2.dp.toPx(), 22.dp.toPx()))
            })
    }
}

/** L'onde de la voix, sur toute la largeur : son niveau réel, une ligne fine au silence. */
@Composable
private fun CourbeVoixPleine(niveau: Float, reduit: Boolean) = BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 18.u).height(56.u), contentAlignment = Alignment.Center) {
    CourbeVoix(niveau, maxWidth, 56.u, figee = reduit)
}

@Composable
private fun Reponse(state: AskState.Answered, fige: Boolean, onDeezer: (String) -> Unit, pieces: ActionsPieces) {
    val montre = remember(state) { Animatable(if (fige) 1f else 0f) }
    LaunchedEffect(state) { montre.animateTo(1f, tween(260)) }
    // Une longue réponse défile dans la carte : les boutons restent là.
    Column(Modifier.padding(top = 18.u).heightIn(max = LocalForme.current.hauteur * .5f).verticalScroll(rememberScrollState()).graphicsLayer { alpha = montre.value; translationY = (1f - montre.value) * 6.dp.toPx() }) {
        Text(LireAVoixHaute.affiche(state.answer), style = mots(30, Tons.doux, ligne = 1.35f))
        val signe = if (state.degrade) MODE_DEGRADE else Talk.libelleModele(state.modele)
        signe?.let { Text(it, style = mots(20, Color(TextesVolet.SOURD)), modifier = Modifier.padding(top = 10.u)) }
        if (state.done.isNotEmpty()) Row(Modifier.padding(top = 22.u)) { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { state.done.forEach { PuceFaite(it) } } }
        state.deezer?.let { n -> Spacer(Modifier.height(22.u)); BoutonDeezer { onDeezer(n) } }
        state.composition?.let { CompositionIgor(it, actif = true, actions = pieces, modifier = Modifier.padding(top = 18.u)) }
    }
}
