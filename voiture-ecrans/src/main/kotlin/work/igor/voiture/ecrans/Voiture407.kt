package work.igor.voiture.ecrans

import android.content.res.Resources
import android.graphics.BitmapFactory
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import work.igor.commun.guidage.GenreManoeuvre.DEPART

/*
 * La voiture de l'autoradio (croquis 201) : des images faites à l'avance, une par angle, jamais de 3D en direct. Une ou
 * deux seulement sont en mémoire ([ImagesVoiture]). Elle tourne sous le doigt, continue sur son élan, ou d'elle-même vers la zone choisie, puis
 * s'arrête net : au repos, rien n'est redessiné.
 */

/** Les endroits de la voiture que l'écran allume : la zone peinte et l'angle d'où on la voit le mieux. */
enum class ZoneVoiture(val vue: Int) { Moteur(6), Echappement(21), Planche(8), Reservoir(27) }

/** Le mouvement de la voiture : un angle, en images. Pur, donc essayé sans écran. */
object TourVoiture {
    const val IMAGES = 48
    /** La vue de repos : trois quarts avant. */
    const val DEPART = 5f
    /** Vue de dos, droite : la seule image des virages (croquis 206). */
    const val DOS = 36
    /** Le doigt : une image tous les 9 points. */
    const val POINTS_PAR_IMAGE = 9f
    private const val ARRET = 0.3f
    /** L'élan (images par milliseconde) : un tour et demi par seconde au plus ; sous quatre images par seconde, elle s'arrête. */
    const val ELAN_MAX = 0.072f
    private const val ELAN_MIN = 0.004f
    /** Le frottement : l'élan perd les deux tiers de sa force dans ce temps (ms). */
    private const val FREIN = 750.0

    /** L'image à montrer pour cet angle. */
    fun image(cap: Float): Int = Math.floorMod(cap.roundToInt(), IMAGES)

    /** L'angle le plus proche, sans faire le grand tour, qui montre la [zone]. */
    fun vers(cap: Float, zone: ZoneVoiture): Float {
        val v = zone.vue * IMAGES / 36f
        val d = v - cap; val r = d - IMAGES * floor(d / IMAGES)
        return cap + if (r > IMAGES / 2f) r - IMAGES else r
    }

    /** L'élan donné par un doigt qui part à [vitesse] points par milliseconde ; 0 : il s'est arrêté avant de lâcher. */
    fun elan(vitesse: Float): Float = (-vitesse / POINTS_PAR_IMAGE).coerceIn(-ELAN_MAX, ELAN_MAX).let { if (abs(it) < ELAN_MIN) 0f else it }

    /** Sur sa lancée pendant [ms] : le chemin parcouru (images) et l'élan qui reste, 0 à l'arrêt. Le même quel que soit le rythme des images. */
    fun lancee(elan: Float, ms: Long): Pair<Float, Float> {
        val reste = elan * Math.exp(-ms / FREIN).toFloat()
        return (elan - reste) * FREIN.toFloat() to if (abs(reste) < ELAN_MIN) 0f else reste
    }

    /** Un pas de [ms] vers [but] ; arrivé (à moins d'un tiers d'image), l'angle est exactement [but]. */
    fun pas(cap: Float, but: Float, ms: Long): Float {
        val d = but - cap
        if (abs(d) < ARRET) return but
        return cap + d * (1f - Math.pow(0.86, ms / 16.7).toFloat())
    }
}

/** Les images de la voiture en mémoire : trois au plus, à la taille montrée, les plus vieilles rendues d'abord. */
object ImagesVoiture {
    const val GARDEES = 3
    private data class Cle(val id: Int, val largeur: Int)
    private val gardees = object : LinkedHashMap<Cle, ImageBitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<Cle, ImageBitmap>?) = size > GARDEES * 2
    }
    /** Le nombre d'images en mémoire, jamais plus de deux fois [GARDEES]. */
    val enMemoire: Int @Synchronized get() = gardees.size
    /** Le nombre d'images lues dans l'application : pour l'essai « rien au repos ». */
    @Volatile var lues = 0; private set

    @Synchronized
    fun lis(r: Resources, id: Int, largeur: Int): ImageBitmap? {
        val l = largeur.coerceIn(1, NATIVE)
        gardees[Cle(id, l)]?.let { return it }
        val o = BitmapFactory.Options().apply {
            inScaled = false
            // Une image de 640 : lue à moitié si l'écran la montre à moitié ou moins.
            inSampleSize = if (l * 2 <= NATIVE) 2 else 1
        }
        val b = runCatching { BitmapFactory.decodeResource(r, id, o) }.getOrNull()?.asImageBitmap() ?: return null
        lues++
        gardees[Cle(id, l)] = b
        return b
    }

    fun vue(i: Int): Int = VUES[i]
    fun zone(z: ZoneVoiture, i: Int): Int = ZONES[z.ordinal][i]

    /** La largeur des images fournies (px) : au-delà, l'écran agrandit. */
    private const val NATIVE = 640
    // Écrites en toutes lettres : le ménage des ressources de l'application livrée les voit, et rien n'est cherché par nom.
    private val VUES = intArrayOf(
        R.drawable.voiture_00, R.drawable.voiture_01, R.drawable.voiture_02, R.drawable.voiture_03, R.drawable.voiture_04, R.drawable.voiture_05,
        R.drawable.voiture_06, R.drawable.voiture_07, R.drawable.voiture_08, R.drawable.voiture_09, R.drawable.voiture_10, R.drawable.voiture_11,
        R.drawable.voiture_12, R.drawable.voiture_13, R.drawable.voiture_14, R.drawable.voiture_15, R.drawable.voiture_16, R.drawable.voiture_17,
        R.drawable.voiture_18, R.drawable.voiture_19, R.drawable.voiture_20, R.drawable.voiture_21, R.drawable.voiture_22, R.drawable.voiture_23,
        R.drawable.voiture_24, R.drawable.voiture_25, R.drawable.voiture_26, R.drawable.voiture_27, R.drawable.voiture_28, R.drawable.voiture_29,
        R.drawable.voiture_30, R.drawable.voiture_31, R.drawable.voiture_32, R.drawable.voiture_33, R.drawable.voiture_34, R.drawable.voiture_35,
        R.drawable.voiture_36, R.drawable.voiture_37, R.drawable.voiture_38, R.drawable.voiture_39, R.drawable.voiture_40, R.drawable.voiture_41,
        R.drawable.voiture_42, R.drawable.voiture_43, R.drawable.voiture_44, R.drawable.voiture_45, R.drawable.voiture_46, R.drawable.voiture_47,
    )
    private val ZONES = arrayOf(
        intArrayOf(
        R.drawable.voiture_zone0_00, R.drawable.voiture_zone0_01, R.drawable.voiture_zone0_02, R.drawable.voiture_zone0_03, R.drawable.voiture_zone0_04, R.drawable.voiture_zone0_05,
        R.drawable.voiture_zone0_06, R.drawable.voiture_zone0_07, R.drawable.voiture_zone0_08, R.drawable.voiture_zone0_09, R.drawable.voiture_zone0_10, R.drawable.voiture_zone0_11,
        R.drawable.voiture_zone0_12, R.drawable.voiture_zone0_13, R.drawable.voiture_zone0_14, R.drawable.voiture_zone0_15, R.drawable.voiture_zone0_16, R.drawable.voiture_zone0_17,
        R.drawable.voiture_zone0_18, R.drawable.voiture_zone0_19, R.drawable.voiture_zone0_20, R.drawable.voiture_zone0_21, R.drawable.voiture_zone0_22, R.drawable.voiture_zone0_23,
        R.drawable.voiture_zone0_24, R.drawable.voiture_zone0_25, R.drawable.voiture_zone0_26, R.drawable.voiture_zone0_27, R.drawable.voiture_zone0_28, R.drawable.voiture_zone0_29,
        R.drawable.voiture_zone0_30, R.drawable.voiture_zone0_31, R.drawable.voiture_zone0_32, R.drawable.voiture_zone0_33, R.drawable.voiture_zone0_34, R.drawable.voiture_zone0_35,
        R.drawable.voiture_zone0_36, R.drawable.voiture_zone0_37, R.drawable.voiture_zone0_38, R.drawable.voiture_zone0_39, R.drawable.voiture_zone0_40, R.drawable.voiture_zone0_41,
        R.drawable.voiture_zone0_42, R.drawable.voiture_zone0_43, R.drawable.voiture_zone0_44, R.drawable.voiture_zone0_45, R.drawable.voiture_zone0_46, R.drawable.voiture_zone0_47,
        ),
        intArrayOf(
        R.drawable.voiture_zone1_00, R.drawable.voiture_zone1_01, R.drawable.voiture_zone1_02, R.drawable.voiture_zone1_03, R.drawable.voiture_zone1_04, R.drawable.voiture_zone1_05,
        R.drawable.voiture_zone1_06, R.drawable.voiture_zone1_07, R.drawable.voiture_zone1_08, R.drawable.voiture_zone1_09, R.drawable.voiture_zone1_10, R.drawable.voiture_zone1_11,
        R.drawable.voiture_zone1_12, R.drawable.voiture_zone1_13, R.drawable.voiture_zone1_14, R.drawable.voiture_zone1_15, R.drawable.voiture_zone1_16, R.drawable.voiture_zone1_17,
        R.drawable.voiture_zone1_18, R.drawable.voiture_zone1_19, R.drawable.voiture_zone1_20, R.drawable.voiture_zone1_21, R.drawable.voiture_zone1_22, R.drawable.voiture_zone1_23,
        R.drawable.voiture_zone1_24, R.drawable.voiture_zone1_25, R.drawable.voiture_zone1_26, R.drawable.voiture_zone1_27, R.drawable.voiture_zone1_28, R.drawable.voiture_zone1_29,
        R.drawable.voiture_zone1_30, R.drawable.voiture_zone1_31, R.drawable.voiture_zone1_32, R.drawable.voiture_zone1_33, R.drawable.voiture_zone1_34, R.drawable.voiture_zone1_35,
        R.drawable.voiture_zone1_36, R.drawable.voiture_zone1_37, R.drawable.voiture_zone1_38, R.drawable.voiture_zone1_39, R.drawable.voiture_zone1_40, R.drawable.voiture_zone1_41,
        R.drawable.voiture_zone1_42, R.drawable.voiture_zone1_43, R.drawable.voiture_zone1_44, R.drawable.voiture_zone1_45, R.drawable.voiture_zone1_46, R.drawable.voiture_zone1_47,
        ),
        intArrayOf(
        R.drawable.voiture_zone2_00, R.drawable.voiture_zone2_01, R.drawable.voiture_zone2_02, R.drawable.voiture_zone2_03, R.drawable.voiture_zone2_04, R.drawable.voiture_zone2_05,
        R.drawable.voiture_zone2_06, R.drawable.voiture_zone2_07, R.drawable.voiture_zone2_08, R.drawable.voiture_zone2_09, R.drawable.voiture_zone2_10, R.drawable.voiture_zone2_11,
        R.drawable.voiture_zone2_12, R.drawable.voiture_zone2_13, R.drawable.voiture_zone2_14, R.drawable.voiture_zone2_15, R.drawable.voiture_zone2_16, R.drawable.voiture_zone2_17,
        R.drawable.voiture_zone2_18, R.drawable.voiture_zone2_19, R.drawable.voiture_zone2_20, R.drawable.voiture_zone2_21, R.drawable.voiture_zone2_22, R.drawable.voiture_zone2_23,
        R.drawable.voiture_zone2_24, R.drawable.voiture_zone2_25, R.drawable.voiture_zone2_26, R.drawable.voiture_zone2_27, R.drawable.voiture_zone2_28, R.drawable.voiture_zone2_29,
        R.drawable.voiture_zone2_30, R.drawable.voiture_zone2_31, R.drawable.voiture_zone2_32, R.drawable.voiture_zone2_33, R.drawable.voiture_zone2_34, R.drawable.voiture_zone2_35,
        R.drawable.voiture_zone2_36, R.drawable.voiture_zone2_37, R.drawable.voiture_zone2_38, R.drawable.voiture_zone2_39, R.drawable.voiture_zone2_40, R.drawable.voiture_zone2_41,
        R.drawable.voiture_zone2_42, R.drawable.voiture_zone2_43, R.drawable.voiture_zone2_44, R.drawable.voiture_zone2_45, R.drawable.voiture_zone2_46, R.drawable.voiture_zone2_47,
        ),
        intArrayOf(
        R.drawable.voiture_zone3_00, R.drawable.voiture_zone3_01, R.drawable.voiture_zone3_02, R.drawable.voiture_zone3_03, R.drawable.voiture_zone3_04, R.drawable.voiture_zone3_05,
        R.drawable.voiture_zone3_06, R.drawable.voiture_zone3_07, R.drawable.voiture_zone3_08, R.drawable.voiture_zone3_09, R.drawable.voiture_zone3_10, R.drawable.voiture_zone3_11,
        R.drawable.voiture_zone3_12, R.drawable.voiture_zone3_13, R.drawable.voiture_zone3_14, R.drawable.voiture_zone3_15, R.drawable.voiture_zone3_16, R.drawable.voiture_zone3_17,
        R.drawable.voiture_zone3_18, R.drawable.voiture_zone3_19, R.drawable.voiture_zone3_20, R.drawable.voiture_zone3_21, R.drawable.voiture_zone3_22, R.drawable.voiture_zone3_23,
        R.drawable.voiture_zone3_24, R.drawable.voiture_zone3_25, R.drawable.voiture_zone3_26, R.drawable.voiture_zone3_27, R.drawable.voiture_zone3_28, R.drawable.voiture_zone3_29,
        R.drawable.voiture_zone3_30, R.drawable.voiture_zone3_31, R.drawable.voiture_zone3_32, R.drawable.voiture_zone3_33, R.drawable.voiture_zone3_34, R.drawable.voiture_zone3_35,
        R.drawable.voiture_zone3_36, R.drawable.voiture_zone3_37, R.drawable.voiture_zone3_38, R.drawable.voiture_zone3_39, R.drawable.voiture_zone3_40, R.drawable.voiture_zone3_41,
        R.drawable.voiture_zone3_42, R.drawable.voiture_zone3_43, R.drawable.voiture_zone3_44, R.drawable.voiture_zone3_45, R.drawable.voiture_zone3_46, R.drawable.voiture_zone3_47,
        ),
    )
}

/** Dessine l'image [b] de la voiture, large de [l] et haute de [l]/2, dont le coin est [coin]. */
internal fun DrawScope.imageVoiture(b: ImageBitmap, coin: Offset, l: Float, filtre: ColorFilter? = null, alpha: Float = 1f, melange: BlendMode = BlendMode.SrcOver) =
    drawImage(b, IntOffset.Zero, IntSize(b.width, b.height), IntOffset(coin.x.roundToInt(), coin.y.roundToInt()), IntSize(l.roundToInt(), (l / 2).roundToInt()), alpha, colorFilter = filtre, blendMode = melange, filterQuality = FilterQuality.Medium)

private val OMBRE = Brush.radialGradient(0.3f to Color(0xCC000000), 0.62f to Color(0x77000000), 1f to Color.Transparent, center = Offset.Zero, radius = 1f)

/**
 * La voiture, au milieu de sa place, avec son ombre au sol. [zone] : l'endroit allumé, à la couleur [couleur] ; quand il
 * change, la voiture tourne pour le montrer. Une zone déjà choisie à l'ouverture se montre d'emblée.
 */
@Composable
fun Voiture407(modifier: Modifier = Modifier, zone: ZoneVoiture? = null, couleur: Color = Tons.rouge) {
    val res = LocalContext.current.resources
    val reduits = work.igor.theme.animationsReduites()
    var cap by remember { mutableFloatStateOf(if (zone == null) TourVoiture.DEPART else TourVoiture.vers(TourVoiture.DEPART, zone)) }
    var image by remember { mutableIntStateOf(TourVoiture.image(cap)) }
    var but by remember { mutableStateOf<Float?>(null) }
    var elan by remember { mutableFloatStateOf(0f) }
    val deja = remember { arrayOf(zone) }
    LaunchedEffect(zone) {
        if (zone == null || deja[0] == zone) return@LaunchedEffect
        deja[0] = zone; elan = 0f; but = TourVoiture.vers(cap, zone)
    }
    LaunchedEffect(but) {
        val b = but ?: return@LaunchedEffect
        if (reduits) { cap = b; image = TourVoiture.image(b); but = null; return@LaunchedEffect }
        var avant = withFrameMillis { it }
        while (cap != b) withFrameMillis { t ->
            cap = TourVoiture.pas(cap, b, (t - avant).coerceIn(1, 60)); avant = t
            image = TourVoiture.image(cap)
        }
        but = null
    }
    // Lancée du doigt, elle continue de tourner et ralentit d'elle-même ; au repos, aucune image n'est demandée.
    val lancee = elan != 0f
    LaunchedEffect(lancee) {
        if (!lancee) return@LaunchedEffect
        var avant = withFrameMillis { it }
        while (elan != 0f) withFrameMillis { t ->
            val (chemin, reste) = TourVoiture.lancee(elan, (t - avant).coerceIn(1, 60)); avant = t
            cap += chemin; elan = reste; image = TourVoiture.image(cap)
        }
    }
    BoxWithConstraints(modifier.semantics { contentDescription = "Votre voiture" }.pointerInput(Unit) {
        // Le doigt posé dessus la retient.
        awaitEachGesture { awaitFirstDown(requireUnconsumed = false); elan = 0f }
    }.pointerInput(reduits) {
        var depart = 0f; var x = 0f
        val vite = VelocityTracker()
        detectHorizontalDragGestures(
            onDragStart = { but = null; elan = 0f; depart = cap; x = 0f; vite.resetTracking() },
            onDragEnd = { if (!reduits) elan = TourVoiture.elan(vite.calculateVelocity().x / density / 1000f) },
        ) { doigt, dx ->
            vite.addPosition(doigt.uptimeMillis, doigt.position)
            x += dx; cap = depart - x / TourVoiture.POINTS_PAR_IMAGE.let { it * density }
            image = TourVoiture.image(cap)
        }
    }) {
        val px = with(androidx.compose.ui.platform.LocalDensity.current) { min(maxWidth.toPx(), maxHeight.toPx() * 2) }
        if (px <= 0f) return@BoxWithConstraints
        val vue = remember(image, px) { ImagesVoiture.lis(res, ImagesVoiture.vue(image), px.roundToInt()) }
        val lueur = zone?.let { z -> remember(z, image, px) { ImagesVoiture.lis(res, ImagesVoiture.zone(z, image), (px / 2).roundToInt()) } }
        val teinte = remember(couleur) { ColorFilter.tint(couleur, BlendMode.SrcIn) }
        val i = image
        Box(Modifier.matchParentSize().drawBehind {
            val a = px / 2; val cx = size.width / 2; val y = (size.height - a) / 2
            translate(cx, y + a * 0.60f) { scale(1f, 0.36f, Offset.Zero) { rotate(i * 360f / TourVoiture.IMAGES, Offset.Zero) { scale(px * 0.46f, px * 0.27f, Offset.Zero) { drawCircle(OMBRE, 1f, Offset.Zero) } } } }
            vue?.let { imageVoiture(it, Offset(cx - px / 2, y), px) }
            lueur?.let { imageVoiture(it, Offset(cx - px / 2, y), px, teinte, 0.85f, BlendMode.Plus) }
        })
    }
}
