package work.igor.explorer.ecrans.sport.appli

import kotlinx.coroutines.delay
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import work.igor.commun.explorer.PointGeo
import work.igor.commun.sport.montagne.CadreScene
import work.igor.commun.sport.montagne.SceneSport
import work.igor.explorer.ecrans.sport.fondSport
import work.igor.explorer.ecrans.sport.montagne.EtatMontagne
import work.igor.explorer.ecrans.sport.montagne.Montagne
import work.igor.explorer.ecrans.sport.montagne.PlacesMontagne
import work.igor.explorer.ecrans.sport.montagne.SuisLaScene
import work.igor.explorer.ecrans.sport.ombreBoite
import work.igor.theme.animationsReduites
import work.igor.theme.defileSansCouper
import work.igor.theme.HauteurVolet
import work.igor.theme.epouse
import work.igor.theme.rememberHauteurVolet
import kotlin.math.abs
import kotlin.math.roundToInt

/** Où en est le volet : rabattu (la vraie carte en plein écran, là où il y en a une), à sa place, ou monté sous l'en-tête. */
enum class PlaceVolet { RABATTU, POSE, MONTE }

/** Ce qui se pose sur la montagne, à un vrai lieu ; [bas] : ce qu'il y a sous le lieu (0 pour une épingle). */
class Repere(val cle: String, val lieu: PointGeo, val largeur: Dp, val hauteur: Dp, val contenu: @Composable () -> Unit)

/**
 * Une page d'Igor Sport dans le cadre du croquis 207. [volet], [rabattu] : le haut du volet, posé et rabattu, sur les 893 dp
 * de la planche ; [tete] : la hauteur de l'en-tête. [surCarte] : rabattu, c'est la vraie carte que l'on voit.
 */
class PageSport(
    val cle: String, val volet: Float, val scene: SceneSport?, val haut: @Composable () -> Unit, val corps: @Composable ColumnScope.() -> Unit,
    val tete: Float = 70f, val rabattu: Float = 760f, val surCarte: Boolean = false, val sansMontagne: Boolean = false,
    val cote: (@Composable ColumnScope.() -> Unit)? = null, val coteHaut: Dp = 142.dp, val sur: (@Composable RowScope.() -> Unit)? = null,
    /** Le corps défile seul (une longue liste paresseuse) : le volet ne le met pas dans son défilement. */
    val liste: Boolean = false,
    val reperes: List<Repere> = emptyList(),
    /** Le point promené sur la trace (0 à 1 de sa longueur) et ce que dit sa bulle ; null : pas de point. */
    val point: Float? = null, val bulle: String? = null,
    /** À la place du volet : la relecture sur la carte. */
    val aLaPlaceDuVolet: (@Composable () -> Unit)? = null,
    /** Ce qui se pose à gauche quand le volet est rabattu (les sports, sur la carte). */
    val rail: (@Composable () -> Unit)? = null,
    /** Une page entière, par-dessus le cadre (les courbes, renommer, la fiche d'un objet) ; seuls les onglets restent. */
    val pleine: (@Composable () -> Unit)? = null,
    /** La vraie carte reste derrière le volet, à toutes ses places (croquis 213) : la montagne ne la couvre pas. */
    val toujoursCarte: Boolean = false,
    /** Posé, le volet s'arrête à cette hauteur de son contenu (dp) : la suite se tire. null : à [volet]. */
    val coupe: Float? = null,
    /** Le doigt rabat le volet (la poignée, le glissé) : ce que la page fait de plus ; null : il se rabat, simplement. */
    val auRabat: (() -> Unit)? = null,
    /** Déplié, ce qui se pose en bas à droite quand le volet s'en est allé : de quoi le rappeler. */
    val replie: (@Composable () -> Unit)? = null,
) {
    /** Sans vraie carte dessous, rien à voir en plein écran : le volet ne se rabat pas. */
    val rabattable: Boolean get() = surCarte && !sansMontagne
    fun placee(p: PlaceVolet): PlaceVolet = if (p == PlaceVolet.RABATTU && !rabattable) PlaceVolet.POSE else p
    /** C'est la vraie carte que l'on voit. */
    fun surLaCarte(p: PlaceVolet, impossible: Boolean): Boolean = toujoursCarte || surCarte && (placee(p) == PlaceVolet.RABATTU || impossible)
}

/** Les cotes du cadre (dp), d'après la place de l'écran : la planche fait 412 × 893, et 850 × 882 dépliée. */
class CotesCadre(val largeur: Float, val hauteur: Float, insetHaut: Float, insetBas: Float, private val contenu: () -> Float? = { null }) {
    val deplie = largeur > 600f
    val nav = 70f + insetBas
    val haut = maxOf(26f, insetHaut + 8f)
    /** De combien l'en-tête est poussé par la barre d'état : les boutons du côté le suivent. */
    val pousse = haut - 26f
    val gauche = largeur / 2
    fun volet(planche: Float): Float = (planche / 893f * hauteur).coerceIn(haut + 60f, hauteur - nav - 40f)
    /** Le haut du volet, poignée comprise, quand il épouse un contenu plus court que la place prévue. */
    fun epouse(y: Float, contenu: Float?): Float = if (contenu == null) y else maxOf(y, hauteur - nav - POIGNEE - contenu)
    fun place(p: PlaceVolet, page: PageSport): Float = if (page.sansMontagne) prevue(p, page) else epouse(prevue(p, page), contenu())
    /** La même, s'il avait de quoi la remplir. */
    fun prevue(p: PlaceVolet, page: PageSport): Float = when {
        page.sansMontagne -> haut + 58f
        p == PlaceVolet.RABATTU -> volet(page.rabattu)
        p == PlaceVolet.MONTE -> (haut + page.tete + 10f).coerceAtMost(pose(page))
        else -> pose(page)
    }
    /** Posé : à sa cote, ou juste au-dessous de ce qui compte ([PageSport.coupe]) ; jamais plus haut que monté. */
    fun pose(page: PageSport): Float = page.coupe?.takeIf { !deplie }?.let { (hauteur - nav - POIGNEE - it).coerceIn(haut + page.tete + 10f, hauteur - nav - 40f) } ?: volet(page.volet)
    /** Les places que le doigt peut donner au volet, du haut vers le bas ; deux places au même endroit n'en font qu'une. */
    fun places(page: PageSport): List<Pair<PlaceVolet, Float>> =
        (if (page.rabattable) listOf(PlaceVolet.MONTE, PlaceVolet.POSE, PlaceVolet.RABATTU) else listOf(PlaceVolet.MONTE, PlaceVolet.POSE)).map { it to place(it, page) }
            // Un contenu qui tient déjà : posé ou monté, c'est la même place.
            .let { l -> if (l[0].second >= l[1].second - .5f) l.drop(1) else l }.distinctBy { it.second }
    companion object {
        const val POIGNEE = 26f
        /** Où se pose le volet lâché en [y] à la [vitesse] (dp/s, positive vers le bas), entre ses trois [places] du haut vers le bas. */
        fun auLacher(y: Float, vitesse: Float, places: List<Pair<PlaceVolet, Float>>): PlaceVolet = when {
            vitesse > 400f -> places.firstOrNull { it.second > y + .5f } ?: places.last()
            vitesse < -400f -> places.lastOrNull { it.second < y - .5f } ?: places.first()
            else -> places.minBy { abs(it.second - y) }
        }.first
    }
}

/** L'écran est déplié : le volet n'en tient que la moitié. */
val LocalDeplie = androidx.compose.runtime.compositionLocalOf { false }

private val DOUCEUR = CubicBezierEasing(.2f, .85f, .25f, 1f)
private const val DUREE_VOLET = 550

/**
 * Le cadre d'Igor Sport (croquis 207) : [carte], la vraie carte, toujours là ; la montagne par-dessus ; la page ; les onglets
 * ([bas]) et ce qui passe devant tout ([dessus]). Déplié, le volet tient la moitié droite.
 */
@Composable
fun CadreSport(
    page: PageSport, montagne: EtatMontagne, voulue: PlaceVolet, onPlace: (PlaceVolet) -> Unit, plat: Boolean, niveaux: Boolean,
    bas: @Composable () -> Unit, dessus: @Composable BoxScope.(CotesCadre) -> Unit = {}, carte: @Composable () -> Unit,
) {
    val densite = LocalDensity.current
    val insetHaut = with(densite) { WindowInsets.statusBars.getTop(densite).toDp() }; val insetBas = with(densite) { WindowInsets.navigationBars.getBottom(densite).toDp() }
    val reduit = animationsReduites()
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF182033))) {
        val corps = rememberHauteurVolet(DUREE_VOLET, fige = work.igor.explorer.ecrans.sport.montagne.LocalMontagneFigee.current != null)
        val c = remember(maxWidth, maxHeight, insetHaut, insetBas, densite) {
            CotesCadre(maxWidth.value, maxHeight.value, insetHaut.value, insetBas.value) { corps.contenu.takeIf { it != HauteurVolet.ENTIER }?.let { it / densite.density } }
        }
        val place = page.placee(voulue)
        val rabattu = place == PlaceVolet.RABATTU
        val laCarte = page.surLaCarte(place, montagne.impossible)
        val choisit: (PlaceVolet) -> Unit = { if (it == PlaceVolet.RABATTU && !rabattu && page.auRabat != null) page.auRabat.invoke() else onPlace(it) }
        // Un volet court, une fois tranquille, rend sa place à la montagne ; le volet d'une page ne dit rien de la suivante.
        var tranquille by remember { mutableStateOf<Pair<String, Float>?>(null) }
        if (!c.deplie && !page.sansMontagne) LaunchedEffect(page.cle, corps.contenu, c) {
            delay(600); tranquille = if (corps.contenu < 0 || corps.contenu == HauteurVolet.ENTIER) null else page.cle to corps.contenu / densite.density
        }
        val pose = c.epouse(c.pose(page), tranquille?.takeIf { it.first == page.cle && !c.deplie }?.second)
        SuisLaScene(montagne, if (page.sansMontagne) null else page.scene, CadreScene(c.deplie, c.hauteur, pose, page.tete + c.haut + 10f, plein = rabattu, plat = plat, niveaux = niveaux))

        Box(Modifier.fillMaxSize()) { carte() }
        val nuit by work.igor.theme.partGlissante(if (laCarte) 0f else 1f, 420)
        val rocheVue = if (laCarte || page.sansMontagne || !montagne.visible) 0f else 1f
        val glisse by work.igor.theme.partGlissante(rocheVue, 420)
        val roche = if (work.igor.explorer.ecrans.sport.montagne.LocalMontagneFigee.current != null) rocheVue else glisse
        if (nuit > 0.01f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = nuit }.fondSport().let { m ->
            // La nuit prend le doigt : rien ne se touche sur la carte qui dort dessous ; il tourne la montagne.
            m.pointerInput(montagne) { detectDragGestures { ch, d -> ch.consume(); montagne.tourne(d.x / density, d.y / density) } }
        })
        // Cachée, la montagne reste prête, hors de l'écran : elle ne prend pas les gestes de la carte.
        if (montagne.visible) Box(Modifier.fillMaxSize().offset { IntOffset(if (roche > 0.01f) 0 else 40_000, 0) }.graphicsLayer { alpha = roche }) { Montagne(montagne) }
        if (roche > 0.5f && !laCarte) Box(Modifier.fillMaxSize().pointerInput(montagne) { detectDragGestures { ch, d -> ch.consume(); montagne.tourne(d.x / density, d.y / density) } }) {
            montagne.image?.let { i ->
                val places = remember(i, c) { PlacesMontagne(i, c.largeur, c.hauteur) }
                SurLaMontagne(page, places, c, roche)
            }
        }
        if (!page.sansMontagne && !laCarte && montagne.impossible) AvisMontagne(montagne.phase, Modifier.offset(y = (c.haut + page.tete + 24f).dp).padding(horizontal = 20.dp))

        // L'en-tête, les boutons du côté, le rail des sports.
        val largeurHaut = if (c.deplie && !page.sansMontagne) (c.gauche - 40f).dp else Dp.Unspecified
        val gardees = gardees(page)
        AnimatedContent(page.cle, Modifier.offset(y = c.haut.dp), transitionSpec = { fadeIn(tween(if (reduit) 0 else 160)) togetherWith fadeOut(tween(if (reduit) 0 else 120)) }, label = "en-tête") { cle ->
            val p = gardees[cle] ?: return@AnimatedContent
            Box(Modifier.padding(horizontal = 20.dp).then(if (largeurHaut == Dp.Unspecified) Modifier.fillMaxWidth() else Modifier.width(largeurHaut))) { p.haut() }
        }
        page.cote?.let { b ->
            Column(Modifier.align(Alignment.TopEnd).padding(top = page.coteHaut + c.pousse.dp, end = if (c.deplie && !rabattu) (c.gauche + 16f).dp else 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = b)
        }
        val rail by work.igor.theme.partGlissante(if (rabattu && page.rail != null) 1f else 0f, 260)
        if (rail > 0.01f) Box(Modifier.padding(start = 14.dp, top = (270f / 893f * c.hauteur).dp).graphicsLayer { alpha = rail; translationX = (rail - 1f) * 40.dp.toPx() }) { page.rail?.invoke() }

        androidx.compose.runtime.CompositionLocalProvider(LocalDeplie provides c.deplie) { Volet(page, c, corps, place, choisit, reduit) }

        // Déplié, pas de poignée : la liste se referme d'un bouton ; une séance montre la vraie carte, et en revient.
        if (c.deplie) {
            val coin = Modifier.offset(x = if (rabattu) 20.dp else (c.gauche - 60f).dp, y = (c.hauteur - c.nav - 68f).dp)
            if (page.replie != null) {
                if (rabattu) Box(Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = (c.nav + 28f).dp).widthIn(max = 392.dp)) { page.replie.invoke() }
                else if (page.toujoursCarte) BoutonMontagne("Refermer la liste", "x", modifier = coin) { choisit(PlaceVolet.RABATTU) }
            } else if (page.rabattable) BoutonMontagne(if (rabattu) "Revenir à la montagne" else "Voir sur la carte", if (rabattu) "x" else "terrain", modifier = coin) { choisit(if (rabattu) PlaceVolet.POSE else PlaceVolet.RABATTU) }
        }
        AnimatedContent(page.pleine?.let { page.cle }, Modifier.fillMaxSize(), transitionSpec = { fadeIn(tween(if (reduit) 0 else 180)) togetherWith fadeOut(tween(if (reduit) 0 else 140)) }, label = "pleine page") { cle ->
            val p = cle?.let { gardees[it]?.pleine }
            if (p != null) Box(Modifier.fillMaxSize().fondSport().pointerInput(Unit) { detectDragGestures { ch, _ -> ch.consume() } }.padding(top = (c.haut - 18f).coerceAtLeast(0f).dp, bottom = c.nav.dp)) { p() }
        }
        Box(Modifier.align(Alignment.BottomCenter)) { bas() }
        dessus(c)
    }
}

@Composable
private fun BoxScope.Volet(page: PageSport, c: CotesCadre, corps: HauteurVolet, place: PlaceVolet, onPlace: (PlaceVolet) -> Unit, reduit: Boolean) {
    val d = LocalDensity.current.density
    val fondVolet = Brush.verticalGradient(0f to Color(0xFF172238), 1.3f to Color(0xFF0C1322))
    if (c.deplie && !page.sansMontagne) {
        // Déplié : la moitié droite, qui s'en va d'un bloc quand la montagne prend tout.
        val part by work.igor.theme.partGlissante(if (place == PlaceVolet.RABATTU) 1f else 0f, DUREE_VOLET)
        page.aLaPlaceDuVolet?.takeIf { place == PlaceVolet.RABATTU }?.let { Box(Modifier.align(Alignment.BottomCenter).padding(bottom = (c.nav + 12f).dp).widthIn(max = 520.dp)) { it() } }
        Box(Modifier.offset(x = (c.gauche + (c.largeur - c.gauche) * part).dp).width((c.largeur - c.gauche).dp).padding(bottom = c.nav.dp)
            .drawBehind { ombreBoite(Color(0xAA080C16), -14.dp.toPx(), 0f, 34.dp.toPx(), 0f, 30.dp.toPx()) }.clip(RoundedCornerShape(topStart = 30.dp, bottomStart = 30.dp)).background(fondVolet)) {
            Corps(page, Modifier.padding(top = maxOf(30f, c.haut - 4f).dp).epouse(corps), reduit)
        }
        page.sur?.takeIf { place != PlaceVolet.RABATTU }?.let { s -> Row(Modifier.offset(20.dp, (c.hauteur - c.nav - 92f).dp).width((c.gauche - 93f).dp).height(68.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically, s) }
        return
    }
    val cible = c.place(place, page)
    val y = remember { Animatable(cible) }
    var tire by remember { mutableStateOf(false) }
    LaunchedEffect(cible, tire) { if (!tire) { if (reduit) y.snapTo(cible) else y.animateTo(cible, tween(DUREE_VOLET, easing = DOUCEUR)) } }
    // Le volet que l'on voit : jamais plus haut que son contenu, même le temps d'un mouvement.
    fun vu() = if (page.sansMontagne || corps.affiche < 0) y.value else maxOf(y.value, c.hauteur - c.nav - CotesCadre.POIGNEE - corps.affiche / d)
    page.sur?.let { s ->
        Row(Modifier.offset { IntOffset(0, ((vu() - 78f) * d).roundToInt()) }.graphicsLayer { alpha = (1f - abs(vu() - c.place(PlaceVolet.POSE, page)) / 60f).coerceIn(0f, 1f) }
            .padding(horizontal = 20.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.Bottom, s)
    }
    page.aLaPlaceDuVolet?.let { Box(Modifier.align(Alignment.BottomCenter).padding(bottom = c.nav.dp)) { it() }; return }
    val portee = rememberCoroutineScope()
    val places = c.places(page)
    val choisit by rememberUpdatedState(onPlace); val lesPlaces by rememberUpdatedState(places)
    fun bouge(dy: Float) { tire = true; portee.launch { y.snapTo((y.value + dy / d).coerceIn(lesPlaces.first().second, lesPlaces.last().second)) } }
    fun lache(vitesse: Float) { choisit(CotesCadre.auLacher(y.value, vitesse / d, lesPlaces)); tire = false }
    val lien = remember(page.sansMontagne) {
        object : NestedScrollConnection {
            // Faire défiler vers le haut monte d'abord le volet ; seul le doigt le déplace, pas l'élan du contenu.
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (page.sansMontagne || source != NestedScrollSource.UserInput || available.y >= 0f || y.value <= lesPlaces.first().second) return Offset.Zero
                val pris = available.y.coerceAtLeast((lesPlaces.first().second - y.value) * d); bouge(pris); return Offset(0f, pris)
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (page.sansMontagne || source != NestedScrollSource.UserInput || available.y <= 0f || y.value >= lesPlaces.last().second) return Offset.Zero
                val pris = available.y.coerceAtMost((lesPlaces.last().second - y.value) * d); bouge(pris); return Offset(0f, pris)
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!tire) return Velocity.Zero
                val enHaut = y.value <= lesPlaces.first().second + .5f
                lache(if (enHaut) 0f else available.y); return if (enHaut) Velocity.Zero else available
            }
        }
    }
    val fond = if (page.sansMontagne) Modifier else Modifier.drawBehind { ombreBoite(Color(0xBB080C16), 0f, -14.dp.toPx(), 34.dp.toPx(), 0f, 30.dp.toPx()) }
        .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(fondVolet)
    Column(Modifier.fillMaxWidth().layout { m, k ->
        val haut = (y.value * d).roundToInt()
        val bas = (c.hauteur * d).roundToInt() - (c.nav * d).roundToInt()
        val p = m.measure(k.copy(minHeight = 0, maxHeight = bas - haut))
        layout(p.width, p.height) { p.place(0, bas - p.height) }
    }.then(if (page.sansMontagne) Modifier.fillMaxHeight() else Modifier).then(fond).nestedScroll(lien)) {
        if (!page.sansMontagne) Box(Modifier.fillMaxWidth().height(26.dp).draggable(rememberDraggableState { bouge(it) }, Orientation.Vertical, onDragStarted = { tire = true }, onDragStopped = { lache(it) })
            .clickable(interactionSource = null, indication = null, role = Role.Button) { choisit(if (page.rabattable && place != PlaceVolet.RABATTU) PlaceVolet.RABATTU else if (page.rabattable || place == PlaceVolet.MONTE) PlaceVolet.POSE else PlaceVolet.MONTE) }
            .semantics { contentDescription = if (page.rabattable && place != PlaceVolet.RABATTU) "Voir la carte" else if (place == PlaceVolet.MONTE) "Baisser le volet" else "Relever le volet" }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(42.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF4A566F)))
        }
        if (page.sansMontagne) Corps(page, Modifier.weight(1f).padding(top = 8.dp), reduit)
        else Corps(page, Modifier.weight(1f, fill = false).epouse(corps, ((c.hauteur - c.nav - c.prevue(PlaceVolet.MONTE, page) - CotesCadre.POIGNEE) * d).roundToInt()), reduit)
    }
}

/** La page du moment, et celle qui s'en va le temps du fondu : une page se refait à chaque changement, sa clé reste. */
@Composable
private fun gardees(page: PageSport): Map<String, PageSport> {
    val m = remember { LinkedHashMap<String, PageSport>() }
    m.remove(page.cle); m[page.cle] = page
    while (m.size > 4) m.remove(m.keys.first())
    return m
}

@Composable
private fun Corps(page: PageSport, modifier: Modifier, reduit: Boolean) {
    val decalage = with(LocalDensity.current) { 10.dp.roundToPx() }
    val gardees = gardees(page)
    // Sans transition de taille : le volet la mène (epouse), sur la mesure du moment.
    AnimatedContent(page.cle, modifier, transitionSpec = {
        (fadeIn(tween(if (reduit) 0 else 160)) + slideInVertically(tween(if (reduit) 0 else 160)) { decalage }) togetherWith fadeOut(tween(if (reduit) 0 else 100)) using null
    }, label = "volet") { cle ->
        val p = gardees[cle] ?: return@AnimatedContent
        val place = if (p.sansMontagne) Modifier.fillMaxSize() else Modifier.fillMaxWidth()
        if (p.liste) Column(place.padding(horizontal = 20.dp), content = p.corps)
        else Column(place.defileSansCouper(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 26.dp), Arrangement.spacedBy(14.dp), content = p.corps)
    }
}

/** Les épingles et les sommets, chacun à son vrai lieu ; derrière une crête, ils pâlissent. */
@Composable
private fun SurLaMontagne(page: PageSport, places: PlacesMontagne, c: CotesCadre, part: Float) {
    for (r in page.reperes) {
        val p = places.lieu(r.lieu) ?: continue
        if (p.x !in -40f..c.largeur + 40f || p.y !in -40f..c.hauteur + 40f) continue
        androidx.compose.runtime.key(r.cle) {
            Box(Modifier.offset { IntOffset(((p.x - r.largeur.value / 2) * density).roundToInt(), ((p.y - r.hauteur.value) * density).roundToInt()) }.width(r.largeur).height(r.hauteur)
                .graphicsLayer { alpha = part * if (p.vu) 1f else .22f }, contentAlignment = Alignment.BottomCenter) { r.contenu() }
        }
    }
    val p = page.point?.let(places::surLaTrace) ?: return
    Box(Modifier.offset { IntOffset(((p.x - 12) * density).roundToInt(), ((p.y - 12) * density).roundToInt()) }.graphicsLayer { alpha = part }) { PointDeTrace() }
    // La bulle passe à gauche du point quand elle sortirait de la place.
    page.bulle?.let { t ->
        val aGauche = p.x > (if (c.deplie) c.gauche - 210f else c.largeur - 210f)
        Box(Modifier.layout { m, k ->
            val b = m.measure(k.copy(minWidth = 0, minHeight = 0))
            layout(b.width, b.height) { b.place(((p.x + if (aGauche) -14f else 14f) * density).roundToInt() - if (aGauche) b.width else 0, ((p.y - 46f) * density).roundToInt()) }
        }.graphicsLayer { alpha = part }) { BulleDeTrace(t) }
    }
}

@Composable
private fun AvisMontagne(phase: work.igor.explorer.ecrans.sport.montagne.PhaseMontagne, modifier: Modifier) = work.igor.explorer.ecrans.sport.Courant(
    if (phase == work.igor.explorer.ecrans.sport.montagne.PhaseMontagne.REFUSEE) "Ce téléphone ne sait pas dessiner la montagne : tout le reste fonctionne."
    else "Le relief ne se lit pas pour l'instant : tout le reste fonctionne.", modifier = modifier)
