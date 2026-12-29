package work.igor.telephone

import work.igor.theme.clavier.auDessusDuClavier
import work.igor.telephone.coeur.plein
import work.igor.theme.creux
import work.igor.theme.verre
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.border
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.runtime.getValue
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
internal val OEIL = 58.dp

/** L'arrondi du haut du volet, celui aussi du flou de sa fenêtre ([VerreFenetre]). */
internal val ARRONDI_VOLET = 30.dp

/** La teinte du volet quand le flou est posé à [part]. */
internal fun teinteVolet(part: Float): Color = Color(work.igor.commun.theme.VerreAssistant.TEINTE).copy(alpha = work.igor.commun.theme.VerreAssistant.opacite(part))

// L'écriture posée à même le verre : lisible même sur une page blanche.
private val PALE_VOLET = Color(work.igor.commun.theme.TextesVolet.PALE)
private val SOURD_VOLET = Color(work.igor.commun.theme.TextesVolet.SOURD)
private val AMBRE_VOLET = Color(work.igor.commun.theme.TextesVolet.AMBRE)
private val CYAN_VOLET = Color(work.igor.commun.theme.TextesVolet.CYAN)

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
    /** « Annuler » pendant l'écoute (croquis 172) : le volet se retire ; sans cette action, le bouton n'est pas montré. */
    onAnnuler: (() -> Unit)? = null,
    /** Le verre fumé (croquis 183) : 1 quand ce qui est derrière le volet est flouté, 0 quand il ne l'est pas (presque plein). */
    verre: () -> Float = { 0f },
    /** De combien le contenu est encore sous sa place (dp), le verre étant déjà posé. */
    monte: () -> Float = { 0f },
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
        // Croquis 183 : une seule teinte de verre fumé, quel que soit ce qu'il y a derrière ; un liseré clair qui suit l'arrondi du haut.
        Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = ARRONDI_VOLET, topEnd = ARRONDI_VOLET)).drawBehind {
            drawRect(teinteVolet(verre()))
            val r = ARRONDI_VOLET.toPx()
            drawRoundRect(
                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f), Color.Transparent), endY = r * 1.2f),
                size = androidx.compose.ui.geometry.Size(size.width, size.height + 2 * r), cornerRadius = CornerRadius(r), style = Stroke(2.dp.toPx()),
            )
        }
            .graphicsLayer { translationY = monte() * density }
            .margeBas().auDessusDuClavier().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 18.dp),
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).width(38.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.18f)))
        Spacer(Modifier.height(14.dp))
        // L'œil respire pendant que le téléphone écoute (son micro est ouvert) ; rien ne bouge si les animations sont supprimées.
        val respire = if (state is AskState.Listening && !reduit && !still) {
            val souffle by rememberInfiniteTransition(label = "écoute").animateFloat(1f, 1.09f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "souffle")
            souffle
        } else 1f
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Touching the eye: listens (after typing, or a failure), or sends what was said.
            Box(
                Modifier.offset(x = (-6).dp).size(70.dp).graphicsLayer { scaleX = eyeScale.value * respire; scaleY = eyeScale.value * respire }
                    .onGloballyPositioned { c -> val p = c.positionInRoot(); onOeil(Offset(p.x + c.size.width / 2f, p.y + c.size.height / 2f)) },
                contentAlignment = Alignment.Center,
            ) {
                when {
                    fin -> {}
                    // Croquis 83, 1 : l'œil d'avant pendant l'écoute (la courbe de la voix est à côté) ; pour un
                    // morceau, la pupille devient le disque qui tourne, et il reste arrêté sur le morceau trouvé.
                    state is AskState.Musique -> DisqueMusique(OEIL, tourne = !reduit)
                    state is AskState.Answered && state.deezer != null -> DisqueMusique(OEIL, tourne = false, modifier = Modifier.clickableNoRipple(onListen))
                    // En écoute : l'œil du croquis (anneau de 3,5, grande pupille, rouge clair) ; la pupille s'ouvre un peu avec la voix.
                    state is AskState.Listening -> Eye(OEIL, Modifier.clickableNoRipple(onListen), trait = 3.5.dp, pupille = 30.dp + 6.dp * voice.level.coerceIn(0f, 1f), couleur = Color(0xFFFF5A63))
                    else -> Eye(OEIL, if (state is AskState.Thinking) Modifier else Modifier.clickableNoRipple(onListen), trait = 3.5.dp, pupille = 20.dp)
                }
                // The end of the sentence heard: Igor thinks, a ring turns around his eye.
                if ((state is AskState.Thinking || (state is AskState.Musique && state.cherche)) && !fin) ThinkingRing(70.dp)
                // Les 10 s d'écoute du morceau : un arc clair fait le tour.
                if (state is AskState.Musique && !state.cherche && !fin) CompteRebours(70.dp, EXTRAIT_MS, Unit, epaisseur = 2.5f)
            }
            Spacer(Modifier.width(4.dp))
            // À côté de l'œil : en écoute, ce qu'Igor fait et le geste attendu ; pour un morceau, les barres rouges
            // (croquis 83, 1).
            when {
                fin -> {}
                state is AskState.Listening -> Column {
                    Text("Je vous écoute", style = base.copy(fontSize = 19.sp, fontWeight = FontWeight.Medium))
                    Text("Touchez l'œil quand vous avez fini.", style = base.copy(fontSize = 13.5.sp, color = PALE_VOLET))
                }
                state is AskState.Musique -> Egaliseur(if (state.cherche) 0f else voice.level, voice.tick, 120.dp, 34.dp)
            }
            Spacer(Modifier.weight(1f))
            // À côté de l'œil : écrire plutôt que parler (pas pendant qu'Igor réfléchit, ni quand on écrit déjà).
            // En écoute, « Clavier » est un bouton du bas (croquis 172).
            if (clavier && state !is AskState.Thinking && state !is AskState.Typing && state !is AskState.Musique && state !is AskState.Listening) Box(
                Modifier.size(48.dp).verre(24.dp)
                    .semantics { contentDescription = "Écrire au clavier" }.clickable(role = Role.Button, onClick = onKeyboard),
                contentAlignment = Alignment.Center,
            ) { KeyboardGlyph(IgorColors.pale) }
        }
        Spacer(Modifier.height(if (state is AskState.Listening) 14.dp else 12.dp))
        when (state) {
            is AskState.Listening -> {
                OndeEtMots(voice.level, state.partial, reduit)
                // Le mode essai de « Musique entendue » : ce que le petit modèle entend, sans rien lancer.
                state.essai?.let { Text("essai · $it", style = base.copy(color = CYAN_VOLET, fontSize = 13.sp), modifier = Modifier.padding(bottom = 8.dp)) }
                if (clavier || onAnnuler != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (clavier) work.igor.telephone.coeur.Bouton("Clavier", onKeyboard, Modifier.weight(1f).semantics { contentDescription = "Écrire au clavier" }, picto = "apps")
                    if (onAnnuler != null) work.igor.telephone.coeur.Bouton("Annuler", onAnnuler, Modifier.weight(1f))
                }
            }
            is AskState.Musique -> Text(if (state.cherche) CHERCHE_MORCEAU else ECOUTE_MORCEAU, style = base.copy(fontSize = 18.sp))
            is AskState.Typing -> Row(
                Modifier.fillMaxWidth().height(48.dp).creux(24.dp).padding(start = 16.dp, end = 4.dp),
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
                    Modifier.size(40.dp).then(if (ready) Modifier.plein(20.dp) else Modifier.verre(20.dp))
                        .semantics { contentDescription = "Envoyer" }.clickable(enabled = ready, role = Role.Button, onClick = onSend),
                    contentAlignment = Alignment.Center,
                ) { SendGlyph(if (ready) work.igor.theme.Teintes.encre else IgorColors.sourd) }
            }
            is AskState.Thinking -> {
                Text(state.question, style = base.copy(fontSize = 18.sp))
                Text("Je réfléchis…", style = base.copy(color = PALE_VOLET, fontSize = 14.sp), modifier = Modifier.padding(top = 6.dp))
            }
            is AskState.Answered -> {
                Text(state.question, style = base.copy(fontSize = 18.sp))
                Spacer(Modifier.height(8.dp))
                // The answer rises, fading in.
                val shown = remember(state) { Animatable(if (still) 1f else 0f) }
                LaunchedEffect(state) { shown.animateTo(1f, tween(260)) }
                Column(Modifier.graphicsLayer { alpha = shown.value; translationY = (1f - shown.value) * 6.dp.toPx() }) {
                    Text(LireAVoixHaute.affiche(state.answer), style = base.copy(color = PALE_VOLET, fontSize = 16.sp, lineHeight = 22.sp))
                    if (state.degrade) Text(MODE_DEGRADE, style = base.copy(color = SOURD_VOLET, fontSize = 12.sp), modifier = Modifier.padding(top = 6.dp))
                    else work.igor.commun.Talk.libelleModele(state.modele)?.let { Text(it, style = base.copy(color = SOURD_VOLET, fontSize = 12.sp), modifier = Modifier.padding(top = 6.dp)) }
                    if (state.done.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.done.forEach { PuceFaite(it) }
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
                Text(LireAVoixHaute.affiche(state.reason), style = base.copy(color = AMBRE_VOLET, fontSize = 16.sp))
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/**
 * Ce que le micro du téléphone entend : l'onde de la voix sur toute la largeur (son niveau réel, une ligne fine au
 * silence), et les mots dessous dès que la dictée en direct les rend. La place est la même du début à la fin : l'onde
 * remonte quand le premier mot arrive, le volet ne change pas de hauteur ; d'une longue phrase, on voit les deux dernières
 * lignes. Le trait rouge est au bout des mots déjà écrits, jamais seul. (« Un œil, pas une onde » ne vaut que pour le mur,
 * qui n'a pas de micro.)
 */
@Composable
private fun OndeEtMots(niveau: Float, mots: String, reduit: Boolean) {
    val style = base.copy(fontSize = 24.sp, lineHeight = 31.sp, fontWeight = FontWeight.Light)
    val texte = with(androidx.compose.ui.platform.LocalDensity.current) { 62.sp.toDp() }
    val part = work.igor.theme.partGlissante(if (mots.isBlank()) 0f else 1f).value
    val basse = 36.dp
    val tout = basse + 8.dp + texte
    Box(Modifier.fillMaxWidth().padding(bottom = 10.dp).height(tout)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(androidx.compose.ui.unit.lerp(tout, basse, part)), contentAlignment = Alignment.Center) {
            CourbeVoix(niveau, maxWidth, androidx.compose.ui.unit.lerp(52.dp, basse, part), figee = reduit)
        }
        if (mots.isNotBlank()) {
            var pose by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(texte).clipToBounds().graphicsLayer { alpha = part }) {
                Text(mots, style = style, onTextLayout = { pose = it }, modifier = Modifier.fillMaxWidth()
                    // Une longue phrase : on en voit la fin.
                    .layout { m, c -> val p = m.measure(c.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)); layout(p.width, c.maxHeight) { p.place(0, minOf(0, c.maxHeight - p.height)) } }
                    .drawWithContent {
                        drawContent()
                        val p = pose?.takeIf { it.layoutInput.text.length <= mots.length } ?: return@drawWithContent
                        val c = p.getCursorRect(p.layoutInput.text.length)
                        val x = (c.left + 4.dp.toPx()).coerceAtMost(size.width - 2.dp.toPx())
                        drawRect(IgorColors.rouge, Offset(x, c.center.y - 11.dp.toPx()), androidx.compose.ui.geometry.Size(2.dp.toPx(), 22.dp.toPx()))
                    })
            }
        }
    }
}

@Composable
internal fun PuceFaite(label: String) {
    Row(Modifier.clip(RoundedCornerShape(17.dp)).background(IgorColors.texte).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(IgorColors.ambre))
        Spacer(Modifier.width(7.dp))
        Text(label, style = base.copy(color = work.igor.telephone.coeur.encreSurClair, fontSize = 13.5.sp, fontWeight = FontWeight.Medium))
    }
}

/** « Ouvrir dans Deezer » : le texte seul, aux couleurs d'Igor (ni le logo ni les couleurs de Deezer). */
@Composable
internal fun BoutonDeezer(onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(52.dp).verre(26.dp)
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

private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.clickable(interactionSource = null, indication = work.igor.theme.AppuiIgor.MuetSansDessin, onClick = onClick)
