package work.igor.telephone.maquette

import android.graphics.SurfaceTexture
import android.os.SystemClock
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.maquette.Angle
import work.igor.commun.maquette.Geometrie
import work.igor.commun.maquette.ImageMaquette
import work.igor.commun.maquette.LampeMaquette
import work.igor.commun.maquette.Lumiere
import work.igor.commun.maquette.PlanMaison
import work.igor.commun.maquette.RenduLogiciel
import work.igor.commun.maquette.VueMaquette

/*
 * La maquette dans une page (croquis 205) : son dessin (MaquetteGl), ses gestes et ce qui se pose dessus. Elle ne redessine que
 * quand quelque chose change : un doigt, une lampe, le jour, le volet, la taille. Hors de l'écran, elle ne fait rien.
 */

/** Là où une maquette se dessine : la carte graphique ([MaquetteGl.Toile]) ; un essai y met la sienne, faute d'OpenGL. */
interface ToileMaquette {
    fun dessine(im: ImageMaquette, l: Int, h: Int, vif: FloatArray, vif2: FloatArray)
    fun ferme()
}
internal val LocalOuvreToile = staticCompositionLocalOf<(SurfaceTexture, MaquettePrete) -> ToileMaquette> { { s, m -> MaquetteGl.Toile(s, m) } }

/** Une maquette et sa lumière, calculées une fois et gardées tant que le plan ne change pas. (Long : hors du fil de l'écran.) */
class MaquettePrete private constructor(geometrie: Geometrie, val lumiere: Lumiere, internal val jour: ByteArray, contact: ByteArray) {
    private constructor(l: Lumiere) : this(l.g, l, l.jour(), l.contact())
    constructor(plan: PlanMaison, portee: Float = 250f, libres: FloatArray = FloatArray(0)) : this(Lumiere(Geometrie(plan, libres), portee))

    /** Ses boîtes et l'ombre à leur pied ; « Placer » les change ([bouge], [ombres]), le dessin s'en aperçoit tout seul. */
    @Volatile var geometrie = geometrie; private set
    @Volatile internal var contact = contact; private set
    /** Les murs ne bougent jamais ici : la lumière déjà calculée reste vraie. */
    fun bouge(plan: PlanMaison, libres: FloatArray = FloatArray(0)) { geometrie = Geometrie(plan, libres) }
    /** Ce qui circule par-dessus (les paquets du réseau) : peu de sommets, changés à chaque image. La maison n'en a pas. */
    @Volatile internal var mobiles = FloatArray(0)
    /** Long : hors du fil de l'écran. */
    fun ombres(plan: PlanMaison) { contact = lumiere.contact(plan.meubles) }
    /** La même, à part : ce qu'on y déplace ne se voit pas sur l'autre. */
    fun copie() = MaquettePrete(geometrie, lumiere, jour, contact).also { it.cuites.putAll(cuites); it.places.putAll(places) }

    /** La lumière de chaque lampe déjà calculée ; refaite quand la lampe a bougé sur le plan. */
    val cuites = mutableStateMapOf<String, ByteArray>()
    private val places = HashMap<String, Pair<Float, Float>>()

    internal fun manquantes(l: List<LampeMaquette>): List<LampeMaquette> = l.filter { places[it.id] != it.x to it.y || it.id !in cuites }.sortedByDescending { it.allumee }
    /** [vite] : une lumière d'attente, à refaire. */
    internal fun range(l: LampeMaquette, lumiere: ByteArray, vite: Boolean = false) { if (vite) places.remove(l.id) else places[l.id] = l.x to l.y; cuites[l.id] = lumiere }
}

/** Dans une capture (sans carte graphique) : qui dessine la maquette à la place d'OpenGL. */
val LocalDessinMaquette = staticCompositionLocalOf<((MaquettePrete, ImageMaquette, Int, Int, FloatArray, FloatArray) -> ImageBitmap)?> { null }

/** Où tombe un point du plan sur l'image montrée (relu à chaque image), en points de l'écran. */
class Projection(private val vue: VueMaquette, private val image: State<ImageMaquette?>, private val largeur: Int, private val hauteur: Int) {
    fun ecran(x: Float, y: Float, z: Float): Offset? = image.value?.let { val p = vue.ecran(it.m, x, y, z); Offset(p.x * largeur, p.y * hauteur) }
    /** Le point du plan, à la hauteur [z], qu'on voit en [o]. */
    fun sol(o: Offset, z: Float): Pair<Float, Float>? = image.value?.let { vue.sol(it.m, o.x / largeur, o.y / hauteur, z) }
}

/**
 * La maquette [prete], regardée de [repos], éclairée par [lampes], le [jour] et le [volet]. [visible] : sa page est celle qu'on
 * regarde. [vif], [vif2] : les deux couleurs des filets. [dessus] : ce qui est posé dessus. « Placer » : [depart], d'où le regard
 * arrive ; [revient], s'il revient tout seul ; [tenue], la lampe qui suit le doigt ; [change], ce qui a bougé et se redessine.
 * Le réseau en blocs : [gestes] faux, le regard est fixe et le doigt fait défiler la page ; [mobiles], ce qui circule à un instant
 * (en points du plan) : redessiné vingt fois par seconde tant que la page est regardée, jamais sinon.
 */
@Composable
fun MaquetteVue(
    prete: MaquettePrete, repos: Angle, lampes: List<LampeMaquette>, jour: Float, volet: Float, visible: Boolean, modifier: Modifier = Modifier,
    vif: FloatArray = RenduLogiciel.VIF, vif2: FloatArray = RenduLogiciel.VIF2, depart: Angle = repos, revient: Boolean = true, tenue: String? = null, change: Any? = null,
    gestes: Boolean = true, mobiles: ((Long) -> FloatArray)? = null, dessus: @Composable BoxScope.(Projection) -> Unit = {},
) = BoxWithConstraints(modifier) {
    val l = constraints.maxWidth; val h = constraints.maxHeight
    if (l <= 0 || h <= 0) return@BoxWithConstraints
    val dessin = LocalDessinMaquette.current
    val vue = remember(prete) { VueMaquette(prete.geometrie, depart).also { it.revient = revient } }
    val image = remember(prete) { mutableStateOf<ImageMaquette?>(null) }
    val projection = remember(prete, l, h) { Projection(vue, image, l, h) }

    if (dessin != null) {
        // Une capture : la lumière calculée sur place, tout à sa place, dessinée une fois.
        val bitmap = remember(prete, l, h, lampes, jour, volet, repos, change) {
            prete.manquantes(lampes).forEach { prete.range(it, prete.lumiere.lampe(it.x, it.y)) }
            vue.va(repos); vue.lampes(lampes, true); vue.pose(jour, volet)
            val im = ImageMaquette.de(prete.geometrie, vue, lampes, l.toFloat(), h.toFloat())
            image.value = im
            dessin(prete, im, l, h, vif, vif2)
        }
        Image(bitmap, null, Modifier.fillMaxSize().bordsDoux())
        dessus(projection)
        return@BoxWithConstraints
    }

    val ouvre = LocalOuvreToile.current
    val demande = remember(prete) { Channel<Unit>(Channel.CONFLATED) }
    var toile by remember(prete) { mutableStateOf<ToileMaquette?>(null) }
    // La lumière des lampes : les allumées d'abord, une par une, sans jamais arrêter l'écran.
    LaunchedEffect(prete, tenue, lampes.filter { it.id != tenue }.map { Triple(it.id, it.x, it.y) }) {
        for (a in prete.manquantes(lampes)) if (a.id != tenue) { prete.range(a, withContext(Dispatchers.Default) { prete.lumiere.lampe(a.x, a.y) { !isActive } }); demande.trySend(Unit) }
    }
    // Celle qu'on tient : sa lumière la suit, vite faite, la dernière place d'abord.
    val tenueVue by rememberUpdatedState(lampes.firstOrNull { it.id == tenue })
    LaunchedEffect(prete, tenue) {
        if (tenue != null) snapshotFlow { tenueVue }.conflate().collect { a -> if (a != null) { prete.range(a, withContext(Dispatchers.Default) { prete.lumiere.lampe(a.x, a.y, vite = true) }, vite = true); demande.trySend(Unit) } }
    }
    // Une lampe n'éclaire qu'une fois sa lumière calculée : elle monte alors en fondu.
    val pretes = lampes.map { if (it.id in prete.cuites) it else it.copy(allumee = false) }
    val lampesVues by rememberUpdatedState(pretes)
    val couleurs by rememberUpdatedState(vif to vif2)
    LaunchedEffect(vue, pretes, jour, volet, change) { vue.lampes(pretes); vue.jourVoulu = jour; vue.voletVoulu = volet; demande.trySend(Unit) }
    LaunchedEffect(vue, repos) { if (vue.repos != repos) { vue.va(repos); demande.trySend(Unit) } }
    LaunchedEffect(vue, toile, l, h, visible) {
        val t = toile ?: return@LaunchedEffect
        // La première image, même sur une page voisine : elle est là quand on y glisse.
        demande.trySend(Unit)
        for (x in demande) {
            var avant = 0L
            do {
                val encore = withFrameNanos { ns ->
                    val dt = if (avant == 0L) .016f else (ns - avant) / 1e9f
                    avant = ns
                    vue.avance(dt, SystemClock.uptimeMillis()).also {
                        val im = ImageMaquette.de(prete.geometrie, vue, lampesVues, l.toFloat(), h.toFloat())
                        // Le regard n'a pas bougé : ce qui est posé dessus n'a pas à être replacé.
                        if (image.value?.m?.contentEquals(im.m) != true) image.value = im
                        t.dessine(im, l, h, couleurs.first, couleurs.second)
                    }
                }
            } while (encore && visible)
        }
    }
    val devant = LocalLifecycleOwner.current
    LaunchedEffect(prete, toile, visible, mobiles) {
        if (mobiles == null || toile == null || !visible) { if (prete.mobiles.isNotEmpty()) { prete.mobiles = FloatArray(0); demande.trySend(Unit) }; return@LaunchedEffect }
        devant.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { prete.mobiles = prete.geometrie.autourDuMilieu(mobiles(SystemClock.uptimeMillis())); demande.trySend(Unit); delay(50) } }
    }
    val portee = rememberCoroutineScope()
    Box(
        Modifier.fillMaxSize().bordsDoux().then(if (!gestes) Modifier else Modifier.pointerInput(vue) {
            var retour: Job? = null
            fun la() = SystemClock.uptimeMillis()
            awaitEachGesture {
                val premier = awaitFirstDown()
                retour?.cancel()
                val poses = linkedSetOf(premier.id); vue.poseDoigt(la())
                var pris = false; var chemin = 0f; var ecart = 0f
                while (poses.isNotEmpty()) {
                    val e = awaitPointerEvent()
                    // La page a pris le doigt avant la maquette : elle le lui laisse.
                    if (!pris && e.changes.any { it.isConsumed }) break
                    e.changes.filter { it.pressed && it.id !in poses }.forEach { poses += it.id; vue.poseDoigt(la()); ecart = 0f }
                    val bas = e.changes.filter { it.pressed && it.id in poses }
                    val d = bas.sumOf { it.positionChange().getDistance().toDouble() }.toFloat()
                    chemin += d; vue.chemin(d / density)
                    if (chemin > viewConfiguration.touchSlop || bas.size > 1) pris = true
                    if (pris) {
                        if (bas.size == 1) { val c = bas[0].positionChange(); if (c != Offset.Zero) vue.glisse(c.x, c.y, size.width.toFloat(), la()) }
                        else if (bas.size > 1) {
                            val n = VueMaquette.ecart(bas[0].position.x, bas[0].position.y, bas[1].position.x, bas[1].position.y)
                            if (ecart > 0f && n > 0f) vue.approche(n / ecart, la())
                            ecart = n
                        }
                        e.changes.forEach { it.consume() }
                        demande.trySend(Unit)
                    }
                    e.changes.filter { !it.pressed && it.id in poses }.forEach { poses -= it.id; vue.leveDoigt(la()); ecart = 0f }
                }
                repeat(poses.size) { vue.leveDoigt(la()) }
                demande.trySend(Unit)
                retour = portee.launch { delay(VueMaquette.RETOUR_MS + 50); demande.trySend(Unit) }
            }
        }),
    ) {
        AndroidView(
            factory = { c ->
                TextureView(c).apply {
                    isOpaque = false
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(s: SurfaceTexture, l: Int, h: Int) { toile = ouvre(s, prete) }
                        override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, l: Int, h: Int) { demande.trySend(Unit) }
                        // Rendue une fois le dernier dessin fini : c'est [MaquetteGl.Toile.ferme] qui lâche la texture.
                        override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean { val t = toile; toile = null; t?.ferme(); return t == null }
                        override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
    dessus(projection)
}

/** Le bas de la maquette s'efface, et un peu son haut (croquis 205) : ses bords ne sont jamais coupés net. */
private fun Modifier.bordsDoux(): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    drawRect(Brush.verticalGradient(0f to Color.Transparent, .05f to Color.Black, .94f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}
