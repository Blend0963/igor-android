package work.igor.telephone

import work.igor.telephone.coeur.boutonChoisi
import work.igor.telephone.coeur.gorge
import work.igor.telephone.coeur.bille
import work.igor.theme.verre
import work.igor.theme.creux
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.EntityState
import work.igor.commun.Hs
import work.igor.commun.Layout
import work.igor.commun.Option
import work.igor.commun.Outcome
import work.igor.commun.ServiceCall
import work.igor.commun.TableauTablette
import work.igor.commun.TileSpec
import work.igor.telephone.coeur.EtiquetteCarte
import kotlin.math.roundToInt

private val style = TextStyle(fontFamily = Barlow, color = IgorColors.texte)

/**
 * L'écran de la tablette sous la feuille d'options, de sa [part] ouverte (0 à 1) : flouté si l'appareil sait le faire
 * (Android 12 et plus) ; sinon le voile de la feuille suffit.
 */
@Composable
internal fun Modifier.floueSousFeuille(part: () -> Float): Modifier {
    if (work.igor.theme.LocalPalierDessin.current != work.igor.commun.theme.PalierVerre.Flou) return this
    return graphicsLayer {
        val r = 18.dp.toPx() * part()
        renderEffect = if (r < 0.5f) null else androidx.compose.ui.graphics.BlurEffect(r, r, androidx.compose.ui.graphics.TileMode.Decal)
    }
}

/**
 * La feuille d'options de la tablette (23 décembre 2026) : elle s'ouvre à droite, par-dessus les tuiles floutées
 * ([floueSousFeuille]) et un peu assombries. Toucher à côté la ferme (comme le retour d'Android), et elle se ferme seule
 * après [TableauTablette.FERMETURE_MS] sans un geste. Les réglages et leurs appels sont ceux d'[OptionsPanel].
 */
@Composable
fun BoxScope.OptionsACote(
    spec: TileSpec?,
    state: EntityState?,
    onFermer: () -> Unit,
    recent: List<Hs>? = null,
    onSources: (suspend (List<String>) -> Outcome)? = null,
    others: (String) -> EntityState? = { null },
    onCall: (ServiceCall) -> Unit,
) {
    val reduit = work.igor.theme.animationsReduites()
    val duree = work.igor.commun.theme.Mouvement.ETAT_MS
    AnimatedVisibility(state != null, enter = fadeIn(work.igor.theme.mouvementOuRien(duree, reduit)), exit = fadeOut(work.igor.theme.mouvementOuRien(duree, reduit))) {
        Box(
            Modifier.fillMaxSize().background(Color(0x66101010)).semantics { contentDescription = "Fermer les options" }
                .clickable(interactionSource = null, indication = null, onClick = onFermer),
        )
    }
    // Un doigt posé retient la feuille ; levé, le délai repart de zéro.
    var gestes by remember { mutableIntStateOf(0) }
    var doigt by remember { mutableStateOf(false) }
    val ferme by androidx.compose.runtime.rememberUpdatedState(onFermer)
    androidx.compose.runtime.LaunchedEffect(state?.entityId, gestes, doigt) {
        if (state == null || doigt) return@LaunchedEffect
        kotlinx.coroutines.delay(TableauTablette.FERMETURE_MS)
        ferme()
    }
    // Croquis 176 : la feuille se pose à droite en glissant de 24 avec un fondu (220 ms).
    val glisse = with(androidx.compose.ui.platform.LocalDensity.current) { 24.dp.roundToPx() }
    AnimatedVisibility(state != null, Modifier.align(Alignment.CenterEnd),
        enter = fadeIn(work.igor.theme.mouvementOuRien(duree, reduit)) + androidx.compose.animation.slideInHorizontally(work.igor.theme.mouvementOuRien(duree, reduit)) { glisse },
        exit = fadeOut(work.igor.theme.mouvementOuRien(duree, reduit)) + androidx.compose.animation.slideOutHorizontally(work.igor.theme.mouvementOuRien(duree, reduit)) { glisse }) {
        if (state != null) Box(
            Modifier.margeHaut().margeBas().padding(vertical = 24.dp, horizontal = 24.dp)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            doigt = e.changes.any { it.pressed }
                            gestes++
                        }
                    }
                }
                .clickable(interactionSource = null, indication = null) {},
        ) { OptionsPanel(spec, state, recent = recent, onSources = onSources, others = others, aCote = true, onCall = onCall) }
    }
}

/** L'interrupteur de la tête de la feuille : ambre, 56 × 32 (la cible fait 48 de haut). */
@Composable
internal fun InterrupteurTete(o: Option.Toggle, onCall: (ServiceCall) -> Unit) {
    Box(
        Modifier.height(52.dp).semantics { contentDescription = o.label; stateDescription = if (o.on) "oui" else "non" }
            .clickable(interactionSource = null, indication = work.igor.theme.AppuiIgor.SansDessin, role = Role.Switch) { onCall(o.call) },
        contentAlignment = Alignment.Center,
    ) {
        // La même pièce que partout (croquis 176 : la bille roule dans son creux).
        work.igor.telephone.coeur.Interrupteur(o.on, largeur = 56.dp, hauteur = 32.dp)
    }
}

/**
 * Les réglages d'un appareil sur la feuille de la tablette : chacun à plat, sans page à ouvrir (sauf la roue des
 * couleurs). Rien n'est offert que l'appareil ne sache faire : la liste vient de [work.igor.commun.optionsFor].
 */
@Composable
internal fun OptionsTablette(state: EntityState, options: List<Option>, chosen: (Hs) -> Unit, onOpen: (String) -> Unit, onCall: (ServiceCall) -> Unit) {
    // Les pastilles ont une cible de 48 pour un dessin de 38 : 5 de moins avant ce qui les suit, pour l'écart du croquis.
    var apresPastilles = false
    options.forEach { o ->
        val moins = if (apresPastilles) 5.dp else 0.dp
        apresPastilles = o is Option.Hue
        when (o) {
            is Option.Slider -> { Spacer(Modifier.height(6.dp)); CurseurReglage(o, o.label == "Luminosité" && state.state == "on", onCall) }
            is Option.White -> { Spacer(Modifier.height(6.dp)); CurseurChaleur(o, onCall) }
            is Option.Hue -> { Spacer(Modifier.height(3.5.dp)); Pastilles(o, chosen, onOpen, onCall) }
            is Option.Choices -> {
                Spacer(Modifier.height(20.dp - moins))
                EtiquetteCarte(o.label, Modifier.padding(bottom = 10.dp))
                if (o.layout == Layout.Big) BigChoices(o, onCall) else Pilules(o, onCall)
            }
            is Option.Toggle -> { Spacer(Modifier.height(16.dp - moins)); Toggle(o, onCall) }
            is Option.Actions -> { Spacer(Modifier.height(16.dp - moins)); ActionsRow(o, onCall) }
        }
    }
}

/** Le rail d'un curseur large du croquis : son nom à gauche, le rail de 40, sa valeur à droite. */
@Composable
private fun Rail(
    nom: String, valeur: String, part: Float?, fond: Brush?, plein: Brush?, repere: Color, cercle: Boolean,
    description: String, etat: String, cle: Any, onPart: (Float) -> Unit, onFin: () -> Unit,
) {
    // Le geste garde sa clé (le nom du réglage) d'une mise à jour d'état à l'autre ; il lit toujours les dernières fonctions.
    val onPart by androidx.compose.runtime.rememberUpdatedState(onPart)
    val onFin by androidx.compose.runtime.rememberUpdatedState(onFin)
    // Croquis 176 : un cran tous les dix pour cent sous le doigt, la butée aux deux bouts.
    val vue = LocalView.current
    val derniere = remember { FloatArray(1) { Float.NaN } }
    fun glisse(p: Float) {
        val apres = p.coerceIn(0f, 1f)
        val avant = derniere[0].takeIf { !it.isNaN() } ?: (part ?: apres)
        derniere[0] = apres
        Haptics.slider(vue, avant, apres)
        onPart(p)
    }
    Row(Modifier.fillMaxWidth().height(58.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(nom, style = style.copy(color = IgorColors.pale, fontSize = 14.sp), maxLines = 1, modifier = Modifier.width(66.dp))
        Spacer(Modifier.width(12.dp))
        // La cible prend les 58 de la ligne ; le rail dessiné en fait 40.
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxHeight()
                .semantics { contentDescription = description; stateDescription = etat }
                .pointerInput(cle) {
                    detectHorizontalDragGestures(onDragEnd = { derniere[0] = Float.NaN; onFin() }, onDragCancel = { derniere[0] = Float.NaN; onFin() }, onHorizontalDrag = { change, _ -> glisse(change.position.x / size.width) })
                }
                .pointerInput(cle) { detectTapGestures { p -> onPart(p.x / size.width); onFin() } },
            contentAlignment = Alignment.CenterStart,
        ) {
            val forme = RoundedCornerShape(20.dp)
            val large = maxWidth
            // Croquis 175 : le rail d'un réglage est un creux, que remplit la couleur ; celui de la chaleur garde son dégradé, sous la même ombre de gorge.
            Box(Modifier.fillMaxWidth().height(40.dp).then(if (fond != null) Modifier.clip(forme).background(fond).gorge(20.dp, retrait = 1.dp) else Modifier.creux(20.dp))) {
                if (part != null) {
                    if (plein != null) Box(Modifier.fillMaxHeight().fillMaxWidth(part).clip(forme).background(plein))
                    val x = (large * part - 10.dp).coerceIn(4.dp, large - 8.dp)
                    Box(
                        Modifier.offset(x = x).padding(vertical = 9.dp).width(4.dp).fillMaxHeight()
                            .then(if (cercle) Modifier.drawBehind {
                                val d = 3.dp.toPx()
                                drawRoundRect(Color.White.copy(alpha = 0.7f), androidx.compose.ui.geometry.Offset(-d, -d),
                                    androidx.compose.ui.geometry.Size(size.width + 2 * d, size.height + 2 * d), androidx.compose.ui.geometry.CornerRadius(d + 2.dp.toPx()))
                            } else Modifier)
                            .clip(RoundedCornerShape(3.dp)).background(repere),
                    )
                }
            }
        }
        Text(valeur, style = TextStyle(fontFamily = work.igor.theme.Lettres.rubik, color = IgorColors.texte, fontSize = 15.sp), maxLines = 1,
            textAlign = TextAlign.End, modifier = Modifier.padding(start = 12.dp).width(62.dp))
    }
}

private val PLEIN_AMBRE = Brush.horizontalGradient(listOf(Color(0x40E2A94A), Color(0xB3E2A94A)))
private val PLEIN_CLAIR = Brush.horizontalGradient(listOf(Color(0x29ECE7DE), Color(0x57ECE7DE)))
private val CHALEUR = Brush.horizontalGradient(listOf(Color(0xFFFFB35C), Color(0xFFFFF1D6), Color(0xFFCFE3FF)))

/** Un réglage à curseur (intensité, volume, position, consigne…) : glissé ou touché, envoyé quand on lâche. */
@Composable
private fun CurseurReglage(o: Option.Slider, ambre: Boolean, onCall: (ServiceCall) -> Unit) {
    val r = reglage(o.value)
    val value = r.valeur
    val view = LocalView.current
    val dit = "${if (o.step < 1f) value.toString().replace('.', ',') else value.roundToInt().toString()} ${o.unit}".trim()
    Rail(
        // Le croquis nomme « Intensité » la luminosité d'une lampe.
        nom = if (o.label == "Luminosité") "Intensité" else o.label, valeur = dit, part = TableauTablette.partCurseur(value, o.min, o.max),
        fond = null, plein = if (ambre) PLEIN_AMBRE else PLEIN_CLAIR, repere = if (ambre) Color(0xFFFFF3D8) else IgorColors.texte, cercle = false,
        description = o.label, etat = dit, cle = o.label,
        onPart = { r.prend(TableauTablette.valeurCurseur(it, o.min, o.max, o.step)) },
        onFin = { if (r.enMain) { Haptics.touch(view); onCall(o.call(r.lache())) } },
    )
}

/** Le blanc d'une lampe, du chaud (à gauche) au froid : glissé ou touché, envoyé quand on lâche ; en couleur, aucun repère. */
@Composable
private fun CurseurChaleur(o: Option.White, onCall: (ServiceCall) -> Unit) {
    val view = LocalView.current
    val r = reglage(o.kelvin ?: -1)
    val kelvin = r.valeur
    Rail(
        nom = "Chaleur", valeur = if (kelvin > 0) TableauTablette.kelvins(kelvin) else "—",
        part = if (kelvin > 0) TableauTablette.partCurseur(kelvin.toFloat(), o.min.toFloat(), o.max.toFloat()) else null,
        fond = CHALEUR, plein = null, repere = Color(0xFF141516), cercle = true,
        description = "Blanc, du chaud au froid", etat = if (kelvin > 0) "$kelvin kelvins" else "aucun", cle = o.label,
        onPart = { r.prend((o.min + it.coerceIn(0f, 1f) * (o.max - o.min)).roundToInt()) },
        onFin = { if (r.enMain) { val k = r.lache(); if (k > 0) { Haptics.touch(view); onCall(o.call(k)) } } },
    )
}

/** « Couleur » : les pastilles du croquis, celle de la lampe cerclée ; « Roue › » garde la roue entière. */
@Composable
private fun Pastilles(o: Option.Hue, chosen: (Hs) -> Unit, onOpen: (String) -> Unit, onCall: (ServiceCall) -> Unit) {
    val choisie = if (o.current != null) TableauTablette.pastilleChoisie(o.hue, o.saturation) else null
    // « Roue › » prend sa cible vers le haut (l'écart d'avant l'étiquette), sans déplacer l'étiquette du croquis.
    Row(verticalAlignment = Alignment.Bottom) {
        EtiquetteCarte(o.label, Modifier.weight(1f).padding(bottom = 5.5.dp))
        Text("Roue ›", style = style.copy(color = IgorColors.pale, fontSize = 12.5.sp, lineHeight = 17.sp),
            modifier = Modifier.semantics { contentDescription = "Roue des couleurs" }.clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button) { onOpen(o.label) }.padding(start = 16.dp, top = 16.dp, bottom = 4.dp))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        TableauTablette.PASTILLES.forEachIndexed { i, p ->
            val on = i == choisie
            // La cible fait 48 de haut ; la pastille dessinée 38.
            Box(
                Modifier.size(38.dp, 48.dp).semantics { contentDescription = "couleur ${i + 1}"; stateDescription = if (on) "choisie" else "" }
                    .clickable(interactionSource = null, indication = work.igor.theme.AppuiIgor.SansDessin, role = Role.Button) {
                        chosen(p.hs); onCall(o.call(p.hs.hue.toDouble(), p.hs.saturation.toDouble()))
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(38.dp)
                        .drawBehind {
                            if (on) {
                                drawCircle(IgorColors.texte, size.minDimension / 2 + 4.dp.toPx())
                                drawCircle(work.igor.theme.Teintes.jeton, size.minDimension / 2 + 2.dp.toPx())
                            }
                        }
                        .clip(CircleShape).background(Color(p.argb)).border(2.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                )
            }
        }
    }
}

/** Une liste à choisir (effet, mode, source…) : des pilules deux par deux, celle en cours en ambre. */
@Composable
private fun Pilules(o: Option.Choices, onCall: (ServiceCall) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        o.choices.chunked(2).forEach { paire ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                paire.forEach { c ->
                    Box(
                        Modifier.weight(1f).height(46.dp).then(if (c.selected) Modifier.boutonChoisi(23.dp, IgorColors.ambre, work.igor.telephone.coeur.feuilleMilieu) else Modifier.verre(23.dp))
                            .semantics { stateDescription = if (c.selected) "choisi" else "" }
                            .clickable(role = Role.RadioButton) { onCall(c.call) }.padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(c.label, style = style.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = if (c.selected) IgorColors.ambre else IgorColors.texte), maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                }
                if (paire.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
