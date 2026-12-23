package work.igor.theme

import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import work.igor.commun.theme.Mouvement

/** La courbe unique du croquis 176 : départ vif, arrivée douce. */
val CourbeIgor = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

/** Le réglage « supprimer les animations » d'Android (l'échelle des animations à zéro), lu dans [ctx]. */
fun animationsSupprimees(ctx: android.content.Context): Boolean =
    runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f) == 0f

/** Impose la réponse de [animationsReduites] (les essais, les captures) ; null : le réglage d'Android. */
val LocalAnimationsReduites = androidx.compose.runtime.compositionLocalOf<Boolean?> { null }

/** Vrai quand Android demande de réduire les animations (échelle des animations à zéro) : tout devient un fondu court. */
@Composable
fun animationsReduites(): Boolean {
    LocalAnimationsReduites.current?.let { return it }
    val ctx = LocalContext.current
    return remember(ctx) { animationsSupprimees(ctx) }
}

/** Une animation d'Igor de [ms] millisecondes (une des durées de [Mouvement]), sur [CourbeIgor]. */
fun <T> mouvement(ms: Int, reduit: Boolean = false): AnimationSpec<T> = tween(Mouvement.duree(ms, reduit), easing = CourbeIgor)

/** Un mouvement d'Igor de [ms], ou rien du tout quand Android demande de supprimer les animations ([reduit]). */
fun <T> mouvementOuRien(ms: Int, reduit: Boolean): androidx.compose.animation.core.FiniteAnimationSpec<T> =
    if (reduit) androidx.compose.animation.core.snap() else tween(ms, easing = CourbeIgor)

/** Une part (de 0 à 1, ou un rang) qui rejoint [cible] en [ms] : l'interrupteur qui roule, la pastille qui glisse. */
@Composable
fun partGlissante(cible: Float, ms: Int = Mouvement.ETAT_MS): androidx.compose.runtime.State<Float> =
    androidx.compose.animation.core.animateFloatAsState(cible, mouvementOuRien(ms, animationsReduites()), label = "part")

/**
 * La pastille d'un sélecteur (croquis 176 : « la pastille glisse d'un choix à l'autre au fond du creux, au lieu de
 * sauter », 220 ms). À poser sur la rangée des choix, tous de même largeur et séparés de [ecart] : la pastille est
 * dessinée dessous, de la largeur d'un choix, à [margeV] du haut et du bas. [position] : pour une capture, le rang
 * (fractionnaire) où la figer ; sinon elle rejoint [choisi].
 */
@Composable
fun Modifier.pastilleGlissante(
    choisi: Int, nombre: Int, couleur: androidx.compose.ui.graphics.Color, rayon: androidx.compose.ui.unit.Dp,
    ecart: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp(0f), margeV: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp(0f), position: Float? = null,
): Modifier {
    val rang = if (position != null) remember(position) { androidx.compose.runtime.mutableFloatStateOf(position) } else partGlissante(choisi.toFloat())
    return this.then(Modifier.drawBehindPastille(nombre, couleur, rayon, ecart, margeV) { rang.value })
}

private fun Modifier.drawBehindPastille(
    nombre: Int, couleur: androidx.compose.ui.graphics.Color, rayon: androidx.compose.ui.unit.Dp, ecart: androidx.compose.ui.unit.Dp, margeV: androidx.compose.ui.unit.Dp, rang: () -> Float,
): Modifier = drawBehind {
    if (nombre <= 0) return@drawBehind
    val (x, l) = Mouvement.pastille(rang(), nombre, size.width, ecart.toPx())
    val m = margeV.toPx()
    drawRoundRect(couleur, androidx.compose.ui.geometry.Offset(x, m), androidx.compose.ui.geometry.Size(l, size.height - 2 * m), androidx.compose.ui.geometry.CornerRadius(rayon.toPx()))
}

/**
 * La bille d'un interrupteur qui ROULE (croquis 176, 220 ms), sans rien demander à la machine au repos : la bille est
 * posée là où elle doit être pour [allume] (comme avant), et ce modificateur ne fait que la décaler pendant qu'elle roule,
 * sur [course] (la distance entre ses deux places). Une translation seule : ni mesure, ni recomposition, ni dessin refait
 * (bon aussi pour l'autoradio). Au repos, les pixels sont ceux d'avant.
 */
@Composable
fun Modifier.billeQuiRoule(allume: Boolean, course: androidx.compose.ui.unit.Dp): Modifier {
    val part = partGlissante(if (allume) 1f else 0f)
    val cible = if (allume) 1f else 0f
    return graphicsLayer { translationX = (part.value - cible) * course.toPx() }
}

/** Les places des choix d'un sélecteur dont les largeurs diffèrent : chaque choix y inscrit la sienne ([placeDeChoix]). */
class PlacesChoix { internal val places = androidx.compose.runtime.mutableStateMapOf<Int, Pair<Float, Float>>() }

/** Ce choix (le [rang]-ième) dit où il est dans la rangée, pour [pastilleSuivie]. */
fun Modifier.placeDeChoix(places: PlacesChoix, rang: Int): Modifier = onPlaced { c ->
    val place = c.positionInParent().x to c.size.width.toFloat()
    if (places.places[rang] != place) places.places[rang] = place
}

/**
 * La pastille d'un sélecteur dont les choix n'ont pas la même largeur (croquis 176) : elle glisse du choix quitté au
 * choix pris et s'ajuste à sa largeur en chemin (220 ms). À poser sur la rangée ; [dessin] peint la pastille dans le
 * rectangle donné (un aplat, un relief). Au repos elle est exactement sur le choix.
 */
@Composable
fun Modifier.pastilleSuivie(places: PlacesChoix, choisi: Int, nombre: Int, dessin: DrawScope.(x: Float, largeur: Float) -> Unit): Modifier {
    val rang = partGlissante(choisi.toFloat())
    return drawBehind {
        val liste = (0 until nombre).map { places.places[it] ?: return@drawBehind }
        val (x, l) = Mouvement.pastilleEntre(rang.value, liste) ?: return@drawBehind
        dessin(x, l)
    }
}

/** Une valeur qui rejoint [cible] en [ms] (la jauge d'une tuile qui se remplit) ; elle part de [cible] : rien ne bouge à l'ouverture. */
@Composable
fun valeurGlissante(cible: Float, ms: Int = Mouvement.ETAT_MS): androidx.compose.runtime.State<Float> = partGlissante(cible, ms)

/**
 * Le verre d'une tuile qui s'allume ou s'éteint (croquis 176) : [verre] au repos, et le fondu du relief au verre (220 ms)
 * quand [allume] change, c'est-à-dire quand la maison a confirmé l'état. Avec les animations supprimées : d'un coup.
 */
@Composable
fun Modifier.verreVivant(rayon: androidx.compose.ui.unit.Dp, allume: androidx.compose.ui.graphics.Color?, matiere: Matiere = Matiere.Igor): Modifier {
    val part = partGlissante(if (allume != null) 1f else 0f)
    // La couleur du verre qui s'en va, tant qu'il n'est pas parti.
    val derniere = remember { arrayOf(allume) }
    if (allume != null) derniere[0] = allume
    val couleur = allume ?: derniere[0] ?: return verre(rayon, null, matiere)
    return verreEntreDeux(rayon, couleur, part.value, matiere)
}

/**
 * Le retour haptique d'Igor (croquis 176) : de petites vibrations fournies par Android, sans permission, par UN seul
 * point d'entrée. Elles suivent le réglage « retour tactile » du téléphone (Android s'en charge : on ne le contourne
 * jamais) et ne font rien sur un appareil sans vibreur (l'autoradio). Jamais décoratives : chacune répond à un geste ou
 * confirme un résultat. Quel motif pour quel geste : [MotifRetour].
 */
class Retour(private val vue: View) {
    /** L'appareil a-t-il un vibreur ? Lu une fois (l'autoradio n'en a pas : rien n'est même demandé à Android). */
    private val vibreur: Boolean by lazy { aUnVibreur(vue.context) }
    private fun joue(geste: MotifRetour.Geste) {
        val constante = MotifRetour.constante(geste, Build.VERSION.SDK_INT, vibreur) ?: return
        runCatching { vue.performHapticFeedback(constante) }
    }

    /** Un appui sur un bouton, une tuile, un onglet. */
    fun appui() = joue(MotifRetour.Geste.APPUI)
    /** Un appui long qui vient d'être reconnu (la feuille d'options s'ouvre). */
    fun appuiLong() = joue(MotifRetour.Geste.APPUI_LONG)
    /** Un cran d'un curseur ou d'une roue, sous le doigt. */
    fun cran() = joue(MotifRetour.Geste.CRAN)
    /** La butée d'un curseur, ou un interrupteur qui arrive au bout de sa course. */
    fun bascule() = joue(MotifRetour.Geste.BUTEE)
    /** La maison a confirmé (l'état demandé est arrivé) ou une action importante est faite. */
    fun confirme() = joue(MotifRetour.Geste.CONFIRME)
    /** Refus : code faux, ordre refusé. Rien avant Android 11, plutôt qu'une vibration qui dirait « oui ». */
    fun refus() = joue(MotifRetour.Geste.REFUS)

    /** Le curseur est passé de [avant] à [apres] (de 0 à 1) : un cran s'il en a franchi un, la butée s'il y arrive. */
    fun curseur(avant: Float, apres: Float, pas: Float = 0.1f) {
        if (Mouvement.buteeAtteinte(avant, apres)) bascule() else if (Mouvement.cranFranchi(avant, apres, pas)) cran()
    }
}

/** Ce que fait un curseur de Material sous le doigt : [onChange], et le cran ou la butée qu'il vient de passer ([valeur] : celle montrée). */
@Composable
fun avecCrans(valeur: Float, plage: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit): (Float) -> Unit {
    val retour = retour()
    val l = plage.endInclusive - plage.start
    return { v -> if (l > 0f) retour.curseur((valeur - plage.start) / l, (v - plage.start) / l); onChange(v) }
}

/** Quel motif d'Android pour quel geste, selon la version (la logique seule, sans appareil). */
object MotifRetour {
    enum class Geste { APPUI, APPUI_LONG, CRAN, BUTEE, CONFIRME, REFUS }

    /** La constante de `HapticFeedbackConstants` à jouer ; null : rien (pas de vibreur, ou pas de motif juste sur cette version). */
    fun constante(geste: Geste, api: Int, vibreur: Boolean): Int? = if (!vibreur) null else when (geste) {
        Geste.APPUI -> HapticFeedbackConstants.VIRTUAL_KEY
        Geste.APPUI_LONG -> HapticFeedbackConstants.LONG_PRESS
        Geste.CRAN -> if (api >= 27) HapticFeedbackConstants.TEXT_HANDLE_MOVE else HapticFeedbackConstants.CLOCK_TICK
        Geste.BUTEE -> HapticFeedbackConstants.CLOCK_TICK
        Geste.CONFIRME -> if (api >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
        Geste.REFUS -> if (api >= 30) HapticFeedbackConstants.REJECT else null
    }
}

/** Vrai si l'appareil a un vibreur (le service change de nom à Android 12). Sans réponse : on suppose que non. */
fun aUnVibreur(ctx: android.content.Context): Boolean = runCatching {
    if (Build.VERSION.SDK_INT >= 31) (ctx.getSystemService(android.os.VibratorManager::class.java))?.defaultVibrator?.hasVibrator() == true
    else @Suppress("DEPRECATION") (ctx.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? android.os.Vibrator)?.hasVibrator() == true
}.getOrDefault(false)

/** Le retour haptique de l'écran en cours. */
@Composable
fun retour(): Retour { val vue = LocalView.current; return remember(vue) { Retour(vue) } }

/**
 * L'appui du croquis 176 : tant que le doigt est posé ([source] est celle du `clickable`), la pièce s'enfonce (elle
 * rétrécit à 97 % en 120 ms) ; au relâcher elle ressort en 220 ms, avec un léger rebond sauf si [rebond] est faux
 * (autoradio) ou si les animations sont réduites. Avec [vibre], une petite vibration marque le début de l'appui.
 */
fun Modifier.appui(source: InteractionSource, rebond: Boolean = true, vibre: Boolean = true): Modifier = composed {
    val presse by source.collectIsPressedAsState()
    val reduit = animationsReduites()
    val retour = retour()
    val echelle = remember { Animatable(1f) }
    LaunchedEffect(presse) {
        if (presse) {
            if (vibre) retour.appui()
            echelle.animateTo(0.97f, mouvement(Mouvement.APPUI_MS, reduit))
        } else if (echelle.value != 1f) {
            if (rebond && !reduit) echelle.animateTo(1.02f, mouvement(Mouvement.APPUI_MS))
            echelle.animateTo(1f, mouvement(Mouvement.ETAT_MS, reduit))
        }
    }
    graphicsLayer { scaleX = echelle.value; scaleY = echelle.value }
}
