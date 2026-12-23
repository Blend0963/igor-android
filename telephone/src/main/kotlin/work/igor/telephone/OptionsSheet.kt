package work.igor.telephone

import work.igor.telephone.coeur.ombre
import work.igor.theme.creux
import work.igor.theme.verre
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.EntityState
import work.igor.commun.Hs
import work.igor.commun.Layout
import work.igor.commun.LigneSource
import work.igor.commun.Option
import work.igor.commun.Outcome
import work.igor.commun.RecentColors
import work.igor.commun.ServiceCall
import work.igor.commun.SourcesAffichees
import work.igor.commun.TileSpec
import work.igor.commun.kelvinColor
import work.igor.commun.lightColor
import work.igor.commun.optionsFor
import work.igor.commun.summary
import work.igor.commun.tileLook
import work.igor.commun.tileColour
import work.igor.commun.wheelHs
import work.igor.commun.wheelPoint
import work.igor.commun.whiteWords
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val style = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

/**
 * The long press (croquis 51, then 53): the thing's name and state, its
 * switch and its big bar, then one line per setting with its value now;
 * a line opens its own page, sliding in from the right (« ‹ Salon » goes
 * back). Short choices stay on the main page; a player's sources kept on its
 * tile are big buttons there. A slider sends once, when let go.
 *
 * [page]: the page open at first (a capture); [recent]: the last colours
 * (a capture; otherwise those kept on the phone). [onSources]: saves a
 * player's shown sources on its tiles, on the site (« Sources affichées › ») ;
 * without it, the line is not offered. [others]: the other states the device
 * reads (a vacuum's cleaning mode).
 */
@Composable
fun OptionsPanel(
    spec: TileSpec?,
    state: EntityState,
    page: String? = null,
    recent: List<Hs>? = null,
    onSources: (suspend (List<String>) -> Outcome)? = null,
    others: (String) -> EntityState? = { null },
    /** La tablette (croquis 172, planche B) : la feuille en carte de verre à droite des tuiles (voir [OptionsACote]). */
    aCote: Boolean = false,
    onCall: (ServiceCall) -> Unit,
) {
    // The tile's sources as just set here, shown at once (the board is read again behind).
    var setHere by remember(state.entityId, spec) { mutableStateOf<Map<String, String>?>(null) }
    val shown = setHere?.let { s -> spec?.copy(sources = s) } ?: spec
    val options = optionsFor(state, shown, others)
    val lines = remember(state, shown) { SourcesAffichees.lignes(state, shown) }
    val offersSources = onSources != null && spec != null && lines.isNotEmpty()
    val look = tileLook(shown ?: TileSpec(state.entityId, null, null), state)
    val name = spec?.name ?: state.name
    var open by remember(state.entityId) { mutableStateOf(page) }
    val opened: Any? = if (open == SOURCES_PAGE && offersSources) SOURCES_PAGE else options.firstOrNull { it.label == open }
    if (opened == null && open != null) open = null

    val scope = rememberCoroutineScope()
    var sending by remember(state.entityId) { mutableStateOf(false) }
    var sourcesWord by remember(state.entityId) { mutableStateOf<String?>(null) }
    val toggle: (String) -> Unit = toggle@{ source ->
        if (sending || onSources == null) return@toggle
        val next = SourcesAffichees.bascule(lines, source) ?: run { sourcesWord = SourcesAffichees.refus(lines, source); return@toggle }
        val before = setHere
        setHere = SourcesAffichees.tuile(next)
        sourcesWord = null
        sending = true
        scope.launch {
            val r = onSources(SourcesAffichees.visibles(next))
            sending = false
            if (r is Outcome.Failed) { setHere = before; sourcesWord = r.reason }
        }
    }

    val context = LocalContext.current
    val still = LocalInspectionMode.current
    var colours by remember { mutableStateOf(recent ?: if (still) emptyList() else Store(context).recentColors) }
    val chosen: (Hs) -> Unit = { hs ->
        colours = RecentColors.add(colours, hs)
        if (recent == null && !still) Store(context).recentColors = colours
    }

    if (open != null && LocalOnBackPressedDispatcherOwner.current != null) BackHandler { open = null }

    Column(
        if (aCote) Modifier.width(work.igor.commun.TableauTablette.FEUILLE.dp).ombre(Color.Black, 30.dp, 60.dp, (-20).dp, 26.dp).clip(RoundedCornerShape(26.dp)).background(work.igor.telephone.coeur.fondFeuille)
            // (Croquis 175 : le liseré est sombre en haut (#2e2f31) et clair en bas (#3c3d41).)
            .border(1.dp, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.037f), Color.White.copy(alpha = 0.16f))), RoundedCornerShape(26.dp)).verticalScroll(rememberScrollState()).padding(22.dp)
        else Modifier.widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(work.igor.telephone.coeur.fondFeuille)
            .border(1.dp, work.igor.theme.Teintes.lisere, RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
            .margeBas().verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 24.dp),
    ) {
        if (!aCote) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(38.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.2f)))
            Spacer(Modifier.height(14.dp))
        }
        AnimatedContent(
            targetState = opened,
            transitionSpec = {
                if (targetState != null) (slideInHorizontally { it } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 } + fadeOut())
                else (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { it } + fadeOut())
            },
            // La page est reconnue par son NOM : l'objet `Option` est refait à chaque mise à jour d'état de la maison, et la
            // feuille rejouait son entrée à chacune (« les fenêtres viennent et disparaissent », 23 décembre 2026).
            contentKey = ::clePage,
            label = "page",
        ) { o ->
            if (o == null) MainPage(state, name, if (aCote && look.on && state.domain == "light" && look.detail.endsWith("%")) "allumée · ${look.detail}" else look.detail, tileColour(shown ?: TileSpec(state.entityId, null, null), state, look)?.let { Color(it) },
                if (!look.on && shown?.iconOff != null) shown.iconOff else shown?.icon ?: (state.attributes["icon"] as? kotlinx.serialization.json.JsonPrimitive)?.content
                    ?: if (state.domain == "light") "lightbulb" else null, options, offersSources, lines, aCote, chosen, onOpen = { open = it }, onCall = onCall)
            else Column(Modifier.fillMaxWidth()) {
                Text("‹ $name", style = style.copy(color = IgorColors.pale, fontSize = 15.sp),
                    modifier = Modifier.semantics { contentDescription = "Retour à $name" }.clickable(role = Role.Button) { open = null }.padding(vertical = 4.dp))
                Text(if (o is Option) o.label else SOURCES_PAGE, style = style.copy(fontSize = 20.sp), modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
                when (o) {
                    is Option.Hue -> HuePage(o, colours, onCall, chosen)
                    is Option.White -> WhitePage(o, onCall)
                    is Option.Choices -> o.choices.forEach { c -> ListRow(c.label, c.detail, c.selected) { onCall(c.call) } }
                    SOURCES_PAGE -> SourcesPage(lines, sourcesWord, toggle)
                    else -> {}
                }
            }
        }
    }
}

@Composable
private fun MainPage(
    state: EntityState, name: String, detail: String, teinte: Color?, picto: String?, options: List<Option>, offersSources: Boolean, lines: List<LigneSource>,
    aCote: Boolean, chosen: (Hs) -> Unit, onOpen: (String) -> Unit, onCall: (ServiceCall) -> Unit,
) {
    // La tablette : l'interrupteur de l'appareil (sa première option, quand c'en est un) monte dans la tête, comme sur le croquis.
    val tete = if (aCote) options.firstOrNull() as? Option.Toggle else null
    Column(Modifier.fillMaxWidth()) {
        // Croquis 172, planche B : le dessin de l'appareil dans sa couleur, son nom, son état dit dans la même couleur.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background((teinte ?: Color.White).copy(alpha = if (teinte != null) 0.16f else 0.06f)), contentAlignment = Alignment.Center) {
                MdiIcon(picto, teinte ?: IgorColors.pale, 26.dp)
            }
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                Text(name, style = style.copy(fontSize = 20.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                Text(detail, style = style.copy(color = teinte ?: IgorColors.pale, fontSize = 13.5.sp))
            }
            if (tete != null) InterrupteurTete(tete, onCall)
        }
        if (options.isEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text(
                if (state.domain == "lock" || state.domain == "alarm_control_panel") "Se commande à part, avec son code." else "Rien à régler ici.",
                style = style.copy(color = IgorColors.pale, fontSize = 14.sp),
            )
        }
        var lastWasLine = false
        if (aCote) OptionsTablette(state, options.filter { it !== tete }, chosen, onOpen, onCall)
        else options.forEach { o ->
            val line = o is Option.Hue || o is Option.White || (o is Option.Choices && o.layout == Layout.Page)
            Spacer(Modifier.height(if (line && lastWasLine) 8.dp else 16.dp))
            lastWasLine = line
            when (o) {
                is Option.Slider -> if (o.label == "Luminosité") Level(o, if (state.state == "on") Color(lightColor(state)) else IgorColors.sourd, onCall)
                else LineSlider(o, onCall)
                is Option.Toggle -> Toggle(o, onCall)
                is Option.Hue -> Line(o.label, o.summary(), o.current?.let { Color(it) }) { onOpen(o.label) }
                is Option.White -> Line(o.label, o.summary(), null) { onOpen(o.label) }
                is Option.Choices -> when (o.layout) {
                    Layout.Page -> Line(o.label, o.summary(), null) { onOpen(o.label) }
                    Layout.Inline -> {
                        Label(o.label)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            o.choices.forEach { c -> Pill(c.label, c.selected, Modifier.weight(1f)) { onCall(c.call) } }
                        }
                    }
                    Layout.Big -> BigChoices(o, onCall)
                }
                is Option.Actions -> ActionsRow(o, onCall)
            }
        }
        // Which sources are shown is chosen here, for every screen (on the tile, on the site); their names on the site.
        if (offersSources) {
            Spacer(Modifier.height(16.dp))
            val n = lines.count { it.affichee }
            Line(SOURCES_PAGE, if (n == lines.size) "toutes" else "$n sur ${lines.size}", null) { onOpen(SOURCES_PAGE) }
        }
        if (state.domain == "media_player" && options.any { it.label == "Source" }) {
            Spacer(Modifier.height(14.dp))
            Text(SOURCES_HELP, style = style.copy(color = IgorColors.sourd, fontSize = 13.sp))
        }
    }
}

/** Ce qui reconnaît la page ouverte d'une feuille d'options : le nom du réglage (ou « Sources affichées »), rien pour la page principale. */
internal fun clePage(o: Any?): Any? = (o as? Option)?.label ?: o

/**
 * Un réglage qu'on tient sous le doigt (une barre, une roue) : tant que le doigt est posé ([enMain]), la valeur est la
 * sienne et l'état que la maison renvoie ne la déplace pas ; le doigt levé, l'appareil fait foi de nouveau.
 */
internal class Reglage<T>(initiale: T) {
    var valeur by mutableStateOf(initiale); private set
    var enMain by mutableStateOf(false); private set

    /** Le doigt pose ou déplace la valeur. */
    fun prend(v: T) { enMain = true; valeur = v }
    /** Le doigt se lève : la valeur à envoyer. */
    fun lache(): T { enMain = false; return valeur }
    /** L'appareil dit sa valeur : gardée seulement si personne ne tient le réglage. */
    fun recoit(v: T) { if (!enMain) valeur = v }
}

/** Le réglage d'une valeur lue sur l'appareil ([deLAppareil]), qui la suit tant qu'on ne le tient pas. */
@Composable
internal fun <T> reglage(deLAppareil: T): Reglage<T> {
    val r = remember { Reglage(deLAppareil) }
    LaunchedEffect(deLAppareil) { r.recoit(deLAppareil) }
    return r
}

/**
 * La piste du blanc (feuille « Blanc ») : le curseur, large de [CURSEUR], se déplace entre deux retraits de [RETRAIT],
 * pour rester entier dans l'arrondi de la piste. Mesures en dp ; [part] de 0 (chaud) à 1 (froid).
 */
internal object PisteBlanc {
    const val CURSEUR = 12f
    const val RETRAIT = 10f

    /** Le bord gauche du curseur pour cette [part], dans une piste de [largeur]. */
    fun gauche(part: Float, largeur: Float): Float = RETRAIT + (largeur - 2 * RETRAIT - CURSEUR).coerceAtLeast(0f) * part.coerceIn(0f, 1f)

    /** La part que désigne le doigt posé en [x]. */
    fun part(x: Float, largeur: Float): Float {
        val course = largeur - 2 * RETRAIT - CURSEUR
        return if (course <= 0f) 0f else ((x - RETRAIT - CURSEUR / 2) / course).coerceIn(0f, 1f)
    }
}

/** Les gestes d'un appareil (ouvrir, stop, fermer ; lecture) : des boutons de verre côte à côte. */
@Composable
internal fun ActionsRow(o: Option.Actions, onCall: (ServiceCall) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        o.actions.forEach { a ->
            val view = LocalView.current
            Column(
                Modifier.weight(1f).height(64.dp).verre(14.dp)
                    .clickable(role = Role.Button) { Haptics.touch(view); onCall(a.call) }.padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                MdiIcon(a.icon, IgorColors.texte, 20.dp)
                Text(a.label, style = style.copy(fontSize = 12.sp, color = IgorColors.pale), maxLines = 1)
            }
        }
    }
}

private const val SOURCES_PAGE = "Sources affichées"
private const val SOURCES_HELP = "Les sources se nomment sur le site d'Igor, sur la tuile."

/** « Sources affichées » : every source of the player, each with its switch; a hidden one leaves the big buttons of every screen. */
@Composable
private fun SourcesPage(lines: List<LigneSource>, word: String?, onToggle: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        lines.forEach { l -> SourceSwitch(l) { onToggle(l.source) } }
        Text(word ?: "Masquée, une source disparaît des boutons sur tous les écrans d'Igor. Une au moins reste affichée. " +
            "Pour les renommer : le site d'Igor, sur la tuile.",
            style = style.copy(color = if (word != null) IgorColors.texte else IgorColors.sourd, fontSize = 13.sp), modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun SourceSwitch(l: LigneSource, onClick: () -> Unit) {
    val view = LocalView.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp).verre(22.dp)
            .semantics { stateDescription = if (l.affichee) "affichée" else "masquée" }
            .clickable(role = Role.Switch) { Haptics.touch(view); onClick() }.padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(l.nom, style = style.copy(fontSize = 15.sp, color = if (l.affichee) IgorColors.texte else IgorColors.pale), maxLines = 1)
            if (l.nom != l.source) Text(l.source, style = style.copy(fontSize = 12.sp, color = IgorColors.pale), maxLines = 1)
        }
        work.igor.telephone.coeur.Interrupteur(l.affichee)
    }
}

@Composable
private fun Label(t: String) = work.igor.telephone.coeur.EtiquetteCarte(t, Modifier.padding(bottom = 8.dp))

/** A setting's line: its name, its value now, and « › » to its page. */
@Composable
private fun Line(label: String, value: String?, dot: Color?, onClick: () -> Unit) {
    val view = LocalView.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp).verre(22.dp)
            .semantics { stateDescription = value ?: "en couleur" }
            .clickable(role = Role.Button) { Haptics.touch(view); onClick() }.padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = style.copy(fontSize = 15.sp), modifier = Modifier.weight(1f))
        if (dot != null) Box(Modifier.size(14.dp).clip(CircleShape).background(dot))
        if (value != null) Text(value, style = style.copy(color = IgorColors.pale, fontSize = 14.sp), maxLines = 1)
        MdiIcon("chevron-right", IgorColors.pale, 18.dp, Modifier.padding(start = 6.dp))
    }
}

/** A choice on its page: one per line, the chosen one light. */
@Composable
private fun ListRow(label: String, detail: String?, on: Boolean, onClick: () -> Unit) {
    val view = LocalView.current
    Row(
        Modifier.padding(bottom = 6.dp).fillMaxWidth().heightIn(min = 50.dp)
            .then(if (on) Modifier.clip(RoundedCornerShape(14.dp)).background(IgorColors.texte) else Modifier.verre(14.dp))
            .semantics { stateDescription = if (on) "choisi" else "" }
            .clickable(role = Role.RadioButton) { Haptics.touch(view); onClick() }.padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = style.copy(fontSize = 15.sp, color = if (on) IgorColors.fond else IgorColors.texte), maxLines = 1)
            if (detail != null) Text(detail, style = style.copy(fontSize = 12.sp, color = if (on) IgorColors.fond.copy(alpha = 0.66f) else IgorColors.pale), maxLines = 1)
        }
        if (on) Text("✓", style = style.copy(fontSize = 16.sp, color = IgorColors.fond))
    }
}

/** A player's own sources (croquis 53): big buttons, two by two, the name given, the real one small. */
@Composable
internal fun BigChoices(o: Option.Choices, onCall: (ServiceCall) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        o.choices.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { c ->
                    val view = LocalView.current
                    Column(
                        Modifier.weight(1f).height(74.dp).then(if (c.selected) Modifier.clip(RoundedCornerShape(16.dp)).background(IgorColors.texte) else Modifier.verre(16.dp))
                            .semantics { stateDescription = if (c.selected) "choisie" else "" }
                            .clickable(role = Role.RadioButton) { Haptics.touch(view); onCall(c.call) }.padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text(c.label, style = style.copy(fontSize = 16.sp, color = if (c.selected) IgorColors.fond else IgorColors.texte), maxLines = 1)
                        if (c.detail != null) Text(c.detail!!, style = style.copy(fontSize = 12.sp, color = if (c.selected) IgorColors.fond.copy(alpha = 0.66f) else IgorColors.pale), maxLines = 1)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Pill(label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val view = LocalView.current
    Box(
        modifier.height(44.dp).then(if (on) Modifier.clip(RoundedCornerShape(22.dp)).background(IgorColors.texte) else Modifier.verre(22.dp))
            .semantics { stateDescription = if (on) "choisi" else "" }
            .clickable(role = Role.RadioButton) { Haptics.touch(view); onClick() }.padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = style.copy(fontSize = 14.sp, color = if (on) IgorColors.fond else IgorColors.texte), maxLines = 1) }
}

/** The switch, as on the site: light when on. */
@Composable
internal fun Toggle(o: Option.Toggle, onCall: (ServiceCall) -> Unit) {
    val view = LocalView.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp).verre(22.dp)
            .semantics { stateDescription = if (o.on) "oui" else "non" }
            .clickable(role = Role.Switch) { Haptics.touch(view); onCall(o.call) }.padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(o.label, style = style.copy(fontSize = 15.sp), modifier = Modifier.weight(1f))
        work.igor.telephone.coeur.Interrupteur(o.on)
    }
}

/** The big bar of croquis 51: dragged up and down, sent when let go. */
@Composable
private fun Level(o: Option.Slider, color: Color, onCall: (ServiceCall) -> Unit) {
    val r = reglage(o.value)
    val value = r.valeur
    val o by rememberUpdatedState(o)
    val onCall by rememberUpdatedState(onCall)
    val view = LocalView.current
    fun at(y: Float, h: Float) = (o.max - (y / h).coerceIn(0f, 1f) * (o.max - o.min)).coerceIn(o.min, o.max)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${o.label} · ${value.roundToInt()} ${o.unit}", style = style.copy(color = IgorColors.pale, fontSize = 13.sp))
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.width(110.dp).height(180.dp).creux(28.dp)
                .semantics { contentDescription = o.label; stateDescription = "${value.roundToInt()} ${o.unit}" }
                // (La clé du geste est le NOM du réglage : l'objet change à chaque mise à jour d'état, ce qui coupait le geste.)
                .pointerInput(o.label) {
                    detectVerticalDragGestures(
                        onDragEnd = { Haptics.touch(view); onCall(o.call(r.lache())) },
                        onDragCancel = { r.lache() },
                        // Croquis 176 : un cran tous les dix pour cent sous le doigt, et la butée aux deux bouts ; rien d'autre.
                        onVerticalDrag = { change, _ ->
                            val avant = (r.valeur - o.min) / (o.max - o.min)
                            r.prend(at(change.position.y, size.height.toFloat()))
                            Haptics.slider(view, avant, (r.valeur - o.min) / (o.max - o.min))
                        },
                    )
                }
                .pointerInput(o.label) { detectTapGestures { p -> r.prend(at(p.y, size.height.toFloat())); Haptics.touch(view); onCall(o.call(r.lache())) } },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(Modifier.fillMaxWidth().fillMaxHeight(((value - o.min) / (o.max - o.min)).coerceIn(0.02f, 1f)).background(color))
        }
    }
}

@Composable
private fun LineSlider(o: Option.Slider, onCall: (ServiceCall) -> Unit) {
    val r = reglage(o.value)
    val value = r.valeur
    val steps = (((o.max - o.min) / o.step).roundToInt() - 1).coerceIn(0, 200)
    Label("${o.label} · ${if (o.step < 1f) value.toString().replace('.', ',') else value.roundToInt().toString()} ${o.unit}")
    Slider(
        value = value, onValueChange = work.igor.theme.avecCrans(value, o.min..o.max) { r.prend(it) }, valueRange = o.min..o.max, steps = if (steps <= 100) steps else 0,
        onValueChangeFinished = { onCall(o.call(r.lache())) },
        colors = SliderDefaults.colors(thumbColor = IgorColors.texte, activeTrackColor = IgorColors.texte, inactiveTrackColor = work.igor.theme.Matiere.Igor.creux,
            activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
    )
}

private val HUES = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)

/**
 * The colour page: the whole wheel, touched or dragged (the colour is sent
 * when let go), and the last four colours chosen on this phone.
 */
@Composable
private fun HuePage(o: Option.Hue, recent: List<Hs>, onCall: (ServiceCall) -> Unit, chosen: (Hs) -> Unit) {
    val view = LocalView.current
    val r = reglage(if (o.current != null && o.hue != null && o.saturation != null) Hs(o.hue!!.roundToInt().mod(360), o.saturation!!.roundToInt().coerceIn(0, 100)) else null)
    val mark = r.valeur
    val o by rememberUpdatedState(o)
    val onCall by rememberUpdatedState(onCall)
    val chosen by rememberUpdatedState(chosen)
    fun send(hs: Hs) { Haptics.touch(view); chosen(hs); onCall(o.call(hs.hue.toDouble(), hs.saturation.toDouble())) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val side = 240.dp
        val radius = with(LocalDensity.current) { side.toPx() / 2 }
        fun at(p: Offset) = wheelHs(p.x - radius, p.y - radius, radius)
        Canvas(
            Modifier.size(side)
                .semantics { contentDescription = "Roue des couleurs"; stateDescription = mark?.let { "teinte ${it.hue}°, ${it.saturation} %" } ?: "aucune" }
                .pointerInput(o.label) {
                    detectDragGestures(
                        onDragStart = { p -> r.prend(at(p)) },
                        onDragEnd = { r.lache()?.let(::send) },
                        onDragCancel = { r.lache() },
                        onDrag = { change, _ -> r.prend(at(change.position)) },
                    )
                }
                .pointerInput(o.label) { detectTapGestures { p -> r.prend(at(p)); r.lache()?.let(::send) } },
        ) {
            val r = size.minDimension / 2
            // The hues round the wheel (red on the right, clockwise), white towards the middle.
            drawCircle(Brush.sweepGradient(HUES, center), r)
            drawCircle(Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0f)), center, r), r)
            mark?.let { hs ->
                val (x, y) = wheelPoint(hs, r)
                val c = center + Offset(x, y)
                drawCircle(Color(hs.argb), 11.dp.toPx(), c)
                drawCircle(IgorColors.fond, 12.dp.toPx(), c, style = Stroke(3.dp.toPx()))
                drawCircle(Color.White, 14.dp.toPx(), c, style = Stroke(2.dp.toPx()))
            }
        }
        Text("Touchez ou glissez sur la roue.", style = style.copy(color = IgorColors.pale, fontSize = 12.sp), modifier = Modifier.padding(top = 8.dp))
        if (recent.isNotEmpty()) {
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                recent.forEach { hs ->
                    Box(
                        Modifier.size(38.dp).clip(CircleShape).background(Color(hs.argb))
                            .then(if (hs == mark) Modifier.border(2.dp, IgorColors.texte, CircleShape) else Modifier)
                            .semantics { contentDescription = "couleur récente" }
                            .clickable(role = Role.Button) { r.prend(hs); r.lache(); send(hs) },
                    )
                }
            }
            Text("Vos dernières couleurs", style = style.copy(color = IgorColors.pale, fontSize = 12.sp), modifier = Modifier.padding(top = 6.dp))
        }
    }
}

/** The white page: a bar from warm (left) to cold (right), touched or dragged, sent when let go. */
@Composable
private fun WhitePage(o: Option.White, onCall: (ServiceCall) -> Unit) {
    val view = LocalView.current
    val r = reglage(o.kelvin ?: -1)
    val kelvin = r.valeur
    val o by rememberUpdatedState(o)
    val onCall by rememberUpdatedState(onCall)
    val densite = LocalDensity.current
    // Le doigt et le curseur lisent la même piste ([PisteBlanc]) : la valeur est celle sous le milieu du curseur.
    fun at(x: Float, w: Float) = (o.min + PisteBlanc.part(x / densite.density, w / densite.density) * (o.max - o.min)).roundToInt()
    fun send() { val k = r.lache(); if (k > 0) { Haptics.touch(view); onCall(o.call(k)) } }
    Column(Modifier.fillMaxWidth()) {
        Text(if (kelvin > 0) "${whiteWords(kelvin)} · $kelvin K" else "La lampe est en couleur.", style = style.copy(color = IgorColors.pale, fontSize = 14.sp))
        Spacer(Modifier.height(10.dp))
        val stops = (0..6).map { Color(kelvinColor(o.min + (o.max - o.min) * it / 6.0)) }
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(20.dp)).background(Brush.horizontalGradient(stops))
                .semantics { contentDescription = "Blanc, du chaud au froid"; stateDescription = if (kelvin > 0) "$kelvin kelvins" else "aucun" }
                .pointerInput(o.label) {
                    detectHorizontalDragGestures(
                        onDragEnd = { send() },
                        onDragCancel = { r.lache() },
                        onHorizontalDrag = { change, _ -> r.prend(at(change.position.x, size.width.toFloat())) },
                    )
                }
                .pointerInput(o.label) { detectTapGestures { p -> r.prend(at(p.x, size.width.toFloat())); send() } },
        ) {
            if (kelvin > 0 && o.max > o.min) {
                val f = ((kelvin - o.min).toFloat() / (o.max - o.min)).coerceIn(0f, 1f)
                // Le curseur : une bille claire et son ombre (la matière des interrupteurs), entière dans l'arrondi de la piste.
                Box(Modifier.offset(x = PisteBlanc.gauche(f, maxWidth.value).dp).width(PisteBlanc.CURSEUR.dp).fillMaxHeight().padding(vertical = 9.dp)
                    .ombre(Color.Black.copy(alpha = 0.45f), 2.dp, 6.dp, 0.dp, 6.dp).clip(RoundedCornerShape(6.dp)).background(IgorColors.texte)
                    .border(1.dp, Color.Black.copy(alpha = 0.35f), RoundedCornerShape(6.dp)))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text("chaud", style = style.copy(color = IgorColors.pale, fontSize = 12.sp), maxLines = 1, softWrap = false, modifier = Modifier.weight(1f))
            Text("froid", style = style.copy(color = IgorColors.pale, fontSize = 12.sp), maxLines = 1, softWrap = false, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
    }
}
