package work.igor.explorer.ecrans.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.layout
import androidx.compose.ui.zIndex
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import work.igor.explorer.ecrans.etat.GesteFeuille
import kotlin.math.roundToInt

/** La place laissée, sous la poignée, aux ombres des reliefs du haut d'une feuille. */
private val AIR_OMBRES = 10.dp

/**
 * Un panneau qui monte du bas (croquis 172 : « e-f ») : coins de 28 en haut, le verre fumé
 * d'Explorer (croquis 179 : VerreVolet, qui suit le fond de carte), filet clair, la poignée. [surBarre] : la barre du bas
 * continue la même plaque dessous.
 *
 * On le ferme en le tirant vers le bas : par la poignée, ou par son contenu quand celui-ci est en haut (le contenu
 * défile d'abord ; ce qu'il ne peut pas défiler vers le bas fait descendre le panneau : nestedScroll). Le panneau
 * suit le doigt ; lâché, il se ferme (assez bas, ou d'un coup de doigt vif) ou revient à sa place comme un ressort
 * (les seuils : GesteFeuille). Toucher la poignée ferme aussi.
 *
 * [pied] : ce qui reste fixé en bas du panneau, hors du défilement (« Annuler » et « Partir » des itinéraires, que
 * l'autoradio 1024 × 600 doit voir sans faire défiler) ; le contenu défile au-dessus.
 *
 * [fond] et [filet] : la matière du panneau, pour une application qui a la sienne (Igor Sport : bleu nuit) ; de même
 * [hauteurMin] (un panneau qui monte toujours à la même hauteur), [marge], [surPoignee], [sousPoignee], [rayon] et
 * l'ombre portée vers le haut ([ombre] : sa force, [ombreHaut], [ombreFlou]) ; [reflet] : la
 * carte floutée derrière un [fond] translucide (croquis 178). Sans eux, rien ne change.
 */
@Composable
fun Feuille(
    onFerme: () -> Unit, hauteurMax: Dp, modifier: Modifier = Modifier, pied: (@Composable () -> Unit)? = null,
    fond: Brush? = null, filet: Color = Color.White.copy(alpha = 0.12f),
    hauteurMin: Dp = 0.dp, marge: Dp = 16.dp, surPoignee: Dp = 10.dp, sousPoignee: Dp = 12.dp, rayon: Dp = 28.dp,
    ombre: Float = 0.5f, ombreHaut: Dp = 24.dp, ombreFlou: Dp = 50.dp, reflet: Boolean = false, surBarre: Boolean = false, contenu: @Composable () -> Unit,
    // Le verre fumé a son écriture ; une feuille qui apporte sa matière ([fond], Igor Sport) garde la sienne.
) = androidx.compose.runtime.CompositionLocalProvider(LocalTeinte provides LocalTeinte.current.let { if (fond == null) it.dansVolet() else it.opaque() }) {
    CorpsFeuille(onFerme, hauteurMax, modifier, pied, fond, filet, hauteurMin, marge, surPoignee, sousPoignee, rayon, ombre, ombreHaut, ombreFlou, reflet, surBarre, contenu)
}

@Composable
private fun CorpsFeuille(
    onFerme: () -> Unit, hauteurMax: Dp, modifier: Modifier, pied: (@Composable () -> Unit)?, fond: Brush?, filet: Color,
    hauteurMin: Dp, marge: Dp, surPoignee: Dp, sousPoignee: Dp, rayon: Dp, ombre: Float, ombreHaut: Dp, ombreFlou: Dp, reflet: Boolean, surBarre: Boolean, contenu: @Composable () -> Unit,
) {
    val verre = LocalTeinte.current.verre
    val forme = RoundedCornerShape(topStart = rayon, topEnd = rayon)
    val ferme by rememberUpdatedState(onFerme)
    val densite = LocalDensity.current.density
    val portee = rememberCoroutineScope()
    // De combien le panneau est descendu sous sa place (px), et sa hauteur mesurée.
    val decalage = remember { mutableFloatStateOf(0f) }
    val hauteur = remember { mutableIntStateOf(0) }
    val geste = remember {
        object {
            var retour: Job? = null

            /** Le doigt déplace le panneau : le mouvement en cours (retour à sa place) s'arrête. */
            fun tire(delta: Float) {
                retour?.cancel(); retour = null
                decalage.floatValue = GesteFeuille.tire(decalage.floatValue, delta, hauteur.intValue.toFloat())
            }

            /** Le doigt lâche : le panneau finit de descendre et se ferme, ou revient à sa place. */
            fun lache(vitesse: Float) {
                val de = decalage.floatValue
                if (de <= 0f) return
                val h = hauteur.intValue.toFloat()
                val fermer = GesteFeuille.ferme(de, h, vitesse, densite)
                retour?.cancel()
                retour = portee.launch {
                    animate(de, if (fermer) h else 0f, vitesse, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)) { v, _ ->
                        decalage.floatValue = v.coerceIn(0f, h)
                    }
                    if (fermer) ferme()
                }
            }
        }
    }
    val liaison = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val pris = GesteFeuille.avantLeContenu(decalage.floatValue, available.y)
                if (pris == 0f) return Offset.Zero
                geste.tire(pris)
                return Offset(0f, pris)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val pris = GesteFeuille.apresLeContenu(available.y, source == NestedScrollSource.UserInput)
                if (pris == 0f) return Offset.Zero
                geste.tire(pris)
                return Offset(0f, pris)
            }

            /** Le panneau est descendu : l'élan du doigt est pour lui, le contenu ne part pas en défilement. */
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (decalage.floatValue <= 0f) return Velocity.Zero
                geste.lache(available.y)
                return available
            }
        }
    }
    Column(
        modifier.offset { IntOffset(0, decalage.floatValue.roundToInt()) }
            .fillMaxWidth().heightIn(min = hauteurMin.coerceAtMost(hauteurMax), max = hauteurMax).onSizeChanged { hauteur.intValue = it.height }
            // L'ombre de la feuille sur la carte, vers le haut (« 0 -24px 50px rgba(0,0,0,.5) »), en paliers.
            .drawBehind { ombreEnDegrades(Color.Black.copy(alpha = ombre), -ombreHaut.toPx(), ombreFlou.toPx(), 0f, rayon.toPx()) }
            .clip(forme).then(if (reflet) Modifier.refletCarte() else Modifier)
            .then(if (fond != null) Modifier.background(fond) else Modifier.verreDeVolet(verre, 0f, if (surBarre) VerreVolet.COUTURE else 1f))
            // Le filet du haut (blanc à 12 %), qui suit les coins et s'éteint dès qu'il descend.
            .border(1.dp, Brush.verticalGradient(0f to filet, 1f to Color.Transparent, endY = 28.dp.value * densite), forme)
            .nestedScroll(liaison),
    ) {
        Box(
            Modifier.fillMaxWidth()
                .draggable(rememberDraggableState { geste.tire(it) }, Orientation.Vertical, onDragStopped = { geste.lache(it) })
                .clickable(role = Role.Button, onClick = { ferme() }).semantics { contentDescription = "Fermer le panneau" }
                .padding(top = surPoignee, bottom = sousPoignee).zIndex(1f),
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.2f))) }
        // Le défilement rogne ce qui dépasse : il remonte de [AIR_OMBRES] sous la poignée (qui reste au-dessus, pour le
        // doigt), et son contenu redescend d'autant. Rien ne bouge, et l'ombre d'un relief placé tout en haut n'est plus coupée net.
        val defile = rememberScrollState()
        Column(Modifier.weight(1f, fill = false)
            .layout { m, c ->
                val d = AIR_OMBRES.roundToPx()
                val p = m.measure(if (c.hasBoundedHeight) c.copy(maxHeight = c.maxHeight + d) else c)
                layout(p.width, (p.height - d).coerceAtLeast(0)) { p.place(0, -d) }
            }
            // Avec un pied, ce qui continue dessous s'efface en fondu au lieu d'être coupé net au ras du pied.
            .then(if (pied == null) Modifier else Modifier.fonduDuBas(defile))
            .verticalScroll(defile)
            .padding(start = marge, top = AIR_OMBRES, end = marge, bottom = if (pied == null) 16.dp else 10.dp)) { contenu() }
        pied?.let { p -> Column(Modifier.fillMaxWidth().padding(start = marge, end = marge, bottom = 16.dp)) { p() } }
    }
}

/** Tant que le contenu continue sous le bord (il défile), ses 28 derniers dp s'effacent en fondu : rien n'est coupé net. */
private fun Modifier.fonduDuBas(defile: androidx.compose.foundation.ScrollState): Modifier = this
    .graphicsLayer { compositingStrategy = if (defile.canScrollForward) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
    .drawWithContent {
        drawContent()
        if (defile.canScrollForward) {
            val h = 28.dp.toPx()
            drawRect(Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = size.height - h, endY = size.height),
                Offset(0f, size.height - h), Size(size.width, h), blendMode = BlendMode.DstIn)
        }
    }
